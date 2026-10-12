package tools.archers.smpcore.orders;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** "Orders -> Your Orders": your orders, then a New Order pane for each free slot up to your limit. */
public final class YourOrdersMenu extends Menu {
    private static final List<String> SORTS = List.of("Most Per Item", "Most Paid", "Recently Listed");
    private static final List<Comparator<Order>> ORDERS = List.of(
        Comparator.comparingLong(Order::price).reversed(),
        Comparator.comparingLong((Order o) -> o.price() * o.delivered()).reversed(),
        Comparator.comparingLong(Order::created).reversed());

    public YourOrdersMenu(Player player, int sort) {
        super(6, Text.smallCaps("Orders") + " -> " + Text.smallCaps("Your Orders"));
        Orders service = SMPCore.get().orders();
        List<Order> mine = new ArrayList<>(service.of(player.getUniqueId()));
        mine.sort(ORDERS.get(sort));
        int limit = service.limit(player);
        int slot = 0;
        for (Order order : mine) {
            if (slot >= Buttons.PAGE_SIZE) break;
            String status = order.open() ? "Open" : order.remaining() == 0 ? "Completed" : "Closed";
            String waiting = order.waiting() > 0 ? order.waiting() + " items to collect" : "Nothing to collect";
            button(slot++, OrdersMenu.display(order, status + " - " + waiting, "Click to manage"), e -> new ManageOrderMenu(player, order).open(player));
        }
        for (; slot < Buttons.PAGE_SIZE; slot++) {
            if (slot < limit) {
                button(slot, Icon.of(Material.GRAY_STAINED_GLASS_PANE).name(Text.of("New Order", Text.WHITE)).lore("Click to create new order").build(),
                    e -> new NewOrderMenu(player, NewOrderMenu.Draft.start()).open(player));
            } else {
                set(slot, Icon.of(Material.RED_STAINED_GLASS_PANE).name(Text.of("Max Orders", Text.RED)).lore(Text.of("+", Text.NAME, " access only.", Text.GRAY)).build());
            }
        }
        button(45, Buttons.back(), e -> OrdersMenu.open(player, null));
        button(48, Buttons.options(Material.CAULDRON, "Sort", SORTS, sort), e -> new YourOrdersMenu(player, Buttons.cycle(e, sort, SORTS.size())).open(player));
        button(49, Buttons.refresh(Material.ANVIL, "Refresh"), e -> new YourOrdersMenu(player, sort).open(player));
        set(50, Icon.of(Material.BOOK).name("Orders").lore("Request and deliver items").build());
    }
}
