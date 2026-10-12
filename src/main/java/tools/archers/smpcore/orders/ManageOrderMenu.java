package tools.archers.smpcore.orders;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** One of your orders: collect delivered items, or cancel it for a refund of the undelivered part. */
public final class ManageOrderMenu extends Menu {
    public ManageOrderMenu(Player player, Order order) {
        super(3, Text.smallCaps("Orders") + " -> " + Text.smallCaps("Your Order"));
        Orders orders = SMPCore.get().orders();
        button(11, Icon.of(Material.CHEST).name("Collect Items").lore(order.waiting() + " items waiting").build(), e -> {
            if (order.waiting() == 0) {
                player.sendMessage(Text.error("Nothing has been delivered yet."));
                return;
            }
            orders.collect(player, order);
            reopen(player, order);
        });
        set(13, OrdersMenu.display(order));
        if (order.open()) {
            long refund = order.price() * order.remaining();
            button(15, Icon.of(Material.BARRIER).name("Cancel Order").lore("Refunds " + Money.brief(refund) + " for the", order.remaining() + " items not delivered").build(),
                e -> new ConfirmMenu("Cancel Order", OrdersMenu.display(order), "Click to keep the order", "Click to cancel it and get " + Money.brief(refund))
                    .onConfirm(p -> {
                        orders.cancel(order);
                        p.sendMessage(Text.of("Order cancelled. ", Text.GRAY, Money.brief(refund), Text.MONEY, " was refunded.", Text.GRAY));
                        reopen(p, order);
                    })
                    .back(p -> new ManageOrderMenu(p, order).open(p))
                    .open(player));
        }
        button(22, Buttons.back(), e -> new YourOrdersMenu(player, 2).open(player));
    }

    /** Back to this order, or to Your Orders once it's gone. */
    private static void reopen(Player player, Order order) {
        if (SMPCore.get().orders().get(order.id()).isPresent()) new ManageOrderMenu(player, order).open(player);
        else new YourOrdersMenu(player, 2).open(player);
    }
}
