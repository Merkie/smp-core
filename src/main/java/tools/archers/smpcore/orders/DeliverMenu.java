package tools.archers.smpcore.orders;

import java.util.List;
import java.util.Objects;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Menu;

/** "Orders -> Deliver Items": put matching items in, close to deliver them. Anything else comes back. */
public final class DeliverMenu extends Menu {
    private final Order order;

    public DeliverMenu(Player player, Order order) {
        super(4, Text.smallCaps("Orders") + " -> " + Text.smallCaps("Deliver Items"));
        this.order = order;
    }

    @Override
    public boolean isStorage(int slot) {
        return true;
    }

    @Override
    public void closed(Player player) {
        List<ItemStack> items = takeStorage();
        if (items.isEmpty()) return;
        boolean open = order.open();
        List<ItemStack> kept = SMPCore.get().orders().deliver(player, order, items);
        Items.give(player, kept);
        List<String> refused = open ? kept.stream().map(item -> SMPCore.get().orders().refusal(order, item)).filter(Objects::nonNull).distinct().toList() : List.of();
        for (String why : refused) player.sendMessage(Text.error(why));
        if (refused.isEmpty() && count(kept) == count(items)) {
            player.sendMessage(Text.error(open ? "None of those items match this order." : "That order is no longer open."));
        }
    }

    private static int count(List<ItemStack> items) {
        return items.stream().mapToInt(ItemStack::getAmount).sum();
    }
}
