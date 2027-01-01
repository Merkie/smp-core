package tools.archers.smpcore;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.zip.GZIPInputStream;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

public final class Items {
    /** Other plugins put this (a boolean) on items that players shouldn't lose to /sell or /orders by accident. */
    public static final NamespacedKey KEEP = new NamespacedKey("smpcore", "keep");

    private Items() {}

    public static boolean isKept(ItemStack item) {
        return item.getPersistentDataContainer().has(KEEP);
    }

    /**
     * Whether an item holds more than max-item-kilobytes of data, such as a shulker box full of written books. A page of
     * those is too large for the game to send, and whoever opens it is disconnected.
     */
    public static boolean isTooLarge(ItemStack item) {
        return isLargerThan(item.serializeAsBytes(), SMPCore.get().getConfig().getLong("max-item-kilobytes", 32) * 1024);
    }

    /** Whether gzipped data unpacks to more than max bytes. It stops counting there. */
    static boolean isLargerThan(byte[] gzipped, long max) {
        try (var in = new GZIPInputStream(new ByteArrayInputStream(gzipped))) {
            in.skipNBytes(max);
            return in.read() >= 0;
        } catch (EOFException e) {
            return false;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Puts items in the player's inventory. Whatever doesn't fit drops at their feet, where only they can pick it up. */
    public static void give(Player player, Collection<ItemStack> items) {
        if (items.isEmpty()) return;
        var leftover = player.getInventory().addItem(items.toArray(ItemStack[]::new));
        for (ItemStack item : leftover.values()) player.getWorld().dropItem(player.getLocation(), item, drop -> {
            drop.setVelocity(new Vector()); // items are thrown a block or two otherwise, out of reach or into lava
            drop.setOwner(player.getUniqueId());
            drop.setCanMobPickup(false);
        });
    }

    public static void give(Player player, ItemStack item) {
        give(player, java.util.List.of(item));
    }

    /** How many of item fit in the player's main inventory. */
    public static int room(Player player, ItemStack item) {
        int room = 0;
        for (ItemStack there : player.getInventory().getStorageContents()) {
            if (there == null || there.isEmpty()) room += item.getMaxStackSize();
            else if (there.isSimilar(item)) room += Math.max(0, there.getMaxStackSize() - there.getAmount());
        }
        return room;
    }
}
