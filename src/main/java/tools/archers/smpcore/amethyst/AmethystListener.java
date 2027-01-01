package tools.archers.smpcore.amethyst;

import com.destroystokyo.paper.event.inventory.PrepareResultEvent;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.ShulkerBox;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.util.RayTraceResult;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.sell.SellService;

/**
 * Runtime behavior for the Amethyst items: Tree Chopper, Sell Wand, 3x3 Drill & Shovel, Elytra
 * trails, Shard Booster activation, Gift Box unwrapping, Water/Lava Bucket uses, and Self Destruct
 * expiry.
 */
public final class AmethystListener implements Listener {
    private static final int MAX_LOGS = 2048;
    private static final int MAX_LEAVES = 8192;
    private static final BlockFace[] CARDINAL = {
        BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN
    };

    private record HitFace(String world, int x, int y, int z, BlockFace face) {
        boolean matches(Block b) {
            return b.getX() == x && b.getY() == y && b.getZ() == z && b.getWorld().getName().equals(world);
        }
    }

    private final Map<UUID, HitFace> lastHit = new ConcurrentHashMap<>();
    private final Set<UUID> breaking = new HashSet<>();

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttack(PlayerInteractEvent event) {
        if (event.getAction() != Action.LEFT_CLICK_BLOCK || event.getClickedBlock() == null || event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        Optional<AmethystItems.Type> type = AmethystItems.typeOf(player.getInventory().getItemInMainHand());
        if (type.isPresent() && (type.get() == AmethystItems.Type.DRILL || type.get() == AmethystItems.Type.SHOVEL)) {
            Block b = event.getClickedBlock();
            lastHit.put(player.getUniqueId(), new HitFace(b.getWorld().getName(), b.getX(), b.getY(), b.getZ(), event.getBlockFace()));
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack held = event.getItem();
        Optional<AmethystItems.Type> opt = AmethystItems.typeOf(held);
        if (opt.isEmpty()) return;
        Player player = event.getPlayer();
        AmethystItems.Type type = opt.get();
        if (checkExpired(player, held, event.getHand())) {
            event.setCancelled(true);
            return;
        }
        if (type.bucket() && event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
            && Tag.CAULDRONS.isTagged(event.getClickedBlock().getType())) {
            // A cauldron would swap the whole bucket for an empty one; pour into the world instead
            event.setCancelled(true);
        } else if (type == AmethystItems.Type.GIFT_BOX) {
            event.setCancelled(true);
            unwrapGiftBox(player, held, event.getHand());
        } else if (type == AmethystItems.Type.SHARD_BOOSTER) {
            event.setCancelled(true);
            activateBooster(player, held, event.getHand());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (AmethystItems.typeOf(event.getItem()).orElse(null) != AmethystItems.Type.SHARD_BOOSTER) return;
        event.setCancelled(true);
        if (!checkExpired(event.getPlayer(), event.getItem(), event.getHand())) activateBooster(event.getPlayer(), event.getItem(), event.getHand());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (breaking.contains(player.getUniqueId())) return;
        ItemStack tool = player.getInventory().getItemInMainHand();
        Optional<AmethystItems.Type> opt = AmethystItems.typeOf(tool);
        if (opt.isEmpty()) return;

        if (checkExpired(player, tool, EquipmentSlot.HAND)) {
            event.setCancelled(true);
            return;
        }

        AmethystItems.Type type = opt.get();
        Block block = event.getBlock();
        switch (type) {
            case SELL_WAND -> handleSellWand(event, player, block);
            case TREE_CHOPPER -> handleTreeChopper(player, tool, block);
            case DRILL -> handleAreaBreak(player, tool, block, false);
            case SHOVEL -> handleAreaBreak(player, tool, block, true);
            default -> {}
        }
    }

    // --- Water & Lava Buckets: each pour spends one use and keeps the bucket in hand

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPour(PlayerBucketEmptyEvent event) {
        ItemStack bucket = event.getPlayer().getInventory().getItem(event.getHand());
        if (!AmethystItems.typeOf(bucket).map(AmethystItems.Type::bucket).orElse(false)) return;
        if (event.getPlayer().getGameMode() == GameMode.CREATIVE) return;
        event.setItemStack(AmethystItems.afterPour(bucket));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onScoop(PlayerBucketEntityEvent event) {
        // Catching a fish or axolotl would turn the Amethyst Water Bucket into an ordinary fish bucket
        if (AmethystItems.isAmethyst(event.getOriginalBucket())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (AmethystItems.typeOf(event.getItem()).map(AmethystItems.Type::bucket).orElse(false)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFuel(FurnaceBurnEvent event) {
        if (AmethystItems.isAmethyst(event.getFuel())) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastHit.remove(event.getPlayer().getUniqueId());
        breaking.remove(event.getPlayer().getUniqueId());
    }

    // --- Sell Wand: cancels breaking the chest, sells shulker contents first (leaving empty shulkers), sells empty shulkers on 2nd hit

    private void handleSellWand(BlockBreakEvent event, Player player, Block block) {
        if (!(block.getState() instanceof Container container)) return;
        // Never touch SMPCore crate blocks
        if (SMPCore.get().crates().isCrate(block)) return;
        event.setCancelled(true);

        Inventory inv = container.getInventory();
        SellService sell = SMPCore.get().sell();
        long total = 0;
        long count = 0;

        // Pass 1: sell regular sellable items AND sellable contents inside shulker boxes (leaving empty shulkers behind)
        List<ItemStack> pass1Items = new ArrayList<>();
        Map<Block, List<ItemStack>> taken = new LinkedHashMap<>();
        boolean mutated = false;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack slot = inv.getItem(i);
            if (slot == null || slot.getType().isAir()) continue;
            Block from = WandSales.block(inv, i, block);
            if (isShulkerItem(slot)) {
                if (slot.getItemMeta() instanceof BlockStateMeta meta && meta.getBlockState() instanceof ShulkerBox box) {
                    Inventory boxInv = box.getInventory();
                    boolean boxChanged = false;
                    for (int s = 0; s < boxInv.getSize(); s++) {
                        ItemStack inside = boxInv.getItem(s);
                        if (inside == null || inside.getType().isAir() || !sell.sellable(inside)) continue;
                        pass1Items.add(inside.clone());
                        taken.computeIfAbsent(from, b -> new ArrayList<>()).add(inside.clone());
                        boxInv.setItem(s, null);
                        boxChanged = true;
                    }
                    if (boxChanged) {
                        meta.setBlockState(box);
                        slot.setItemMeta(meta);
                        inv.setItem(i, slot);
                        mutated = true;
                    }
                }
                continue;
            }
            if (sell.sellable(slot)) {
                pass1Items.add(slot.clone());
                taken.computeIfAbsent(from, b -> new ArrayList<>()).add(slot.clone());
                inv.setItem(i, null);
                mutated = true;
            }
        }

        if (mutated && !pass1Items.isEmpty()) {
            SellService.Sale sale = sell.sell(player, pass1Items, () -> SMPCore.get().wandSales().save(taken));
            total = sale.total();
            count = sale.count();
            for (ItemStack kept : sale.kept()) inv.addItem(kept);
        } else {
            // Pass 2: chest had no regular sellable items or non-empty shulkers -> sell empty shulker boxes themselves
            List<ItemStack> emptyShulkers = new ArrayList<>();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack slot = inv.getItem(i);
                if (slot == null || !isShulkerItem(slot) || !isEmptyShulker(slot)) continue;
                if (SMPCore.get().catalog().price(slot) <= 0) continue;
                emptyShulkers.add(slot.clone());
                taken.computeIfAbsent(WandSales.block(inv, i, block), b -> new ArrayList<>()).add(slot.clone());
                inv.setItem(i, null);
            }
            if (!emptyShulkers.isEmpty()) {
                SellService.Sale sale = sell.sell(player, emptyShulkers, () -> SMPCore.get().wandSales().save(taken));
                total = sale.total();
                count = sale.count();
                for (ItemStack kept : sale.kept()) inv.addItem(kept);
            }
        }

        AmethystItems.playEffects(block.getLocation().add(0.5, 0.7, 0.5), 14);
        if (total <= 0) {
            player.sendMessage(Text.error("Nothing in this container can be sold."));
            return;
        }
        player.updateInventory();
        player.sendMessage(Text.of("+" + Money.brief(total), Text.MONEY));
        SMPCore.get().effects().hotbar(player, Text.of("Sold " + Money.number(count) + " items for ", Text.GRAY, Money.brief(total), Text.MONEY));
    }

    private static boolean isShulkerItem(ItemStack stack) {
        return stack.getType().name().endsWith("SHULKER_BOX");
    }

    private static boolean isEmptyShulker(ItemStack stack) {
        if (!(stack.getItemMeta() instanceof BlockStateMeta meta) || !(meta.getBlockState() instanceof ShulkerBox box)) return true;
        for (ItemStack inside : box.getInventory().getContents()) {
            if (inside != null && !inside.getType().isAir()) return false;
        }
        return true;
    }

    // --- Tree Chopper: breaks entire connected tree (logs + non-persistent leaves of this tree) with particles + chime

    private void handleTreeChopper(Player player, ItemStack tool, Block origin) {
        if (!Tag.LOGS.isTagged(origin.getType())) return;
        World world = origin.getWorld();

        Set<Block> logs = new HashSet<>();
        ArrayDeque<Block> queue = new ArrayDeque<>(List.of(origin));
        while (!queue.isEmpty() && logs.size() < MAX_LOGS) {
            Block at = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        Block near = world.getBlockAt(at.getX() + dx, at.getY() + dy, at.getZ() + dz);
                        if (near.equals(origin) || logs.contains(near) || !Tag.LOGS.isTagged(near.getType())) continue;
                        logs.add(near);
                        queue.add(near);
                    }
                }
            }
        }

        Set<Block> leaves = new HashSet<>();
        List<Block> frontier = new ArrayList<>(logs);
        frontier.add(origin);
        for (int steps = 1; steps < 7 && !frontier.isEmpty(); steps++) {
            List<Block> next = new ArrayList<>();
            for (Block at : frontier) {
                for (BlockFace face : CARDINAL) {
                    Block near = at.getRelative(face);
                    if (leaves.size() >= MAX_LEAVES || leaves.contains(near) || !Tag.LEAVES.isTagged(near.getType())) continue;
                    if (near.getBlockData() instanceof Leaves leaf) {
                        if (leaf.isPersistent() || leaf.getDistance() < steps) continue;
                    }
                    leaves.add(near);
                    next.add(near);
                }
            }
            frontier = next;
        }

        Set<Block> allBroken = new HashSet<>(logs.size() + leaves.size() + 1);
        allBroken.add(origin);
        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        breaking.add(player.getUniqueId());
        try {
            for (Block b : leaves) {
                if (protectedBlock(b)) continue;
                allBroken.add(b);
                if (creative) b.setType(Material.AIR, false);
                else b.breakNaturally(tool);
            }
            for (Block b : logs) {
                if (protectedBlock(b)) continue;
                allBroken.add(b);
                if (creative) b.setType(Material.AIR, false);
                else b.breakNaturally(tool);
            }
        } finally {
            breaking.remove(player.getUniqueId());
        }

        // Emit poof particles across the outer shell of the whole tree
        List<Block> shell = new ArrayList<>();
        for (Block b : allBroken) {
            boolean outer = false;
            for (BlockFace face : CARDINAL) {
                if (!allBroken.contains(b.getRelative(face))) { outer = true; break; }
            }
            if (outer) shell.add(b);
        }
        int maxPoints = 180;
        double step = shell.size() <= maxPoints ? 1.0 : (double) shell.size() / maxPoints;
        for (double i = 0; i < shell.size(); i += step) {
            Block b = shell.get((int) i);
            AmethystItems.spawnSparkle(b.getLocation().add(0.5, 0.5, 0.5));
        }
        AmethystItems.playToolSound(origin.getLocation().add(0.5, 0.5, 0.5));
    }

    // --- 3x3 Drill & Shovel

    private void handleAreaBreak(Player player, ItemStack tool, Block origin, boolean shovelOnly) {
        if (shovelOnly && !Tag.MINEABLE_SHOVEL.isTagged(origin.getType())) return;
        BlockFace face = resolveFace(player, origin);
        float originHardness = origin.getType().getHardness();
        boolean creative = player.getGameMode() == GameMode.CREATIVE;

        AmethystItems.spawnSparkle(origin.getLocation().add(0.5, 0.5, 0.5));
        breaking.add(player.getUniqueId());
        try {
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    if (a == 0 && b == 0) continue;
                    Block target = offsetOnPlane(origin, face, a, b);
                    if (!canAreaBreak(target, originHardness, shovelOnly)) continue;
                    if (creative) target.setType(Material.AIR);
                    else target.breakNaturally(tool);
                    AmethystItems.spawnSparkle(target.getLocation().add(0.5, 0.5, 0.5));
                }
            }
        } finally {
            breaking.remove(player.getUniqueId());
        }
        AmethystItems.playToolSound(origin.getLocation().add(0.5, 0.5, 0.5));
    }

    private BlockFace resolveFace(Player player, Block origin) {
        HitFace hit = lastHit.remove(player.getUniqueId());
        if (hit != null && hit.matches(origin)) return hit.face();
        RayTraceResult ray = player.rayTraceBlocks(6.5);
        if (ray != null && ray.getHitBlockFace() != null) return ray.getHitBlockFace();
        float pitch = player.getLocation().getPitch();
        if (pitch > 50 || pitch < -50) return BlockFace.UP;
        return player.getFacing();
    }

    private static Block offsetOnPlane(Block origin, BlockFace face, int a, int b) {
        return switch (face) {
            case EAST, WEST -> origin.getRelative(0, a, b);
            case UP, DOWN -> origin.getRelative(a, 0, b);
            default -> origin.getRelative(a, b, 0);
        };
    }

    private boolean canAreaBreak(Block block, float originHardness, boolean shovelOnly) {
        Material mat = block.getType();
        if (mat.isAir() || block.isLiquid()) return false;
        float hardness = mat.getHardness();
        if (hardness < 0) return false;
        if (originHardness == 0f && hardness > 0f) return false;
        if (shovelOnly && !Tag.MINEABLE_SHOVEL.isTagged(mat)) return false;
        return !protectedBlock(block);
    }

    private static boolean protectedBlock(Block block) {
        SMPCore plugin = SMPCore.get();
        if (plugin.spawners().at(block).isPresent()) return true;
        if (plugin.crates().isCrate(block)) return true;
        if (plugin.homes().at(block).isPresent()) return true;
        return false;
    }

    // --- Shard Booster & Gift Box

    private void activateBooster(Player player, ItemStack item, EquipmentSlot hand) {
        long hours = SMPCore.get().getConfig().getLong("amethyst.shard-booster-hours", 24);
        long mult = SMPCore.get().getConfig().getLong("amethyst.shard-booster-multiplier", 4);
        consumeOne(player, item, hand);
        PlayerSaves.soon(player);
        SMPCore.get().shardBoosters().activate(player.getUniqueId(), Duration.ofHours(hours).toMillis());
        AmethystItems.playEffects(player.getLocation().add(0, 1.0, 0), 22);
        Duration left = SMPCore.get().shardBoosters().remaining(player.getUniqueId());
        player.sendMessage(Text.of("Activated ", Text.GRAY, mult + "x " + Names.get().shard() + " Production", AmethystItems.color(),
            " (" + Text.countdown(left) + " remaining).", Text.GRAY));
    }

    private void unwrapGiftBox(Player player, ItemStack item, EquipmentSlot hand) {
        Long hours = AmethystItems.contentHours(item);
        consumeOne(player, item, hand);
        List<AmethystItems.Type> prizes = AmethystItems.rollGiftBox(ThreadLocalRandom.current());
        List<String> names = new ArrayList<>();
        for (AmethystItems.Type prize : prizes) {
            Items.give(player, AmethystItems.create(prize, hours));
            names.add(prize.label());
        }
        AmethystItems.playEffects(player.getLocation().add(0, 1.1, 0), 28);
        player.sendMessage(Text.of("Unwrapped ", Text.GRAY, String.join(", ", names), AmethystItems.color(), "!", Text.GRAY));
    }

    private static void consumeOne(Player player, ItemStack item, EquipmentSlot hand) {
        if (player.getGameMode() == GameMode.CREATIVE) return;
        item.subtract(1);
        if (item.getAmount() <= 0) {
            if (hand == EquipmentSlot.OFF_HAND) player.getInventory().setItemInOffHand(null);
            else player.getInventory().setItemInMainHand(null);
        }
    }

    // --- Never an ingredient: the result would be a plain item that lasts, or would copy the enchantments

    private static boolean hasAmethyst(Inventory inventory) {
        for (ItemStack item : inventory.getContents()) if (AmethystItems.isAmethyst(item)) return true;
        return false;
    }

    /** The crafting grid. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (!AmethystItems.isAmethyst(item)) continue;
            event.getInventory().setResult(null);
            return;
        }
    }

    /** Anvil, grindstone and smithing table. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareResult(PrepareResultEvent event) {
        if (hasAmethyst(event.getInventory())) event.setResult(null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState(false) instanceof Container crafter && hasAmethyst(crafter.getInventory())) event.setCancelled(true);
    }

    // --- Self Destruct sweep & Elytra fairy trail

    private boolean checkExpired(Player player, ItemStack item, EquipmentSlot hand) {
        long now = System.currentTimeMillis();
        if (!AmethystItems.isExpired(item, now)) return false;
        String name = AmethystItems.typeOf(item).orElseThrow().label();
        if (hand == EquipmentSlot.OFF_HAND) player.getInventory().setItemInOffHand(null);
        else player.getInventory().setItemInMainHand(null);
        notifyDestruct(player, name);
        return true;
    }

    /** Periodic task (every 30s), and after a change of names: updates timers and names, and removes expired items. */
    public void tickTimers() {
        Bukkit.getOnlinePlayers().forEach(this::update);
    }

    private void update(Player player) {
        long now = System.currentTimeMillis();
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            Optional<AmethystItems.Type> type = AmethystItems.typeOf(stack);
            if (type.isEmpty()) continue;
            if (AmethystItems.isExpired(stack, now)) {
                inv.setItem(i, null);
                notifyDestruct(player, type.get().label());
            } else if (AmethystItems.refresh(stack, now)) {
                inv.setItem(i, stack);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        update(event.getPlayer());
    }

    /** Items kept in chests since before a change of names, or with an old countdown. */
    @EventHandler(ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        Inventory opened = event.getInventory();
        if (opened.getHolder(false) instanceof Menu) return;
        long now = System.currentTimeMillis();
        for (int i = 0; i < opened.getSize(); i++) {
            ItemStack stack = opened.getItem(i);
            if (AmethystItems.refresh(stack, now)) opened.setItem(i, stack);
        }
    }

    /** Periodic task (every 10 ticks): subtle fairy trail for players gliding with an Amethyst Elytra. */
    public void tickElytraTrails() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isGliding()) continue;
            ItemStack chest = player.getInventory().getChestplate();
            if (AmethystItems.typeOf(chest).orElse(null) != AmethystItems.Type.ELYTRA) continue;
            if (AmethystItems.isExpired(chest, now)) {
                player.getInventory().setChestplate(null);
                notifyDestruct(player, AmethystItems.Type.ELYTRA.label());
                continue;
            }
            AmethystItems.spawnSparkle(player.getLocation().add(0, 0.4, 0));
        }
    }

    private static void notifyDestruct(Player player, String name) {
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.0f, 0.8f);
        player.sendMessage(Text.of("Your ", Text.GRAY, name, AmethystItems.color(), " self-destructed.", Text.OFF));
    }
}
