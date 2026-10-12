package tools.archers.smpcore.sell;

import java.util.Comparator;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.catalog.Group;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** /worth with no item: every sell price, sortable and filterable. */
public final class WorthMenu extends Menu {
    private static final List<String> SORTS = List.of("Highest Price", "Lowest Price", "By name");
    private static final List<Comparator<Catalog.Entry>> ORDERS = List.of(
        Comparator.comparingLong(Catalog.Entry::price).reversed().thenComparing(Catalog.Entry::key),
        Comparator.comparingLong(Catalog.Entry::price).thenComparing(Catalog.Entry::key),
        Comparator.comparing(Catalog.Entry::key));

    public record View(int page, int sort, Group group) {}

    public WorthMenu(Player player, View view) {
        this(player, view, SMPCore.get().catalog().entries().stream()
            .filter(e -> view.group().includes(e.group())).sorted(ORDERS.get(view.sort())).toList());
    }

    private WorthMenu(Player player, View view, List<Catalog.Entry> entries) {
        super(6, Text.smallCaps("Item Prices") + " (Page " + (view.page() + 1) + "/" + Buttons.pages(entries.size()) + ")");
        int start = view.page() * Buttons.PAGE_SIZE;
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < entries.size(); i++) set(i, priced(entries.get(start + i)));
        if (view.page() > 0) button(45, Buttons.previous(), e -> new WorthMenu(player, new View(view.page() - 1, view.sort(), view.group()), entries).open(player));
        button(48, Buttons.options(Material.CAULDRON, "Sort", SORTS, view.sort()),
            e -> new WorthMenu(player, new View(0, Buttons.cycle(e, view.sort(), SORTS.size()), view.group())).open(player));
        button(49, Buttons.refresh(Material.ANVIL, "Item Prices"), e -> new WorthMenu(player, view).open(player));
        button(50, Buttons.filter(Material.HOPPER, view.group()),
            e -> new WorthMenu(player, new View(0, view.sort(), Group.values()[Buttons.cycle(e, view.group().ordinal(), Group.values().length)])).open(player));
        if (start + Buttons.PAGE_SIZE < entries.size()) {
            button(53, Buttons.next(), e -> new WorthMenu(player, new View(view.page() + 1, view.sort(), view.group()), entries).open(player));
        }
    }

    /** The entry's item with "Price: $X" lore. */
    static ItemStack priced(Catalog.Entry entry) {
        return Icon.of(entry.icon()).lore(Text.of("Price: ", Text.GRAY, Money.brief(entry.price()), Text.MONEY)).build();
    }
}
