package tools.archers.smpcore.spawners;

import com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.loot.LootContext;
import org.bukkit.loot.LootTable;
import org.bukkit.loot.Lootable;
import org.bukkit.persistence.PersistentDataType;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;

/**
 * BagelSMP's spawners. A spawner from the shop is marked as one; natural spawners, and any other
 * spawner item, stay vanilla. A shop spawner never spawns mobs. While a player is within
 * spawners.player-range blocks, every spawners.seconds-per-cycle each spawner in it adds the drops
 * of spawners.mobs-per-cycle * rate mobs to its storage, up to spawners.capacity-per-spawner items
 * per spawner; a block spawner (see SpawnerType) adds its block instead. There's no XP.
 * Right-clicking with the same kind (and rate) of spawner stacks it into the block (sneak to add
 * the whole hand); right-clicking otherwise opens its storage. Mining
 * one drops a spawner item (or the whole stack when sneaking and spawners.sneak-mines-stack is on);
 * the block stays until the last one is mined, which drops what's stored like a chest. Explosions
 * can't break one.
 */
public final class Spawners implements Listener {
    public static final NamespacedKey KEY = new NamespacedKey("smpcore", "spawner");
    public static final NamespacedKey RATE_KEY = new NamespacedKey("smpcore", "spawner_rate");
    public static final double MIN_RATE = 0.01;
    public static final double MAX_RATE = 10_000.0;

    private final Database db;
    private final Map<String, Spawner> spawners = new HashMap<>();
    private record Work(Spawner spawner, LootTable table, LootContext context, long remaining) {}
    private final Deque<Work> pending = new ArrayDeque<>();
    private final Set<String> busy = new HashSet<>();

    public Spawners(Database db) {
        this.db = db;
        for (Spawner spawner : db.load("spawner in", "SELECT world, x, y, z, mob, count, loot, rate FROM spawners", r -> {
            SpawnerType type = SpawnerType.parse(r.getString(5));
            return type == null ? null : new Spawner(r.getString(1), r.getInt(2), r.getInt(3), r.getInt(4), type, r.getInt(6), r.getDouble(8), Spawner.unpack(r.getBytes(7)));
        })) {
            if (spawner != null) spawners.put(spawner.key(), spawner);
        }
    }

    /** Marks a spawner item as a shop spawner of this type at 1.0x rate. */
    public static void mark(ItemMeta meta, SpawnerType type) {
        mark(meta, type, 1.0);
    }

    /** Marks a spawner item as a shop spawner of this type with an optional custom rate multiplier. */
    public static void mark(ItemMeta meta, SpawnerType type, double rate) {
        double clean = cleanRate(rate);
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, type.key());
        if (Math.abs(clean - 1.0) < 1e-6) meta.getPersistentDataContainer().remove(RATE_KEY);
        else meta.getPersistentDataContainer().set(RATE_KEY, PersistentDataType.DOUBLE, clean);
    }

    /** What a shop spawner item makes, or null for any other item (natural spawners included). */
    public static SpawnerType type(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) return null;
        return SpawnerType.parse(item.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING));
    }

    /** The rate multiplier tagged on a shop spawner item, defaulting to 1.0. */
    public static double rate(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) return 1.0;
        Double stored = item.getItemMeta().getPersistentDataContainer().get(RATE_KEY, PersistentDataType.DOUBLE);
        return stored == null ? 1.0 : cleanRate(stored);
    }

    /** Parses a rate like "10", "10x", "2.5x", or "0.5". */
    public static double parseRate(String raw) {
        if (raw == null) throw new IllegalArgumentException("Enter a rate multiplier like 1, 2.5 or 10x.");
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.endsWith("x")) s = s.substring(0, s.length() - 1).trim();
        double value;
        try { value = Double.parseDouble(s); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("Invalid rate multiplier: " + raw); }
        if (!Double.isFinite(value) || value < MIN_RATE || value > MAX_RATE) {
            throw new IllegalArgumentException("Use a rate from " + MIN_RATE + "x to " + (int) MAX_RATE + "x.");
        }
        return cleanRate(value);
    }

    public static double cleanRate(double rate) {
        if (!Double.isFinite(rate) || rate < MIN_RATE) return 1.0;
        return Math.min(MAX_RATE, rate);
    }

    /** Formats a rate cleanly: "1x", "10x", "2.5x". */
    public static String formatRate(double rate) {
        return BigDecimal.valueOf(cleanRate(rate)).stripTrailingZeros().toPlainString() + "x";
    }

    public Optional<Spawner> at(Block block) {
        if (block == null || block.getType() != Material.SPAWNER) return Optional.empty();
        return Optional.ofNullable(spawners.get(Spawner.key(block)));
    }

    public void setCount(Block block, int count) {
        if (count < 1) throw new IllegalArgumentException("Use a stack size of at least 1.");
        Spawner spawner = at(block).orElseThrow(() -> new IllegalArgumentException("That block is not a shop spawner."));
        Spawner replacement = new Spawner(spawner.world, spawner.x, spawner.y, spawner.z, spawner.type, count, spawner.rate, spawner.loot);
        save(replacement);
        spawner.count = count;
        spawner.resetStats();
        cancelWork(spawner);
        refresh(spawner, true);
    }

    public void setRate(Block block, double rate) {
        double clean = parseRate(String.valueOf(rate));
        Spawner spawner = at(block).orElseThrow(() -> new IllegalArgumentException("That block is not a shop spawner."));
        Spawner replacement = new Spawner(spawner.world, spawner.x, spawner.y, spawner.z, spawner.type, spawner.count, clean, spawner.loot);
        save(replacement);
        spawner.rate = clean;
        spawner.resetStats();
        cancelWork(spawner);
        refresh(spawner, false);
    }

    // --- Placing, stacking, opening and mining

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        SpawnerType type = type(event.getItemInHand());
        if (type == null) return;
        double rate = rate(event.getItemInHand());
        Block block = event.getBlockPlaced();
        if (block.getState() instanceof CreatureSpawner state) {
            type.show(state);
            state.update();
        }
        Spawner spawner = new Spawner(block.getWorld().getName(), block.getX(), block.getY(), block.getZ(), type, 1, rate, new ArrayList<>());
        spawners.put(spawner.key(), spawner);
        db.update("INSERT OR REPLACE INTO spawners (world, x, y, z, mob, count, loot, rate) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            spawner.world, spawner.x, spawner.y, spawner.z, type.key(), 1, spawner.pack(), rate);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        Spawner spawner = at(event.getClickedBlock()).orElse(null);
        if (spawner == null || event.useInteractedBlock() == Event.Result.DENY) return;
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        boolean sameType = spawner.type.equals(type(held));
        if (!sameType && player.isSneaking() && !held.isEmpty()) return; // building against it, as with a chest
        event.setCancelled(true); // no spawn eggs, and no second spawner placed beside it
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!sameType) {
            new SpawnerMenu(player, spawner, 0).open(player);
            return;
        }
        double heldRate = rate(held);
        if (Math.abs(heldRate - spawner.rate) >= 1e-6) {
            player.sendMessage(Text.error("You can't stack spawners with different rates (" + formatRate(spawner.rate) + " vs " + formatRate(heldRate) + ")."));
            return;
        }
        int added = player.isSneaking() ? held.getAmount() : 1;
        if (spawner.count > Integer.MAX_VALUE - added) {
            player.sendMessage(Text.error("That stack would exceed the supported amount."));
            return;
        }
        spawner.count += added;
        spawner.resetStats();
        save(spawner);
        cancelWork(spawner);
        if (player.getGameMode() != GameMode.CREATIVE) held.subtract(added);
        PlayerSaves.now(player); // without them, or a crash would copy them
        player.sendMessage(Text.of("This spawner now holds ", Text.GRAY, Money.number(spawner.count) + " " + spawner.type.displayName() + " spawners", Text.NAME, ".", Text.GRAY));
        refresh(spawner, true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Spawner spawner = at(event.getBlock()).orElse(null);
        if (spawner == null) return;
        Player player = event.getPlayer();
        var config = SMPCore.get().getConfig();
        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        boolean requireSilk = config.getBoolean("spawners.require-silk-touch", false);
        boolean hasSilk = player.getInventory().getItemInMainHand().getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0;
        boolean dropsSpawner = !creative && (!requireSilk || hasSilk);
        boolean wholeStack = config.getBoolean("spawners.sneak-mines-stack", true) && player.isSneaking();

        event.setExpToDrop(0);
        event.setDropItems(false);
        Location center = spawner.center();
        if (spawner.count > 1 && !wholeStack) {
            event.setCancelled(true); // the block stays until the last one
            spawner.count--;
            spawner.resetStats();
            save(spawner);
            cancelWork(spawner);
            if (dropsSpawner) center.getWorld().dropItemNaturally(center, SMPCore.get().shop().spawner(spawner.type, spawner.rate));
            refresh(spawner, true);
            return;
        }
        int brokenCount = spawner.count;
        remove(spawner);
        if (dropsSpawner) {
            ItemStack item = SMPCore.get().shop().spawner(spawner.type, spawner.rate);
            int max = item.getMaxStackSize();
            for (int left = brokenCount; left > 0; left -= max) {
                center.getWorld().dropItemNaturally(center, item.asQuantity(Math.min(max, left)));
            }
        }
        for (ItemStack item : spawner.stacks()) center.getWorld().dropItemNaturally(center, item);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> at(block).isPresent());
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> at(block).isPresent());
    }

    // Stops the attempt before a mob is even made, and restarts the spawner's timer
    @EventHandler(ignoreCancelled = true)
    public void onPreSpawn(PreSpawnerSpawnEvent event) {
        if (!spawners.containsKey(Spawner.key(event.getSpawnerLocation().getBlock()))) return;
        event.setCancelled(true);
        event.setShouldAbortSpawn(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(SpawnerSpawnEvent event) {
        if (event.getSpawner() != null && spawners.containsKey(Spawner.key(event.getSpawner().getBlock()))) event.setCancelled(true);
    }

    // --- Making loot

    /** New cycles use the current configuration; an old queued batch must not outlive a pause. */
    public void resetPending() {
        pending.clear();
        busy.clear();
    }

    private void cancelWork(Spawner spawner) {
        pending.removeIf(work -> work.spawner() == spawner);
        busy.remove(spawner.key());
    }

    /** One cycle: every shop spawner with a player near it adds its mobs' drops. Runs every seconds-per-cycle. */
    public void cycle() {
        var config = SMPCore.get().getConfig();
        int mobs = Math.max(0, config.getInt("spawners.mobs-per-cycle", 2));
        long perSpawner = Math.max(1, config.getLong("spawners.capacity-per-spawner", 2304));
        double range = config.getDouble("spawners.player-range", 16);
        String profile = config.getString("spawners.loot-profile", "bagel");
        List<Spawner> gone = new ArrayList<>();
        for (Spawner spawner : spawners.values()) {
            World world = Bukkit.getWorld(spawner.world);
            if (world == null || !world.isChunkLoaded(spawner.x >> 4, spawner.z >> 4)) continue;
            if (world.getBlockAt(spawner.x, spawner.y, spawner.z).getType() != Material.SPAWNER) {
                gone.add(spawner); // removed by a command or another plugin
                continue;
            }
            Location center = spawner.center();
            if (busy.contains(spawner.key()) || !playerNear(world, center, range) || spawner.stored() >= spawner.capacity(perSpawner)) continue;
            if (mobs == 0) continue;
            spawner.markActiveCycle();
            long rolls = SpawnerLoot.rolls(mobs * (double) spawner.count * spawner.rate, ThreadLocalRandom.current());
            if (rolls <= 0) continue;
            if (SpawnerLoot.supported(profile, spawner.type)) {
                pending.addLast(new Work(spawner, null, null, rolls));
                busy.add(spawner.key());
                continue;
            }
            Class<? extends Entity> mob = spawner.type.mob().getEntityClass();
            if (mob == null) continue;
            Entity dummy = world.createEntity(center, mob); // never added to the world
            if (!(dummy instanceof Lootable lootable) || lootable.getLootTable() == null) continue;
            pending.addLast(new Work(spawner, lootable.getLootTable(), new LootContext.Builder(center).lootedEntity(dummy).build(), rolls));
            busy.add(spawner.key());
        }
        gone.forEach(this::remove);
    }

    /** Bounded work per tick; large stacks can't hold up the server thread for an entire cycle. */
    public void work() {
        int budget = SMPCore.get().getConfig().getInt("spawners.loot-rolls-per-tick", 1024);
        int turns = pending.size();
        List<Spawner> changed = new ArrayList<>();
        var config = SMPCore.get().getConfig();
        String profile = config.getString("spawners.loot-profile", "bagel");
        while (budget > 0 && turns-- > 0 && !pending.isEmpty()) {
            Work work = pending.removeFirst();
            Spawner spawner = work.spawner();
            World world = Bukkit.getWorld(spawner.world);
            if (spawners.get(spawner.key()) != spawner || world == null || !world.isChunkLoaded(spawner.x >> 4, spawner.z >> 4)
                || world.getBlockAt(spawner.x, spawner.y, spawner.z).getType() != Material.SPAWNER
                || !playerNear(world, spawner.center(), config.getDouble("spawners.player-range", 16))) {
                busy.remove(spawner.key());
                continue;
            }
            long capacity = spawner.capacity(config.getLong("spawners.capacity-per-spawner", 2304));
            long room = capacity - spawner.stored();
            boolean added = false;
            long left;
            if (work.table() == null && work.remaining() > 2048) {
                // Fast analytical batch for boosted/huge stacks: finishes in O(1) without starving other spawners
                Map<Material, Long> batch = SpawnerLoot.rollBatch(profile, spawner.type, work.remaining(), ThreadLocalRandom.current());
                for (var entry : batch.entrySet()) {
                    if (room <= 0) break;
                    long stored = spawner.add(new ItemStack(entry.getKey()), entry.getValue(), room);
                    room -= stored;
                    spawner.recordProduced(entry.getKey(), stored);
                    added |= stored > 0;
                }
                budget -= Math.min(budget, 256);
                left = 0;
            } else {
                int rolls = (int) Math.min(work.remaining(), Math.min(256, budget));
                for (int i = 0; i < rolls && room > 0; i++) {
                    var drops = work.table() == null ? SpawnerLoot.roll(profile, spawner.type) : work.table().populateLoot(ThreadLocalRandom.current(), work.context());
                    for (ItemStack drop : drops) {
                        long stored = spawner.add(drop, room);
                        room -= stored;
                        spawner.recordProduced(drop.getType(), stored);
                        added |= stored > 0;
                    }
                }
                budget -= rolls;
                left = work.remaining() - rolls;
            }
            if (added) changed.add(spawner);
            if (left > 0 && room > 0) pending.addLast(new Work(spawner, work.table(), work.context(), left));
            else busy.remove(spawner.key());
        }
        if (!changed.isEmpty()) {
            db.transaction(() -> changed.forEach(this::save));
            changed.forEach(spawner -> refresh(spawner, false));
        }
    }

    private static boolean playerNear(World world, Location center, double range) {
        for (Player player : world.getPlayers()) {
            if (player.getGameMode() != GameMode.SPECTATOR && player.getLocation().distanceSquared(center) <= range * range) return true;
        }
        return false;
    }

    // --- Storage changes from the menu

    void save(Spawner spawner) {
        db.update("UPDATE spawners SET count = ?, loot = ?, rate = ? WHERE world = ? AND x = ? AND y = ? AND z = ?",
            spawner.count, spawner.pack(), spawner.rate, spawner.world, spawner.x, spawner.y, spawner.z);
    }

    void saveStock(Spawner spawner, List<tools.archers.smpcore.sell.SellService.Stock> stock) {
        Spawner replacement = new Spawner(spawner.world, spawner.x, spawner.y, spawner.z, spawner.type, spawner.count, spawner.rate, new ArrayList<>());
        replacement.stock(stock);
        save(replacement);
    }

    private void remove(Spawner spawner) {
        cancelWork(spawner);
        spawners.remove(spawner.key());
        db.update("DELETE FROM spawners WHERE world = ? AND x = ? AND y = ? AND z = ?", spawner.world, spawner.x, spawner.y, spawner.z);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof SpawnerMenu menu && menu.spawner == spawner) player.closeInventory();
        }
    }

    /** Redraws the spawner's menu for everyone looking at it; reopen also renames it, for a new count. */
    void refresh(Spawner spawner, boolean reopen) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!(player.getOpenInventory().getTopInventory().getHolder(false) instanceof SpawnerMenu menu) || menu.spawner != spawner) continue;
            if (reopen) new SpawnerMenu(player, spawner, menu.page).open(player);
            else menu.render();
        }
    }
}
