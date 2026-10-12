package tools.archers.smpcore.orders;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** "Orders -> Edit Order", one of your orders: cancel it (refunding what wasn't delivered) or collect what was. */
public final class EditOrderMenu extends Menu {
    public EditOrderMenu(Player player, Order order) {
        super(3, Text.smallCaps("Orders") + " -> " + Text.smallCaps("Edit Order"));
        Orders orders = SMPCore.get().orders();
        fill(Icon.filler(Material.GRAY_STAINED_GLASS_PANE), 0, 1, 2, 9, 11, 18, 19, 20);
        set(10, OrdersMenu.owned(order));
        if (order.open()) {
            button(13, Buttons.cancel().lore("Click to cancel this order").build(),
                e -> new ConfirmMenu("Orders -> Cancel Order", OrdersMenu.owned(order), "Click to return", "Click to cancel order", 10, 16)
                    .onConfirm(p -> {
                        orders.cancel(order);
                        p.sendMessage(Text.of("You cancelled the order successfully.", Text.GRAY));
                        new YourOrdersMenu(p, 2).open(p);
                    })
                    .back(p -> new EditOrderMenu(p, order).open(p))
                    .open(player));
        }
        button(15, Icon.of(Material.CHEST).name("Collect").lore("Click to collect items")
            .lore(Text.of(order.waiting() + " items waiting", Text.GRAY)).build(), e -> {
            if (order.waiting() == 0) {
                player.sendMessage(Text.error("Nothing has been delivered yet."));
                return;
            }
            orders.collect(player, order);
            if (orders.get(order.id()).isPresent()) new EditOrderMenu(player, order).open(player);
            else new YourOrdersMenu(player, 2).open(player);
        });
    }
}
