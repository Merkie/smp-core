package tools.archers.smpcore.orders;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Group;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** "Orders -> Select Item": every orderable item, A-Z, with filter and search. */
public final class SelectItemMenu extends Menu {
    private static final List<String> SORTS = List.of("A-Z", "Z-A");

    public record View(int page, int sort, Group group, String search) {}

    public SelectItemMenu(Player player, NewOrderMenu.Draft draft, View view) {
        this(player, draft, view, p -> new YourOrdersMenu(p, 2).open(p));
    }

    public SelectItemMenu(Player player, NewOrderMenu.Draft draft, View view, Consumer<Player> back) {
        this(player, draft, view, items(view), back);
    }

    private SelectItemMenu(Player player, NewOrderMenu.Draft draft, View view, List<Orders.Orderable> items, Consumer<Player> back) {
        super(6, Text.smallCaps("Orders") + " -> " + Text.smallCaps("Select Item"));
        int start = view.page() * Buttons.PAGE_SIZE;
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < items.size(); i++) {
            Orders.Orderable item = items.get(start + i);
            button(i, Icon.of(item.icon()).name(Text.of(item.name(), Text.WHITE)).lore("Click to select").build(),
                e -> new NewOrderMenu(player, new NewOrderMenu.Draft(item, draft.amount(), draft.price()), back).open(player));
        }
        if (view.page() == 0) button(45, Buttons.back(), e -> new NewOrderMenu(player, draft, back).open(player));
        else button(45, Buttons.previousOrders(), e -> new SelectItemMenu(player, draft, new View(view.page() - 1, view.sort(), view.group(), view.search()), items, back).open(player));
        button(48, Buttons.options(Material.HOPPER, "Sort", SORTS, view.sort()),
            e -> new SelectItemMenu(player, draft, new View(0, Buttons.cycle(e, view.sort(), 2), view.group(), view.search()), back).open(player));
        button(49, Buttons.filter(Material.CAULDRON, view.group()), e -> new SelectItemMenu(player, draft,
            new View(0, view.sort(), Group.values()[Buttons.cycle(e, view.group().ordinal(), Group.values().length)], view.search()), back).open(player));
        button(50, Buttons.search(), e -> {
            SMPCore.get().prompt().ask(player, "Search",
                text -> new SelectItemMenu(player, draft, new View(0, view.sort(), view.group(), text), back).open(player),
                () -> new SelectItemMenu(player, draft, view, back).open(player));
        });
        if (start + Buttons.PAGE_SIZE < items.size()) {
            button(53, Buttons.nextOrders(), e -> new SelectItemMenu(player, draft, new View(view.page() + 1, view.sort(), view.group(), view.search()), items, back).open(player));
        }
    }

    private static List<Orders.Orderable> items(View view) {
        String search = view.search() == null ? null : view.search().toLowerCase(Locale.ROOT);
        List<Orders.Orderable> items = SMPCore.get().orders().orderables().stream()
            .filter(o -> view.group().includes(SMPCore.get().catalog().group(o.icon())))
            .filter(o -> search == null || o.name().toLowerCase(Locale.ROOT).contains(search))
            .toList();
        if (view.sort() == 1) items = items.reversed();
        if (search == null) return items;
        // Exact names first, then names starting with the search, then the rest
        return items.stream().sorted(Comparator.comparingInt(o -> {
            String name = o.name().toLowerCase(Locale.ROOT);
            return name.equals(search) ? 0 : name.startsWith(search) ? 1 : 2;
        })).toList();
    }
}
