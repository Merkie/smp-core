package tools.archers.smpcore.orders;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Group;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** /orders: everyone's open orders. Click one to deliver items to it. */
public final class OrdersMenu extends Menu {
    private static final List<String> SORTS = List.of("Most Delivered", "Most Paid", "Recently Listed", "Most Money Per Item");
    private static final List<Comparator<Order>> ORDERS = List.of(
        Comparator.comparingInt(Order::delivered).reversed(),
        Comparator.comparingLong((Order o) -> o.price() * o.delivered()).reversed(),
        Comparator.comparingLong(Order::created).reversed(),
        Comparator.comparingLong(Order::price).reversed().thenComparingLong(Order::created));

    /** "Delivered" on your own orders. */
    private static final TextColor DELIVERED = TextColor.color(0x858585);

    public record View(int page, int sort, Group group, String search) {
        View with(int page) {
            return new View(page, sort, group, search);
        }
    }

    private static final Map<UUID, View> VIEWS = new ConcurrentHashMap<>();

    /** As {@link tools.archers.smpcore.auction.AuctionMenu#open}. */
    public static void open(Player player, String search) {
        View view = VIEWS.getOrDefault(player.getUniqueId(), new View(0, 3, Group.ALL, null));
        if (search != null) view = new View(0, view.sort(), view.group(), search.isBlank() ? null : search);
        new OrdersMenu(player, view).open(player);
    }

    private OrdersMenu(Player player, View view) {
        this(player, view, orders(view));
    }

    private OrdersMenu(Player player, View view, List<Order> orders) {
        this(player, orders, view.with(Buttons.page(view.page(), orders.size())));
    }

    private OrdersMenu(Player player, List<Order> orders, View view) {
        super(6, Text.smallCaps("Orders") + " (Page " + (view.page() + 1) + "/" + Buttons.pages(orders.size()) + ")");
        VIEWS.put(player.getUniqueId(), view);
        int start = view.page() * Buttons.PAGE_SIZE;
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < orders.size(); i++) {
            Order order = orders.get(start + i);
            boolean own = order.owner().equals(player.getUniqueId());
            button(i, display(order, own ? "Click to manage your order" : "Click to deliver items"), e -> {
                if (own) new EditOrderMenu(player, order).open(player);
                else new DeliverMenu(player, order).open(player);
            });
        }
        if (view.page() > 0) button(45, Buttons.previousOrders(), e -> new OrdersMenu(player, view.with(view.page() - 1), orders).open(player));
        button(47, Buttons.filter(Material.CAULDRON, view.group(), "All Items"), e ->
            new OrdersMenu(player, new View(0, view.sort(), Group.values()[Buttons.cycle(e, view.group().ordinal(), Group.values().length)], view.search())).open(player));
        button(48, Buttons.options(Material.HOPPER, "Sort", SORTS, view.sort()), e ->
            new OrdersMenu(player, new View(0, Buttons.cycle(e, view.sort(), SORTS.size()), view.group(), view.search())).open(player));
        button(49, Buttons.refresh(Material.ANVIL, "Refresh"), e -> new OrdersMenu(player, view).open(player));
        Icon search = Icon.of(Material.OAK_SIGN).name("Search").lore("Click to search");
        if (view.search() != null) search.lore(Text.of("Searching: ", Text.GRAY, view.search(), Text.WHITE), Text.of("Right-click to clear", Text.GRAY));
        button(50, search.build(), e -> {
            if (e.isRightClick() && view.search() != null) {
                new OrdersMenu(player, new View(0, view.sort(), view.group(), null)).open(player);
                return;
            }
            SMPCore.get().prompt().ask(player, "Search", text -> open(player, text), () -> open(player, ""));
        });
        button(51, Icon.of(Material.CHEST).name("Your Orders").lore("Click to view your orders").build(), e -> new YourOrdersMenu(player, 2).open(player));
        if (start + Buttons.PAGE_SIZE < orders.size()) button(52, Buttons.nextOrders(), e -> new OrdersMenu(player, view.with(view.page() + 1), orders).open(player));
    }

    private static List<Order> orders(View view) {
        Orders service = SMPCore.get().orders();
        String search = view.search() == null ? null : view.search().toLowerCase(Locale.ROOT);
        return service.open().stream()
            .filter(o -> view.group().includes(SMPCore.get().catalog().group(service.icon(o))))
            .filter(o -> search == null || service.name(o).toLowerCase(Locale.ROOT).contains(search) || o.ownerName().equalsIgnoreCase(search))
            .sorted(ORDERS.get(view.sort())).toList();
    }

    /** The ordered item, named in white: blank, "$X each", "n/m Delivered", blank, then extra lines. */
    static ItemStack display(Order order, String... extra) {
        Icon icon = Icon.of(SMPCore.get().orders().icon(order)).name(Text.of(SMPCore.get().orders().name(order), Text.WHITE)).lore(Component.empty(),
            Text.of(Money.brief(order.price()) + " ", Text.MONEY, "each", Text.DARK_GRAY),
            Text.of(Money.number(order.delivered()) + "/" + Money.number(order.amount()) + " Delivered", Text.DARK_GRAY),
            Component.empty());
        for (String line : extra) icon.lore(Text.of(line, Text.GRAY));
        return icon.build();
    }

    /** The owner's view: "N requested", blank, "$X each", "n/m Delivered", blank, then when it expires or how it ended. */
    static ItemStack owned(Order order) {
        String name = SMPCore.get().orders().name(order);
        long left = order.expires() - System.currentTimeMillis();
        String state = order.remaining() == 0 ? "Order Completed" : left <= 0 ? "Order Expired" : order.open()
            ? Text.countdown(Duration.ofMillis(left)) + " Until Order expires" : "Order Cancelled";
        return Icon.of(SMPCore.get().orders().icon(order)).name(Text.of(order.amount() == 1 ? name : Text.plural(name), Text.WHITE)).lore(
            Text.of(Money.number(order.amount()) + " ", Text.accent(), "requested", Text.WHITE),
            Component.empty(),
            Text.of(Money.brief(order.price()) + " ", Text.MONEY, "each", Text.WHITE),
            Text.of(Money.number(order.delivered()), Text.accent(), "/" + Money.number(order.amount()) + " ", Text.WHITE, "Delivered", DELIVERED),
            Component.empty(),
            Text.of(state, Text.DARK_GRAY)).build();
    }
}
