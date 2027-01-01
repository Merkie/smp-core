package tools.archers.smpcore.crates;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.amethyst.AmethystItems;

/**
 * Key balances, opening crates, placed crate blocks (with floating holograms), /crates warp, and the
 * hourly Key-All timer.
 */
public final class Crates implements Listener {
    /** How long an animation may take before the player gets the reward anyway, in ticks. */
    private static final long OPENING_LIMIT = 20 * 30;

    /** What a crate gave a player who hasn't got it yet. */
    private record Owed(long id, String crate, String label, List<ItemStack> items, long money, long shards, int experience, long created) {}

    private final Database db;
    private final Map<String, String> blocks = new HashMap<>();
    private final Map<String, UUID> holograms = new HashMap<>();
    private final Map<Long, Opening> openings = new HashMap<>();
    private Opener opener;
    private long nextKeyAllAt;

    public Crates(Database db) {
        this.db = db;
        loadBlocks();
        resetKeyAllTimer();
    }

    private void loadBlocks() {
        blocks.clear();
        for (var row : db.query("SELECT world, x, y, z, crate FROM crate_blocks", r ->
            Map.entry(key(r.getString(1), r.getInt(2), r.getInt(3), r.getInt(4)), r.getString(5)))) blocks.put(row.getKey(), row.getValue());
    }

    // --- Key balances

    public long keys(UUID uuid, CrateType crate) {
        return db.number("SELECT amount FROM crate_keys WHERE uuid = ? AND crate = ?", uuid, crate.id);
    }

    public Map<CrateType, Long> allKeys(UUID uuid) {
        Map<CrateType, Long> map = new LinkedHashMap<>();
        for (CrateType c : CrateType.all()) map.put(c, 0L);
        for (var row : db.query("SELECT crate, amount FROM crate_keys WHERE uuid = ?", r -> Map.entry(r.getString(1), r.getLong(2)), uuid)) {
            CrateType.parse(row.getKey()).ifPresent(c -> map.put(c, row.getValue()));
        }
        return map;
    }

    public void addKeys(UUID uuid, CrateType crate, long amount) {
        if (amount <= 0) return;
        long current = keys(uuid, crate);
        long next = current > Long.MAX_VALUE - amount ? Long.MAX_VALUE : current + amount;
        setKeys(uuid, crate, next);
    }

    public boolean takeKeys(UUID uuid, CrateType crate, long amount) {
        if (amount <= 0) return true;
        return db.update("UPDATE crate_keys SET amount = amount - ? WHERE uuid = ? AND crate = ? AND amount >= ?", amount, uuid, crate.id, amount) == 1;
    }

    public void setKeys(UUID uuid, CrateType crate, long amount) {
        if (amount < 0) throw new IllegalArgumentException("Keys cannot be negative.");
        db.update("INSERT INTO crate_keys (uuid, crate, amount) VALUES (?, ?, ?) ON CONFLICT (uuid, crate) DO UPDATE SET amount = excluded.amount",
            uuid, crate.id, amount);
    }

    /**
     * Makes everybody's keys of one crate keys of another, on top of those they have, and the crate's
     * placed blocks too. from needn't be in crates.yml any more. Returns how many players had keys.
     */
    public int rename(String from, CrateType to) {
        if (from.equals(to.id)) throw new IllegalArgumentException("That is the same crate.");
        int[] players = {0};
        db.transaction(() -> {
            db.update("INSERT INTO crate_keys (uuid, crate, amount) SELECT uuid, ?, amount FROM crate_keys WHERE crate = ? AND amount > 0 "
                + "ON CONFLICT (uuid, crate) DO UPDATE SET amount = CASE WHEN amount > ? - excluded.amount THEN ? ELSE amount + excluded.amount END",
                to.id, from, Long.MAX_VALUE, Long.MAX_VALUE);
            players[0] = (int) db.number("SELECT COUNT(*) FROM crate_keys WHERE crate = ? AND amount > 0", from);
            db.update("DELETE FROM crate_keys WHERE crate = ?", from);
            db.update("UPDATE crate_blocks SET crate = ? WHERE crate = ?", to.id, from);
        });
        loadBlocks();
        return players[0];
    }

    // --- Opening

    /** Another plugin's animation for every opening, or null for SMPCore's own. */
    public void opener(Opener opener) {
        this.opener = opener;
    }

    /** Opens the crate's menu: its rewards to choose from, or what is inside and an open button. at is where the crate stands, or null. */
    public void menu(Player player, CrateType crate, Location at) {
        if (crate.mode == CrateType.Mode.RANDOM) new CrateMenu.OpenMenu(player, crate, at).open(player);
        else new CrateMenu.ChooseMenu(player, crate, at).open(player);
    }

    /** Takes a key and opens the crate for a random reward. False if they have no key, or the opener wasn't ready. */
    public boolean open(Player player, CrateType crate, Location at) {
        return open(player, crate, at, null);
    }

    /** As open, with the reward the player chose. */
    public boolean open(Player player, CrateType crate, Location at, Reward chosen) {
        if (keys(player.getUniqueId(), crate) < 1) {
            player.sendMessage(Text.error("You need a " + crate.keyName() + " to open this crate."));
            return false;
        }
        if (crate.rewards().isEmpty()) {
            player.sendMessage(Text.error("The " + crate.crateName() + " is empty right now."));
            return false;
        }
        if (opener != null && !opener.ready(player, crate, at)) return false;
        Reward reward = chosen == null ? crate.roll() : chosen;
        List<ItemStack> items = reward.create();
        long[] id = {0};
        db.transaction(() -> {
            if (!takeKeys(player.getUniqueId(), crate, 1)) return;
            id[0] = db.insert("INSERT INTO crate_rewards (uuid, crate, label, items, money, shards, experience, created) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                player.getUniqueId(), crate.id, reward.label(), ItemStack.serializeItemsAsBytes(items), reward.money(), reward.shards(), reward.experience(), System.currentTimeMillis());
        });
        if (id[0] == 0) return false;
        Opening opening = new Opening(id[0], player, crate, at, reward, items);
        openings.put(opening.id, opening);
        opening.limit = Bukkit.getScheduler().runTaskLater(SMPCore.get(), opening::finish, OPENING_LIMIT);
        try {
            if (opener == null || !opener.open(opening)) CrateAnimation.play(opening);
        } catch (RuntimeException e) {
            SMPCore.get().getLogger().log(java.util.logging.Level.WARNING, "The animation of the " + crate.crateName() + " failed", e);
            opening.finish();
        }
        return true;
    }

    /** Hands over the reward, or leaves it saved for a player who is gone or dead. */
    void finish(Opening opening, boolean tell) {
        if (opening.over) return;
        stop(opening);
        Player player = opening.player();
        if (!player.isOnline() || player.isDead()) return;
        for (Owed owed : owed(player, "id = ?", opening.id)) {
            hand(player, owed);
            if (!tell) return;
            CrateType crate = opening.crate();
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.25f);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.5f);
            player.sendMessage(Text.of("You opened a ", Text.GRAY, crate.crateName(), crate.color,
                crate.mode == CrateType.Mode.CHOOSE ? " and chose " : " and got ", Text.GRAY, owed.label(), crate.color, "!", Text.GRAY));
        }
    }

    /** True while an opening of this player still has to pay out. */
    public boolean isOpening(UUID uuid) {
        return openings.values().stream().anyMatch(opening -> opening.player().getUniqueId().equals(uuid));
    }

    private void stop(Opening opening) {
        opening.over = true;
        opening.limit.cancel();
        openings.remove(opening.id);
    }

    /** When the server stops: everybody online gets their reward now. */
    public void finishAll() {
        for (Opening opening : List.copyOf(openings.values())) finish(opening, false);
    }

    private List<Owed> owed(Player player, String which, Object value) {
        return db.query("SELECT id, crate, label, items, money, shards, experience, created FROM crate_rewards WHERE uuid = ? AND " + which + " ORDER BY id",
            r -> new Owed(r.getLong(1), r.getString(2), r.getString(3), List.of(ItemStack.deserializeItemsFromBytes(r.getBytes(4))),
                r.getLong(5), r.getLong(6), r.getInt(7), r.getLong(8)), player.getUniqueId(), value);
    }

    /**
     * Items and experience are on disk with the player before the saved reward goes, so a crash loses
     * neither. Money and shards go together with it.
     */
    private void hand(Player player, Owed owed) {
        // The time it waited for the player doesn't count
        for (ItemStack item : owed.items()) AmethystItems.postpone(item, System.currentTimeMillis() - owed.created());
        Items.give(player, owed.items());
        if (owed.experience() > 0) player.giveExp(owed.experience());
        if (!owed.items().isEmpty() || owed.experience() > 0) PlayerSaves.write(player);
        db.transaction(() -> {
            db.update("DELETE FROM crate_rewards WHERE id = ?", owed.id());
            if (owed.money() > 0) SMPCore.get().accounts().deposit(player.getUniqueId(), owed.money());
            if (owed.shards() > 0) SMPCore.get().shards().add(player.getUniqueId(), owed.shards());
        });
    }

    /** Rewards of openings that the player left, or died, in the middle of. */
    private void handOwed(Player player) {
        SMPCore.later(() -> {
            if (!player.isOnline() || player.isDead()) return;
            for (Owed owed : owed(player, "id > ?", 0)) {
                if (openings.containsKey(owed.id())) continue;
                hand(player, owed);
                Optional<CrateType> crate = CrateType.parse(owed.crate());
                TextColor color = crate.map(c -> c.color).orElse(Text.NAME);
                player.sendMessage(Text.of("You got ", Text.GRAY, owed.label(), color, " from your ", Text.GRAY,
                    crate.map(CrateType::crateName).orElse("crate"), color, ".", Text.GRAY));
            }
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        handOwed(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        handOwed(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        for (Opening opening : List.copyOf(openings.values())) if (opening.player().equals(event.getPlayer())) stop(opening);
    }

    // --- Placed crate blocks & holograms

    public Optional<CrateType> crateAt(Block block) {
        return block == null ? Optional.empty() : CrateType.parse(blocks.get(key(block)));
    }

    public boolean isCrate(Block block) {
        return crateAt(block).isPresent();
    }

    public void setBlock(Block block, CrateType crate) {
        String k = key(block);
        blocks.put(k, crate.id);
        db.update("INSERT INTO crate_blocks (world, x, y, z, crate) VALUES (?, ?, ?, ?, ?) ON CONFLICT (world, x, y, z) DO UPDATE SET crate = excluded.crate",
            block.getWorld().getName(), block.getX(), block.getY(), block.getZ(), crate.id);
        spawnHologram(block.getLocation(), k, crate);
    }

    public boolean removeBlock(Block block) {
        String k = key(block);
        if (blocks.remove(k) == null) return false;
        db.update("DELETE FROM crate_blocks WHERE world = ? AND x = ? AND y = ? AND z = ?",
            block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        removeHologram(k);
        return true;
    }

    public int blockCount() {
        return blocks.size();
    }

    /** Spawns floating TextDisplay labels over all loaded crate blocks. */
    public void spawnHolograms() {
        removeAllHolograms();
        for (var entry : blocks.entrySet()) {
            Location at = place(entry.getKey());
            if (at != null && at.isChunkLoaded()) CrateType.parse(entry.getValue()).ifPresent(crate -> spawnHologram(at, entry.getKey(), crate));
        }
    }

    /** The labels aren't saved with their chunk, so they come back when it does. */
    @EventHandler
    public void onChunk(ChunkLoadEvent event) {
        for (var entry : blocks.entrySet()) {
            Location at = place(entry.getKey());
            if (at == null || at.getWorld() != event.getWorld() || at.getBlockX() >> 4 != event.getChunk().getX() || at.getBlockZ() >> 4 != event.getChunk().getZ()) continue;
            CrateType.parse(entry.getValue()).ifPresent(crate -> spawnHologram(at, entry.getKey(), crate));
        }
    }

    private static Location place(String key) {
        String[] p = key.split(":");
        World world = p.length == 4 ? Bukkit.getWorld(p[0]) : null;
        return world == null ? null : new Location(world, Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
    }

    public void removeAllHolograms() {
        for (String k : List.copyOf(holograms.keySet())) removeHologram(k);
    }

    private void spawnHologram(Location blockLoc, String k, CrateType crate) {
        removeHologram(k);
        World world = blockLoc.getWorld();
        if (world == null) return;
        Location at = blockLoc.getBlock().getLocation().add(0.5, 1.45, 0.5);
        TextDisplay display = world.spawn(at, TextDisplay.class, d -> {
            d.text(Text.of(Text.smallCaps(crate.crateName()), crate.color)
                .append(Component.newline())
                .append(Text.of(crate.mode == CrateType.Mode.CHOOSE ? "Click to choose 1 item" : "Click to open", Text.GRAY)));
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.setSeeThrough(false);
            d.setShadowed(true);
        });
        holograms.put(k, display.getUniqueId());
    }

    private void removeHologram(String k) {
        UUID id = holograms.remove(k);
        if (id == null) return;
        Entity entity = Bukkit.getEntity(id);
        if (entity != null) entity.remove();
    }

    // --- /crates warp

    public Optional<Location> warpSpot() {
        var cfg = SMPCore.get().getConfig();
        String worldName = cfg.getString("crates.warp-world", "");
        if (worldName == null || worldName.isBlank()) return Optional.empty();
        World world = Bukkit.getWorld(worldName);
        if (world == null) return Optional.empty();
        return Optional.of(new Location(world, cfg.getDouble("crates.warp-x"), cfg.getDouble("crates.warp-y"), cfg.getDouble("crates.warp-z"),
            (float) cfg.getDouble("crates.warp-yaw"), (float) cfg.getDouble("crates.warp-pitch")));
    }

    public void setWarp(Location loc) {
        var cfg = SMPCore.get().getConfig();
        cfg.set("crates.warp-world", loc == null ? "" : loc.getWorld().getName());
        if (loc != null) {
            cfg.set("crates.warp-x", loc.getX());
            cfg.set("crates.warp-y", loc.getY());
            cfg.set("crates.warp-z", loc.getZ());
            cfg.set("crates.warp-yaw", loc.getYaw());
            cfg.set("crates.warp-pitch", loc.getPitch());
        }
        SMPCore.get().saveConfig();
    }

    public void warnMissing(java.util.logging.Logger log) {
        for (CrateType crate : CrateType.all()) for (String id : crate.missing()) log.warning("crates.yml: " + crate.id + " leaves out " + id + ", which no plugin provides.");
    }

    // --- Hourly Key-All

    public void resetKeyAllTimer() {
        long minutes = SMPCore.get() == null ? 60 : SMPCore.get().getConfig().getLong("crates.keyall-interval-minutes", 60);
        nextKeyAllAt = minutes > 0 ? System.currentTimeMillis() + Duration.ofMinutes(minutes).toMillis() : 0L;
    }

    /** Time left until the next Key-All, or null if Key-All is disabled. */
    public Duration timeUntilKeyAll() {
        if (nextKeyAllAt <= 0) return null;
        long left = nextKeyAllAt - System.currentTimeMillis();
        return Duration.ofMillis(Math.max(0, left));
    }

    /** Called every second; fires Key-All when the countdown hits zero. */
    public void tickKeyAll() {
        if (nextKeyAllAt <= 0 || System.currentTimeMillis() < nextKeyAllAt) return;
        triggerKeyAll();
    }

    /** Gives every online player the configured Key-All reward immediately and resets the countdown. */
    public int triggerKeyAll() {
        var cfg = SMPCore.get().getConfig();
        CrateType crate = CrateType.parse(cfg.getString("crates.keyall-crate", "common")).orElse(null);
        if (crate == null) {
            resetKeyAllTimer();
            return 0;
        }
        long amount = Math.max(1, cfg.getLong("crates.keyall-amount", 1));
        int recipients = 0;
        Component line1 = Text.of(Text.smallCaps("You just got " + Money.number(amount) + " " + crate.keyName() + (amount == 1 ? "" : "s")), crate.color);
        Component line2 = Text.of("[CLICK TO TELEPORT]", Text.accent())
            .clickEvent(ClickEvent.runCommand("/crates"))
            .append(Text.of(" or type /crates to open it", Text.GRAY));
        for (Player online : Bukkit.getOnlinePlayers()) {
            addKeys(online.getUniqueId(), crate, amount);
            online.sendMessage(Component.empty());
            online.sendMessage(line1);
            online.sendMessage(line2);
            online.sendMessage(Component.empty());
            recipients++;
        }
        resetKeyAllTimer();
        return recipients;
    }

    // --- Listeners for physical crate chests

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() == null || event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.LEFT_CLICK_BLOCK) return;
        CrateType crate = crateAt(event.getClickedBlock()).orElse(null);
        if (crate == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        menu(player, crate, event.getClickedBlock().getLocation());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (!isCrate(event.getBlock())) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage(Text.error("Use /smp crates remove to remove a crate block."));
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isCrate);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isCrate);
    }

    private static String key(Block block) {
        return key(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    private static String key(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }
}
