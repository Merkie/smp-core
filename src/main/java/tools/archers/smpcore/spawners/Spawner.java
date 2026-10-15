package tools.archers.smpcore.spawners;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.sell.SellService;

/**
 * A spawner bought from the shop: count spawners of one mob stacked in one block, and the drops
 * they've made, kept in the order they first appeared. Each kind of item is one entry, however
 * many stacks it fills.
 */
public final class Spawner {
    /** One kind of item (item has an amount of 1) and how many are stored. */
    static final class Entry {
        final ItemStack item;
        long amount;

        Entry(ItemStack item, long amount) {
            this.item = item;
            this.amount = amount;
        }
    }

    final String world;
    final int x, y, z;
    final EntityType mob;
    int count;
    final List<Entry> loot;

    Spawner(String world, int x, int y, int z, EntityType mob, int count, List<Entry> loot) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.mob = mob;
        this.count = count;
        this.loot = loot;
    }

    static String key(Block block) {
        return key(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    static String key(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }

    String key() {
        return key(world, x, y, z);
    }

    /** The middle of the block, or null if its world isn't loaded. */
    public Location center() {
        World w = Bukkit.getWorld(world);
        return w == null ? null : new Location(w, x + 0.5, y + 0.5, z + 0.5);
    }

    /** "Skeleton", "Zombified Piglin". */
    public String mobName() {
        return Text.titleCase(mob.getKey().getKey());
    }

    public long stored() {
        long total = 0;
        for (Entry entry : loot) total += entry.amount;
        return total;
    }

    public int count() { return count; }

    long capacity(long perSpawner) {
        return Math.multiplyExact(count, perSpawner);
    }

    /** Stores up to room of drop. Returns how many were stored. */
    long add(ItemStack drop, long room) {
        long amount = Math.min(drop.getAmount(), Math.max(0, room));
        if (amount == 0) return 0;
        for (Entry entry : loot) {
            if (entry.item.isSimilar(drop)) {
                entry.amount += amount;
                return amount;
            }
        }
        loot.add(new Entry(drop.asOne(), amount));
        return amount;
    }

    long amountOf(ItemStack item) {
        for (Entry entry : loot) if (entry.item.isSimilar(item)) return entry.amount;
        return 0;
    }

    /** Removes up to amount of item; returns how many were removed. */
    long take(ItemStack item, long amount) {
        for (Entry entry : loot) {
            if (!entry.item.isSimilar(item)) continue;
            long taken = Math.min(amount, entry.amount);
            entry.amount -= taken;
            if (entry.amount == 0) loot.remove(entry);
            return taken;
        }
        return 0;
    }

    /** The stored items as full stacks, in order, as the menu shows them. */
    List<ItemStack> stacks() {
        List<ItemStack> stacks = new ArrayList<>();
        for (Entry entry : loot) {
            int max = entry.item.getMaxStackSize();
            for (long left = entry.amount; left > 0; left -= max) stacks.add(entry.item.asQuantity((int) Math.min(max, left)));
        }
        return stacks;
    }

    long stackCount() {
        long count = 0;
        for (Entry entry : loot) count += (entry.amount - 1) / entry.item.getMaxStackSize() + 1;
        return count;
    }

    /** Materializes only the requested page, regardless of total stored loot. */
    List<ItemStack> page(long page) {
        List<ItemStack> stacks = new ArrayList<>();
        long skip = page * tools.archers.smpcore.menu.Buttons.PAGE_SIZE;
        for (Entry entry : loot) {
            int max = entry.item.getMaxStackSize();
            long count = (entry.amount - 1) / max + 1;
            if (skip >= count) { skip -= count; continue; }
            for (long index = skip; index < count && stacks.size() < tools.archers.smpcore.menu.Buttons.PAGE_SIZE; index++) {
                stacks.add(entry.item.asQuantity((int) Math.min(max, entry.amount - index * max)));
            }
            skip = 0;
            if (stacks.size() == tools.archers.smpcore.menu.Buttons.PAGE_SIZE) break;
        }
        return stacks;
    }

    List<SellService.Stock> stock() {
        return loot.stream().map(e -> new SellService.Stock(e.item.clone(), e.amount)).toList();
    }

    void stock(List<SellService.Stock> stock) {
        loot.clear();
        for (SellService.Stock entry : stock) loot.add(new Entry(entry.item().asOne(), entry.amount()));
    }

    byte[] pack() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(loot.size());
            for (Entry entry : loot) {
                byte[] data = entry.item.serializeAsBytes();
                out.writeInt(data.length);
                out.write(data);
                out.writeLong(entry.amount);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    static List<Entry> unpack(byte[] data) {
        List<Entry> loot = new ArrayList<>();
        if (data == null || data.length == 0) return loot;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                ItemStack item = ItemStack.deserializeBytes(in.readNBytes(in.readInt()));
                loot.add(new Entry(item, in.readLong()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return loot;
    }
}
