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

/** "Orders -> Your Orders": your orders, then a New Order pane for each free slot up to your limit. Closing it goes back to /orders. */
public final class YourOrdersMenu extends Menu {
    private static final List<String> SORTS = List.of("Most Per Item", "Most Paid", "Recently Listed");
    private static final List<Comparator<Order>> ORDERS = List.of(
        Comparator.comparingLong(Order::price).reversed(),
        Comparator.comparingLong((Order o) -> o.price() * o.delivered()).reversed(),
        Comparator.comparingLong(Order::created).reversed());

    public YourOrdersMenu(Player player, int sort) {
        this(player, sort, 0);
    }

    public YourOrdersMenu(Player player, int sort, int requestedPage) {
        super(6, Text.smallCaps("Orders") + " -> " + Text.smallCaps("Your Orders"));
        Orders service = SMPCore.get().orders();
        List<Order> mine = new ArrayList<>(service.of(player.getUniqueId()));
        mine.sort(ORDERS.get(sort));
        int limit = service.limit(player);
        int total = Math.max(limit, mine.size());
        int page = Buttons.page(requestedPage, total);
        int start = page * Buttons.PAGE_SIZE;
        int slot = 0;
        for (Order order : mine.subList(Math.min(start, mine.size()), (int) Math.min((long) start + Buttons.PAGE_SIZE, mine.size()))) {
            button(slot++, OrdersMenu.owned(order), e -> new EditOrderMenu(player, order, p -> new YourOrdersMenu(p, sort, page).open(p)).open(player));
        }
        for (; slot < Buttons.PAGE_SIZE; slot++) {
            if (start + slot < limit) {
                button(slot, Icon.of(Material.GRAY_STAINED_GLASS_PANE).name(Text.of("New Order", Text.accent())).lore("Click to create new order").build(),
                    e -> new NewOrderMenu(player, NewOrderMenu.Draft.start(), p -> new YourOrdersMenu(p, sort, page).open(p)).open(player));
            } else {
                set(slot, Icon.of(Material.RED_STAINED_GLASS_PANE).name(Text.of("Max Orders", Text.RED)).lore(SMPCore.get().brand().plusOnly()).build());
            }
        }
        button(48, Buttons.options(Material.CAULDRON, "Sort", SORTS, sort), e -> new YourOrdersMenu(player, Buttons.cycle(e, sort, SORTS.size())).open(player));
        button(49, Buttons.refresh(Material.ANVIL, "Refresh"), e -> new YourOrdersMenu(player, sort, page).open(player));
        set(50, Icon.of(Material.BOOK).name("Orders").lore("Request and deliver items").build());
        if (page > 0) button(45, Buttons.previousOrders(), e -> new YourOrdersMenu(player, sort, page - 1).open(player));
        if ((long) start + Buttons.PAGE_SIZE < total) button(53, Buttons.nextOrders(), e -> new YourOrdersMenu(player, sort, page + 1).open(player));
    }

    @Override
    public void left(Player player) {
        OrdersMenu.open(player, null);
    }
}
