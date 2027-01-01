package tools.archers.smpcore.orders;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.inventory.ItemStack;

/**
 * A buy order: the owner paid amount * price up front; deliverers are paid from that and their items
 * wait in stored until the owner collects them. A closed order (completed, cancelled or expired)
 * stays until its items are collected.
 */
public final class Order {
    final long id;
    final UUID owner;
    final String ownerName;
    final String item;
    final int amount;
    final long price;
    final long created;
    final long expires;
    int delivered;
    boolean open;
    final List<ItemStack> stored;

    Order(long id, UUID owner, String ownerName, String item, int amount, int delivered, long price, long created, long expires, boolean open, List<ItemStack> stored) {
        this.id = id;
        this.owner = owner;
        this.ownerName = ownerName;
        this.item = item;
        this.amount = amount;
        this.delivered = delivered;
        this.price = price;
        this.created = created;
        this.expires = expires;
        this.open = open;
        this.stored = stored;
    }

    public long id() { return id; }
    public UUID owner() { return owner; }
    public String ownerName() { return ownerName; }
    /** An NPC's order, see {@link Orders#show}. */
    public boolean npc() { return id < 0; }
    public String item() { return item; }
    public int amount() { return amount; }
    public int delivered() { return delivered; }
    public long price() { return price; }
    public long created() { return created; }
    public long expires() { return expires; }
    public boolean open() { return open; }

    public int remaining() {
        return amount - delivered;
    }

    public int waiting() {
        return stored.stream().mapToInt(ItemStack::getAmount).sum();
    }

    static byte[] pack(List<ItemStack> items) {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(items.size());
            ItemStack last = null;
            byte[] data = null;
            for (ItemStack item : items) {
                // A big order is thousands of equal stacks, written again with every delivery
                if (last == null || !item.equals(last)) data = item.serializeAsBytes();
                last = item;
                out.writeInt(data.length);
                out.write(data);
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<ItemStack> unpack(byte[] packed) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(packed))) {
            int count = in.readInt();
            List<ItemStack> items = new ArrayList<>(count);
            for (int i = 0; i < count; i++) items.add(ItemStack.deserializeBytes(in.readNBytes(in.readInt())));
            return items;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
