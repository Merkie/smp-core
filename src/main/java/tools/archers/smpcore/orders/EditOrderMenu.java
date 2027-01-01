package tools.archers.smpcore.orders;

import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** "Orders -> Edit Order", one of your orders: cancel it (refunding what wasn't delivered) or collect what was. Closing it goes back. */
public final class EditOrderMenu extends Menu {
    /** How many stacks Collect names before "and 36.5K more...". */
    private static final int NAMED = 3;

    private final Consumer<Player> back;

    public EditOrderMenu(Player player, Order order) {
        this(player, order, p -> new YourOrdersMenu(p, 2).open(p));
    }

    public EditOrderMenu(Player player, Order order, Consumer<Player> back) {
        super(3, Text.smallCaps("Orders") + " -> " + Text.smallCaps("Edit Order"));
        this.back = back;
        fill(Icon.filler(Material.GRAY_STAINED_GLASS_PANE), 0, 1, 2, 9, 11, 18, 19, 20);
        set(10, OrdersMenu.owned(order));
        if (order.open()) {
            button(13, Buttons.cancel().lore("Click to cancel this order").build(),
                e -> new ConfirmMenu("Orders -> Cancel Order", OrdersMenu.owned(order), "Click to return", "Click to cancel order", 10, 16)
                    .onConfirm(p -> {
                        SMPCore.get().orders().cancel(order);
                        p.sendMessage(Text.of("You cancelled the order successfully.", Text.GRAY));
                        back.accept(p);
                    })
                    .back(p -> new EditOrderMenu(p, order, back).open(p))
                    .open(player));
        }
        Icon collect = Icon.of(Material.CHEST).name("Collect").lore("Click to collect items");
        int more = order.waiting();
        for (ItemStack stack : order.stored.subList(0, Math.min(NAMED, order.stored.size()))) {
            collect.lore(Text.of(Catalog.name(stack) + " x" + stack.getAmount(), Text.GRAY));
            more -= stack.getAmount();
        }
        if (more > 0) collect.lore(Text.of("and " + Money.number(more) + " more...", Text.GRAY));
        button(order.open() ? 15 : 13, collect.build(), e -> {
            if (order.stored.isEmpty()) player.sendMessage(Text.error("Nothing has been delivered yet."));
            else new CollectMenu(player, order).open(player);
        });
    }

    @Override
    public void left(Player player) {
        back.accept(player);
    }
}
