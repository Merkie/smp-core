package tools.archers.smpcore.auction;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** A hopper: put the item to list in the middle slot, confirm, then type its price. */
public final class InsertItemMenu extends Menu {
    private static final int SLOT = 2;

    public InsertItemMenu(Player player) {
        super(InventoryType.HOPPER, Text.smallCaps("Insert Item"));
        button(0, Icon.of(Material.RED_STAINED_GLASS_PANE).name("Cancel").lore("Click to cancel").build(), e -> close(player));
        fill(Icon.filler(Material.GRAY_STAINED_GLASS_PANE), 1, 3);
        button(4, Icon.of(Material.LIME_STAINED_GLASS_PANE).name("Confirm").lore("Click to confirm").build(), e -> {
            List<ItemStack> items = takeStorage();
            if (items.isEmpty()) {
                player.sendMessage(Text.error("Put the item you want to sell in the middle slot."));
                return;
            }
            ItemStack item = items.getFirst();
            close(player);
            SMPCore.get().prompt().ask(player, "How much do you want to sell it for?", text -> {
                long price = YourListingsMenu.price(player, text);
                if (price < 0) Items.give(player, item);
                else YourListingsMenu.confirm(player, item, price);
            }, () -> Items.give(player, item));
        });
    }

    @Override
    public boolean isStorage(int slot) {
        return slot == SLOT;
    }

    @Override
    public void closed(Player player) {
        Items.give(player, takeStorage());
    }
}
