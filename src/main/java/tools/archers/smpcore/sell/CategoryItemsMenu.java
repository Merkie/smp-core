package tools.archers.smpcore.sell;

import java.util.Comparator;
import java.util.List;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Menu;

/** Every item that counts toward one category, cheapest first. */
public final class CategoryItemsMenu extends Menu {
    public CategoryItemsMenu(Player player, SellCategory category, int page) {
        this(player, category, page, entries(category));
    }

    private CategoryItemsMenu(Player player, SellCategory category, int page, List<Catalog.Entry> entries) {
        super(6, Text.smallCaps(category.label + " Items") + " (Page " + (page + 1) + "/" + Buttons.pages(entries.size()) + ")");
        int start = page * Buttons.PAGE_SIZE;
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < entries.size(); i++) set(i, WorthMenu.priced(entries.get(start + i)));
        if (page == 0) button(45, Buttons.back(), event -> new ProgressMenu(player, category).open(player));
        else button(45, Buttons.previous(), event -> new CategoryItemsMenu(player, category, page - 1, entries).open(player));
        if (start + Buttons.PAGE_SIZE < entries.size()) button(53, Buttons.next(), event -> new CategoryItemsMenu(player, category, page + 1, entries).open(player));
    }

    private static List<Catalog.Entry> entries(SellCategory category) {
        return SMPCore.get().catalog().entries().stream().filter(e -> e.category() == category)
            .sorted(Comparator.comparingLong(Catalog.Entry::price).thenComparing(Catalog.Entry::key)).toList();
    }
}
