package tools.archers.smpcore.crates;

import java.time.Duration;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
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
import org.bukkit.inventory.EquipmentSlot;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;

/**
 * Key balances, placed crate blocks (with floating holograms), /crates warp, and the hourly Key-All timer.
 */
public final class Crates implements Listener {
    private final Database db;
    private final Map<String, CrateType> blocks = new HashMap<>();
    private final Map<String, UUID> holograms = new HashMap<>();
    private long nextKeyAllAt;

    public Crates(Database db) {
        this.db = db;
        for (var row : db.query("SELECT world, x, y, z, crate FROM crate_blocks", r ->
            Map.entry(key(r.getString(1), r.getInt(2), r.getInt(3), r.getInt(4)), CrateType.parse(r.getString(5))))) {
            row.getValue().ifPresent(type -> blocks.put(row.getKey(), type));
        }
        resetKeyAllTimer();
    }

    // --- Key balances

    public long keys(UUID uuid, CrateType crate) {
        return db.number("SELECT amount FROM crate_keys WHERE uuid = ? AND crate = ?", uuid, crate.id);
    }

    public Map<CrateType, Long> allKeys(UUID uuid) {
        Map<CrateType, Long> map = new EnumMap<>(CrateType.class);
        for (CrateType c : CrateType.values()) map.put(c, 0L);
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
        boolean[] ok = {false};
        db.transaction(() -> {
            long current = keys(uuid, crate);
            if (current < amount) return;
            db.update("INSERT INTO crate_keys (uuid, crate, amount) VALUES (?, ?, ?) ON CONFLICT (uuid, crate) DO UPDATE SET amount = excluded.amount",
                uuid, crate.id, current - amount);
            ok[0] = true;
        });
        return ok[0];
    }

    public void setKeys(UUID uuid, CrateType crate, long amount) {
        if (amount < 0) throw new IllegalArgumentException("Keys cannot be negative.");
        db.update("INSERT INTO crate_keys (uuid, crate, amount) VALUES (?, ?, ?) ON CONFLICT (uuid, crate) DO UPDATE SET amount = excluded.amount",
            uuid, crate.id, amount);
    }

    // --- Placed crate blocks & holograms

    public Optional<CrateType> crateAt(Block block) {
        return block == null ? Optional.empty() : Optional.ofNullable(blocks.get(key(block)));
    }

    public boolean isCrate(Block block) {
        return crateAt(block).isPresent();
    }

    public void setBlock(Block block, CrateType crate) {
        String k = key(block);
        blocks.put(k, crate);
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
            String[] p = entry.getKey().split(":");
            if (p.length != 4) continue;
            World world = Bukkit.getWorld(p[0]);
            if (world == null) continue;
            Location loc = new Location(world, Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
            spawnHologram(loc, entry.getKey(), entry.getValue());
        }
    }

    public void removeAllHolograms() {
        for (String k : java.util.List.copyOf(holograms.keySet())) removeHologram(k);
    }

    private void spawnHologram(Location blockLoc, String k, CrateType crate) {
        removeHologram(k);
        World world = blockLoc.getWorld();
        if (world == null) return;
        Location at = blockLoc.getBlock().getLocation().add(0.5, 1.45, 0.5);
        TextDisplay display = world.spawn(at, TextDisplay.class, d -> {
            d.text(Text.of(Text.smallCaps(crate.crateName()), crate.color)
                .append(Component.newline())
                .append(Text.of("Click to choose 1 item", Text.GRAY)));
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
        CrateType crate = CrateType.parse(cfg.getString("crates.keyall-crate", "common")).orElse(CrateType.COMMON);
        long amount = Math.max(1, cfg.getLong("crates.keyall-amount", 1));
        int recipients = 0;
        Component line1 = Text.of(Text.smallCaps("You just got " + amount + " " + crate.keyName() + (amount == 1 ? "" : "s")), crate.color);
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
        new CrateMenu.ChooseMenu(player, crate, event.getClickedBlock().getLocation()).open(player);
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
