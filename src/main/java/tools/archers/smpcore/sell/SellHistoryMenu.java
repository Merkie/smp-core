package tools.archers.smpcore.sell;

import java.time.Duration;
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

/** /sellhistory: totals per item the player has sold. */
public final class SellHistoryMenu extends Menu {
    private static final List<String> SORTS = List.of("Most Sold", "Least Sold", "Most Money", "Least Money", "Recently Sold", "Oldest Sold");
    private static final List<Comparator<SellService.HistoryRow>> ORDERS = List.of(
        Comparator.comparingLong(SellService.HistoryRow::amount).reversed(),
        Comparator.comparingLong(SellService.HistoryRow::amount),
        Comparator.comparingLong(SellService.HistoryRow::money).reversed(),
        Comparator.comparingLong(SellService.HistoryRow::money),
        Comparator.comparingLong(SellService.HistoryRow::lastSold).reversed(),
        Comparator.comparingLong(SellService.HistoryRow::firstSold));

    public record View(int page, int sort, Group group) {}

    public SellHistoryMenu(Player player, View view) {
        this(player, view, rows(player, view));
    }

    private SellHistoryMenu(Player player, View view, List<SellService.HistoryRow> rows) {
        super(6, Text.smallCaps("Sell History") + " (Page " + (view.page() + 1) + "/" + Buttons.pages(rows.size()) + ")");
        int start = view.page() * Buttons.PAGE_SIZE;
        long now = System.currentTimeMillis();
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < rows.size(); i++) {
            SellService.HistoryRow row = rows.get(start + i);
            set(i, Icon.of(icon(row.item())).lore(
                Text.of("Amount Sold: ", Text.GRAY, Money.number(row.amount()), Text.WHITE),
                Text.of("Money Made: ", Text.GRAY, Money.brief(row.money()), Text.MONEY),
                Text.of("Last Sold: ", Text.GRAY, Text.duration(Duration.ofMillis(now - row.lastSold())) + " ago", Text.WHITE)).build());
        }
        if (view.page() > 0) button(45, Buttons.previous(), e -> new SellHistoryMenu(player, new View(view.page() - 1, view.sort(), view.group()), rows).open(player));
        button(48, Buttons.options(Material.CAULDRON, "Sort", SORTS, view.sort()),
            e -> new SellHistoryMenu(player, new View(0, Buttons.cycle(e, view.sort(), SORTS.size()), view.group())).open(player));
        button(49, Buttons.refresh(Material.ANVIL, "Sell History"), e -> new SellHistoryMenu(player, view).open(player));
        button(50, Buttons.filter(Material.HOPPER, view.group()),
            e -> new SellHistoryMenu(player, new View(0, view.sort(), Group.values()[Buttons.cycle(e, view.group().ordinal(), Group.values().length)])).open(player));
        if (start + Buttons.PAGE_SIZE < rows.size()) {
            button(53, Buttons.next(), e -> new SellHistoryMenu(player, new View(view.page() + 1, view.sort(), view.group()), rows).open(player));
        }
    }

    private static List<SellService.HistoryRow> rows(Player player, View view) {
        Catalog catalog = SMPCore.get().catalog();
        return SMPCore.get().sell().history(player.getUniqueId()).stream()
            .filter(row -> view.group().includes(catalog.entry(row.item()).map(Catalog.Entry::group).orElse(Group.BOOKS)))
            .sorted(ORDERS.get(view.sort())).toList();
    }

    private static ItemStack icon(String key) {
        return SMPCore.get().catalog().entry(key).map(Catalog.Entry::icon).orElseGet(() -> new ItemStack(Material.ENCHANTED_BOOK));
    }
}
