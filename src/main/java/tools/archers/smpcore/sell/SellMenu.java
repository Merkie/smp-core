package tools.archers.smpcore.sell;

import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.menu.Menu;

/** /sell: put items in the top four rows, close to sell them. The bottom row shows multiplier progress. */
public final class SellMenu extends Menu {
    private static final int STORAGE = 36;

    public SellMenu(Player player) {
        super(5, Text.smallCaps("Place items in here to sell"));
        Map<SellCategory, Long> earned = SMPCore.get().sell().progress(player.getUniqueId());
        for (SellCategory category : SellCategory.values()) {
            button(STORAGE + category.ordinal(), SellMultiMenu.icon(category, earned.get(category)), event -> new ProgressMenu(player, category, p -> new SellMenu(p).open(p)).open(player));
        }
    }

    @Override
    public boolean isStorage(int slot) {
        return slot < STORAGE;
    }

    @Override
    public void closed(Player player) {
        List<ItemStack> items = takeStorage();
        if (items.isEmpty()) return;
        SellService.Sale sale = SMPCore.get().sell().sell(player, items);
        Items.give(player, sale.kept());
        if (sale.total() > 0) {
            PlayerSaves.soon(player);
            player.updateInventory(); // worth tooltips follow a new multiplier
            player.sendMessage(Text.of("+" + Money.brief(sale.total()), Text.MONEY));
            SMPCore.get().effects().hotbar(player, Text.of("Sold " + sale.count() + " items for ", Text.GRAY, Money.brief(sale.total()), Text.MONEY));
        }
        if (!sale.kept().isEmpty()) player.sendMessage(Text.of("Items that can't be sold were returned to you.", Text.GRAY));
    }
}
