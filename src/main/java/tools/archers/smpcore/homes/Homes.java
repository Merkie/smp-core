package tools.archers.smpcore.homes;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.teleport.Teleports;

/**
 * BagelSMP's homes. /sethome swaps the held item for a Home Bed; placing it sets the home there, and
 * scrolling away or moving it cancels. A home bed opens a menu instead of being slept in: its settings
 * for the owner, the owner's head for anyone else. Anyone can break it after confirming, which
 * deletes the home without dropping the bed.
 */
public final class Homes implements Listener {
    /** The most homes.limit and homes.plus-limit can be: what fits in a row of the menu beside a team home. */
    public static final int MAX_SLOTS = 8;
    /** Marks a Home Bed item, holding the home slot it sets. */
    public static final NamespacedKey BED_KEY = new NamespacedKey("smpcore", "home_bed");
    /** What somebody in a world of homes.blocked-worlds is told. */
    public static final String NOT_HERE = "You can't set a home here.";

    /** A /sethome in progress: the hotbar slot the bed replaced and what was there. */
    private record Pending(int slot, int hotbar, ItemStack original) {}

    private final Database db;
    private final Map<UUID, Pending> pending = new HashMap<>();

    public Homes(Database db) {
        this.db = db;
    }

    public List<Home> of(UUID owner) {
        return db.query("SELECT uuid, slot, name, world, x, y, z, color, respawn FROM homes WHERE uuid = ? ORDER BY slot", Homes::read, owner);
    }

    public Optional<Home> get(UUID owner, int slot) {
        return db.first("SELECT uuid, slot, name, world, x, y, z, color, respawn FROM homes WHERE uuid = ? AND slot = ?", Homes::read, owner, slot);
    }

    /** The home whose bed this block is part of. */
    public Optional<Home> at(Block block) {
        Block foot = foot(block);
        if (foot == null) return Optional.empty();
        return db.first("SELECT uuid, slot, name, world, x, y, z, color, respawn FROM homes WHERE world = ? AND x = ? AND y = ? AND z = ?",
            Homes::read, foot.getWorld().getName(), foot.getX(), foot.getY(), foot.getZ());
    }

    private static Home read(ResultSet r) throws SQLException {
        return new Home(UUID.fromString(r.getString(1)), r.getInt(2), r.getString(3), r.getString(4), r.getInt(5), r.getInt(6), r.getInt(7),
            DyeColor.valueOf(r.getString(8)), r.getInt(9) == 1);
    }

    public int limit(Player player) {
        int limit = SMPCore.get().getConfig().getInt(player.hasPermission("smpcore.plus") ? "homes.plus-limit" : "homes.limit");
        return Math.max(0, Math.min(MAX_SLOTS, limit));
    }

    /** Home slots in the menu: homes.limit of them are free, and + players get homes.plus-limit. */
    public int slots() {
        var config = SMPCore.get().getConfig();
        return Math.min(MAX_SLOTS, Math.max(config.getInt("homes.limit"), config.getInt("homes.plus-limit")));
    }

    /** Whether homes.blocked-worlds has this world, by its name or its key ("minecraft:the_nether"). */
    public static boolean isBlocked(World world) {
        List<String> blocked = SMPCore.get().getConfig().getStringList("homes.blocked-worlds");
        return blocked.stream().anyMatch(name -> name.equalsIgnoreCase(world.getName()) || name.equalsIgnoreCase(world.getKey().toString()));
    }

    // --- /sethome

    /** Gives the player a Home Bed for a slot (the first free one if null). */
    public void startSetHome(Player player, Integer slot) {
        if (isBlocked(player.getWorld())) {
            player.sendMessage(Text.error(NOT_HERE));
            return;
        }
        if (slot == null) {
            List<Home> homes = of(player.getUniqueId());
            for (int i = 1; i <= limit(player) && slot == null; i++) {
                int n = i;
                if (homes.stream().noneMatch(h -> h.slot() == n)) slot = i;
            }
            if (slot == null) {
                player.sendMessage(Text.error("All your homes are set. Use /sethome (number) to move one."));
                return;
            }
        }
        if (slot < 1 || slot > slots()) {
            player.sendMessage(Text.error("Usage: /sethome [1-" + slots() + "]"));
            return;
        }
        if (slot > limit(player)) {
            player.sendMessage(needPlus());
            return;
        }
        Pending previous = pending.remove(player.getUniqueId());
        if (previous != null) restore(player, previous);
        int hotbar = player.getInventory().getHeldItemSlot();
        ItemStack held = player.getInventory().getItem(hotbar);
        pending.put(player.getUniqueId(), new Pending(slot, hotbar, held == null || held.isEmpty() ? null : held.clone()));
        DyeColor color = get(player.getUniqueId(), slot).map(Home::color).orElse(DyeColor.ORANGE);
        player.getInventory().setItem(hotbar, bedItem(slot, color));
        SMPCore.get().effects().tell(player, Text.of("Place the bed where you want your home.", Text.GRAY));
    }

    private static ItemStack bedItem(int slot, DyeColor color) {
        ItemStack bed = Icon.of(Home.bed(color)).name(Text.of(Text.smallCaps("Home Bed"), Text.NAME))
            .lore(Text.of("Place it where you want your home.", Text.GRAY)).build();
        bed.editMeta(meta -> meta.getPersistentDataContainer().set(BED_KEY, PersistentDataType.INTEGER, slot));
        return bed;
    }

    public static boolean isHomeBed(ItemStack item) {
        return item != null && item.getItemMeta() != null && item.getItemMeta().getPersistentDataContainer().has(BED_KEY);
    }

    /** "You need Archer+ for this home." */
    public static Component needPlus() {
        return Text.of("You need ", Text.RED).append(SMPCore.get().brand().plus()).append(Text.of(" for this home.", Text.RED));
    }

    /**
     * Whether a Home Bed stands in for something in this player's inventory. That thing comes back to its slot, or beside it, when the bed
     * is placed or put away, so until then the inventory isn't what they have.
     */
    public boolean isSetting(Player player) {
        if (pending.containsKey(player.getUniqueId()) || isHomeBed(player.getItemOnCursor())) return true;
        for (ItemStack item : player.getInventory().getContents()) if (isHomeBed(item)) return true;
        return false;
    }

    /** Ends a /sethome: the bed goes and the item it replaced comes back. */
    private void cancel(Player player, boolean tell) {
        Pending p = pending.remove(player.getUniqueId());
        if (p == null) return;
        // Next tick, after the event that triggered this has put the bed wherever it was going
        SMPCore.later(() -> restore(player, p));
        if (tell) SMPCore.get().effects().tell(player, Text.of("Home creation cancelled.", Text.GRAY));
    }

    private static void restore(Player player, Pending p) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getSize(); i++) if (isHomeBed(inventory.getItem(i))) inventory.setItem(i, null);
        if (isHomeBed(player.getItemOnCursor())) player.setItemOnCursor(null);
        ItemStack there = inventory.getItem(p.hotbar());
        if (there == null || there.isEmpty()) inventory.setItem(p.hotbar(), p.original());
        else if (p.original() != null) Items.give(player, p.original());
    }

    /** For a server stop: every Home Bed goes back to what it replaced. */
    public void cancelAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Pending p = pending.remove(player.getUniqueId());
            if (p != null) restore(player, p);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!isHomeBed(event.getItemInHand())) return;
        Player player = event.getPlayer();
        Pending p = pending.remove(player.getUniqueId());
        if (p == null || !(event.getBlockPlaced().getBlockData() instanceof Bed)) {
            event.setCancelled(true);
            if (p != null) pending.put(player.getUniqueId(), p);
            return;
        }
        if (isBlocked(event.getBlockPlaced().getWorld())) { // they came here with the bed in hand
            event.setCancelled(true);
            player.sendMessage(Text.error(NOT_HERE));
            SMPCore.later(() -> restore(player, p));
            return;
        }
        Block foot = event.getBlockPlaced();
        DyeColor color = DyeColor.valueOf(event.getItemInHand().getType().name().replace("_BED", ""));
        Optional<Home> old = get(player.getUniqueId(), p.slot());
        old.map(Home::foot).ifPresent(Homes::removeBed);
        db.update("INSERT INTO homes (uuid, slot, name, world, x, y, z, color, respawn) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT (uuid, slot) DO UPDATE SET world = excluded.world, x = excluded.x, y = excluded.y, z = excluded.z, color = excluded.color",
            player.getUniqueId(), p.slot(), old.map(Home::name).orElse(null), foot.getWorld().getName(), foot.getX(), foot.getY(), foot.getZ(),
            color.name(), 0);
        SMPCore.get().effects().tell(player, Text.of("Home ", Text.GRAY, String.valueOf(p.slot()), Text.NAME, " set.", Text.GRAY));
        SMPCore.later(() -> restore(player, p));
    }

    @EventHandler
    public void onScroll(PlayerItemHeldEvent event) {
        if (pending.containsKey(event.getPlayer().getUniqueId())) cancel(event.getPlayer(), true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (!isHomeBed(event.getItemDrop().getItemStack())) return;
        event.setCancelled(true);
        cancel(event.getPlayer(), true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (!isHomeBed(event.getMainHandItem()) && !isHomeBed(event.getOffHandItem())) return;
        event.setCancelled(true);
        cancel(event.getPlayer(), true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !pending.containsKey(player.getUniqueId())) return;
        boolean bed = isHomeBed(event.getCurrentItem()) || isHomeBed(event.getCursor())
            || (event.getClick() == ClickType.NUMBER_KEY && isHomeBed(player.getInventory().getItem(event.getHotbarButton())));
        if (!bed) return;
        event.setCancelled(true);
        cancel(player, true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (!isHomeBed(event.getOldCursor()) || !(event.getWhoClicked() instanceof Player player)) return;
        event.setCancelled(true);
        cancel(player, true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Pending p = pending.remove(event.getPlayer().getUniqueId());
        if (p == null) return;
        event.getDrops().removeIf(Homes::isHomeBed);
        if (event.getKeepInventory()) SMPCore.later(() -> restore(event.getPlayer(), p));
        else if (p.original() != null) event.getDrops().add(p.original());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Pending p = pending.remove(event.getPlayer().getUniqueId());
        if (p != null) restore(event.getPlayer(), p);
    }

    // --- Home beds in the world

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null || !(event.getClickedBlock().getBlockData() instanceof Bed)) return;
        Home home = at(event.getClickedBlock()).orElse(null);
        if (home == null) return;
        event.setCancelled(true); // no sleeping, setting spawn or exploding in the Nether
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (home.owner().equals(player.getUniqueId())) new HomeMenu(player, home).open(player);
        else new HomeMenu.Visitor(player, home).open(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (!(event.getBlock().getBlockData() instanceof Bed)) return;
        Home home = at(event.getBlock()).orElse(null);
        if (home == null) return;
        event.setCancelled(true);
        confirmBreak(event.getPlayer(), home);
    }

    private void confirmBreak(Player player, Home home) {
        boolean own = home.owner().equals(player.getUniqueId());
        String owner = Bukkit.getOfflinePlayer(home.owner()).getName();
        Icon shown = Icon.of(home.bedMaterial());
        if (own) {
            shown.name(Text.of(Text.smallCaps("Break Home " + home.slot()), Text.NAME)).lore("Breaking this bed deletes home " + home.slot() + ".");
        } else {
            shown.name(Text.of(Text.smallCaps("Break " + owner + "'s Home"), Text.NAME)).lore("This bed is " + owner + "'s home.", "Breaking it deletes their home.");
        }
        new ConfirmMenu("Break Home", shown.build(), "Click to cancel", "Click to confirm").onConfirm(p -> {
            Home still = get(home.owner(), home.slot()).filter(h -> h.x() == home.x() && h.y() == home.y() && h.z() == home.z() && h.world().equals(home.world())).orElse(null);
            if (still == null) return;
            delete(still);
            if (own) {
                SMPCore.get().effects().tell(p, Text.of("Home ", Text.GRAY, String.valueOf(home.slot()), Text.NAME).append(home.name() == null
                    ? Text.of(" deleted.", Text.GRAY) : Text.of(" ", Text.GRAY, home.name(), Text.WHITE, " deleted.", Text.GRAY)));
                return;
            }
            p.sendMessage(Text.of("You broke ", Text.GRAY, owner, Text.NAME, "'s home.", Text.GRAY));
            Player ownerOnline = Bukkit.getPlayer(home.owner());
            if (ownerOnline != null) {
                ownerOnline.sendMessage(Text.of(p.getName(), Text.NAME, " broke your home ", Text.GRAY, String.valueOf(home.slot()), Text.NAME, ".", Text.GRAY));
            }
        }).open(player);
    }

    /** Removes the home and its bed, which drops nothing. */
    public void delete(Home home) {
        db.update("DELETE FROM homes WHERE uuid = ? AND slot = ?", home.owner(), home.slot());
        Block foot = home.foot();
        if (foot != null) removeBed(foot);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isHomeBed);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isHomeBed);
    }

    // Pistons destroy beds, which would leave a home with no bed
    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isHomeBed)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isHomeBed)) event.setCancelled(true);
    }

    private boolean isHomeBed(Block block) {
        return block.getBlockData() instanceof Bed && at(block).isPresent();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Home home = of(event.getPlayer().getUniqueId()).stream().filter(Home::respawn).findFirst().orElse(null);
        Location spot = home == null ? null : standSpot(home);
        if (spot != null) event.setRespawnLocation(spot);
    }

    // --- Changes from the menus

    public void rename(Home home, String name) {
        db.update("UPDATE homes SET name = ? WHERE uuid = ? AND slot = ?", name, home.owner(), home.slot());
    }

    /** The next dye color, on the bed in the world too. */
    public Home cycleColor(Home home) {
        DyeColor next = DyeColor.values()[(home.color().ordinal() + 1) % DyeColor.values().length];
        Block foot = home.foot();
        if (foot != null && foot.getBlockData() instanceof Bed bed) {
            Block head = foot.getRelative(bed.getFacing());
            for (Block half : List.of(foot, head)) {
                if (!(half.getBlockData() instanceof Bed old)) continue;
                Bed recolored = (Bed) Home.bed(next).createBlockData();
                recolored.setFacing(old.getFacing());
                recolored.setPart(old.getPart());
                half.setBlockData(recolored, false);
            }
        }
        db.update("UPDATE homes SET color = ? WHERE uuid = ? AND slot = ?", next.name(), home.owner(), home.slot());
        return get(home.owner(), home.slot()).orElse(home);
    }

    public void setRespawn(Home home) {
        db.transaction(() -> {
            db.update("UPDATE homes SET respawn = 0 WHERE uuid = ?", home.owner());
            db.update("UPDATE homes SET respawn = 1 WHERE uuid = ? AND slot = ?", home.owner(), home.slot());
        });
    }

    /** Teleports the player to their home after the countdown. BagelSMP says nothing on arrival. */
    public void teleport(Player player, Home home) {
        // Homes set with a + rank that has ended stay, but need it again
        if (home.slot() > limit(player)) {
            player.sendMessage(needPlus());
            return;
        }
        Teleports.countdown(player, () -> {
            Home now = get(home.owner(), home.slot()).orElse(null);
            if (now == null) return;
            Location spot = standSpot(now);
            if (spot != null) {
                SMPCore.get().cupid().teleport(player, spot);
                return;
            }
            delete(now);
            player.sendMessage(Text.error("Home " + home.slot() + "'s bed is gone, so the home was deleted."));
        });
    }

    /** Beside the bed, like waking up: a free spot around it with ground below, or on top of it. Null if the bed is gone. */
    public static Location standSpot(Home home) {
        Block foot = home.foot();
        if (foot == null || !(foot.getBlockData() instanceof Bed bed)) return null;
        Block head = foot.getRelative(bed.getFacing());
        for (Block half : List.of(foot, head)) {
            for (BlockFace face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST,
                BlockFace.NORTH_EAST, BlockFace.NORTH_WEST, BlockFace.SOUTH_EAST, BlockFace.SOUTH_WEST)) {
                Block feet = half.getRelative(face);
                if (feet.getType().isSolid() || feet.isLiquid() || feet.getRelative(BlockFace.UP).getType().isSolid()) continue;
                if (!feet.getRelative(BlockFace.DOWN).getType().isSolid()) continue;
                return feet.getLocation().add(0.5, 0, 0.5);
            }
        }
        return foot.getLocation().add(0.5, 0.5625, 0.5);
    }

    /** The bed's foot block, from either half. */
    static Block foot(Block block) {
        if (!(block.getBlockData() instanceof Bed bed)) return null;
        return bed.getPart() == Bed.Part.FOOT ? block : block.getRelative(bed.getFacing().getOppositeFace());
    }

    private static void removeBed(Block foot) {
        if (!(foot.getBlockData() instanceof Bed bed)) return;
        Block head = foot.getRelative(bed.getFacing());
        if (head.getBlockData() instanceof Bed) head.setType(Material.AIR, false);
        foot.setType(Material.AIR, false);
    }
}
