package tools.archers.smpcore.amethyst;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.ShulkerBox;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.persistence.PersistentDataType;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.SMPCore;

/**
 * What the Sell Wand took out of containers. The money is on disk at once, the container only when the game saves its chunk,
 * up to minutes later: a crash in between would leave the player with both. So each sale is written down together with the
 * money, and its number goes into the chunk, which is saved together with its containers. A chunk that comes back after a
 * restart without the number is from before the sale, and what was sold is taken out again.
 */
public final class WandSales implements Listener {
    /** On a chunk: the newest sale in it. */
    private static final NamespacedKey NEWEST = new NamespacedKey("smpcore", "wand_sale");

    private record Place(String world, int x, int z) {
        static Place of(Chunk chunk) {
            return new Place(chunk.getWorld().getName(), chunk.getX(), chunk.getZ());
        }
    }

    private record Sale(long id, String world, int x, int y, int z, byte[] items) {
        Place place() {
            return new Place(world, x >> 4, z >> 4);
        }
    }

    private final Database db;
    /** Sales from before this start whose chunk hasn't been loaded since. */
    private final Map<Place, List<Sale>> unseen = new HashMap<>();
    /** The number of the newest sale. */
    private long last;

    public WandSales(Database db) {
        this.db = db;
        for (Sale sale : db.load("Sell Wand sale", "SELECT id, world, x, y, z, items FROM wand_sales ORDER BY id",
            r -> new Sale(r.getLong(1), r.getString(2), r.getInt(3), r.getInt(4), r.getInt(5), r.getBytes(6)))) {
            unseen.computeIfAbsent(sale.place(), place -> new ArrayList<>()).add(sale);
            last = sale.id();
        }
    }

    /** Writes down what was sold, in the transaction that pays for it: by container, since half of a double chest may be in another chunk. */
    void save(Map<Block, List<ItemStack>> sold) {
        sold.forEach((block, items) -> {
            last = Math.max(last + 1, System.currentTimeMillis()); // also newer than what chunks know if the database was replaced
            db.update("INSERT INTO wand_sales (id, world, x, y, z, items) VALUES (?, ?, ?, ?, ?, ?)",
                last, block.getWorld().getName(), block.getX(), block.getY(), block.getZ(), ItemStack.serializeItemsAsBytes(items));
            block.getChunk().getPersistentDataContainer().set(NEWEST, PersistentDataType.LONG, last);
        });
    }

    /** The container's own block for a slot: a double chest has two. */
    static Block block(Inventory inventory, int slot, Block clicked) {
        if (!(inventory.getHolder(false) instanceof DoubleChest chest)) return clicked;
        InventoryHolder half = slot < inventory.getSize() / 2 ? chest.getLeftSide(false) : chest.getRightSide(false);
        return half instanceof Container container ? container.getBlock() : clicked;
    }

    /** For the chunks that are there before this plugin is. */
    public void checkLoaded() {
        for (Place place : List.copyOf(unseen.keySet())) {
            World world = Bukkit.getWorld(place.world());
            if (world != null && world.isChunkLoaded(place.x(), place.z())) check(world.getChunkAt(place.x(), place.z()));
        }
    }

    @EventHandler
    public void onLoad(ChunkLoadEvent event) {
        if (!unseen.isEmpty()) check(event.getChunk());
    }

    private void check(Chunk chunk) {
        List<Sale> sales = unseen.remove(Place.of(chunk));
        if (sales == null) return;
        long newest = chunk.getPersistentDataContainer().getOrDefault(NEWEST, PersistentDataType.LONG, 0L);
        for (Sale sale : sales) {
            if (sale.id() <= newest) {
                db.update("DELETE FROM wand_sales WHERE id = ?", sale.id()); // the world has it
                continue;
            }
            if (chunk.getWorld().getBlockAt(sale.x(), sale.y(), sale.z()).getState(false) instanceof Container container) {
                take(container instanceof Chest chest ? chest.getBlockInventory() : container.getInventory(), ItemStack.deserializeItemsFromBytes(sale.items()));
                SMPCore.get().getLogger().info("After a crash, took out what a Sell Wand had sold from the container at " + sale.x() + " " + sale.y() + " " + sale.z() + " in " + sale.world() + ".");
            }
            // The row stays until a later start finds this chunk saved
            chunk.getPersistentDataContainer().set(NEWEST, PersistentDataType.LONG, sale.id());
        }
    }

    /** Takes items out of a container, and out of the shulker boxes in it as far as they aren't in the container itself. */
    private static void take(Inventory inventory, ItemStack[] sold) {
        Collection<ItemStack> left = inventory.removeItem(sold).values();
        for (int slot = 0; slot < inventory.getSize() && !left.isEmpty(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || !(item.getItemMeta() instanceof BlockStateMeta meta) || !(meta.getBlockState() instanceof ShulkerBox box) || box.getInventory().isEmpty()) continue;
            left = box.getInventory().removeItem(left.toArray(ItemStack[]::new)).values();
            meta.setBlockState(box);
            item.setItemMeta(meta);
            inventory.setItem(slot, item);
        }
    }
}
