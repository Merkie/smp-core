package tools.archers.smpcore.sell;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BlockStateMeta;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;

/** /sellall and /sellhand: the /sell chest without the chest. Worn armor and the off hand stay out of it. */
public final class QuickSell {
    /** The slots of an inventory without armor and off hand. */
    private static final int STORAGE = 36;

    private QuickSell() {}

    public static void all(Player player) {
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> items = new ArrayList<>();
        for (int slot = 0; slot < STORAGE; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || !canSell(item)) continue; // what can't be sold stays in its slot
            items.add(item);
            inventory.setItem(slot, null);
        }
        if (items.isEmpty()) player.sendMessage(Text.error("You have nothing that can be sold."));
        else sell(player, items);
    }

    public static void hand(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.isEmpty()) player.sendMessage(Text.error("Hold the item you want to sell."));
        else if (!canSell(held)) player.sendMessage(Text.error("That item can't be sold."));
        else {
            player.getInventory().setItemInMainHand(null);
            sell(player, List.of(held));
        }
    }

    /** Whether /sell takes this item, or something out of this shulker box. */
    private static boolean canSell(ItemStack item) {
        SellService sell = SMPCore.get().sell();
        if (sell.sellable(item)) return true;
        if (!(item.getItemMeta() instanceof BlockStateMeta meta) || !(meta.getBlockState() instanceof ShulkerBox box)) return false;
        for (ItemStack inside : box.getInventory().getContents()) if (inside != null && !inside.isEmpty() && sell.sellable(inside)) return true;
        return false;
    }

    /** What the player sees of a sale. */
    public static void tell(Player player, long total, long count) {
        player.updateInventory(); // worth tooltips follow a new multiplier
        player.sendMessage(Text.of("+" + Money.brief(total), Text.MONEY));
        SMPCore.get().effects().hotbar(player, Text.of("Sold " + Money.number(count) + " items for ", Text.GRAY, Money.brief(total), Text.MONEY));
    }

    /** Sells items that were already taken from the player. What can't be sold goes back to them. */
    static void sell(Player player, List<ItemStack> items) {
        SellService.Sale sale = SMPCore.get().sell().sell(player, items);
        Items.give(player, sale.kept());
        if (sale.total() > 0) {
            PlayerSaves.soon(player);
            tell(player, sale.total(), sale.count());
        }
        if (!sale.kept().isEmpty()) player.sendMessage(Text.of("Items that can't be sold were returned to you.", Text.GRAY));
    }
}
