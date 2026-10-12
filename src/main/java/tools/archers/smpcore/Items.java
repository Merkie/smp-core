package tools.archers.smpcore;

import java.util.Collection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class Items {
    private Items() {}

    /** Puts items in the player's inventory, dropping whatever doesn't fit at their feet. */
    public static void give(Player player, Collection<ItemStack> items) {
        if (items.isEmpty()) return;
        var leftover = player.getInventory().addItem(items.toArray(ItemStack[]::new));
        for (ItemStack item : leftover.values()) player.getWorld().dropItemNaturally(player.getLocation(), item);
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
