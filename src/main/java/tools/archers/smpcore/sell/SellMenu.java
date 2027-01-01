package tools.archers.smpcore.sell;

import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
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
        if (!items.isEmpty()) QuickSell.sell(player, items);
    }
}
