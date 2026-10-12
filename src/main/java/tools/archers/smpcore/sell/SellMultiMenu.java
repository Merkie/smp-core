package tools.archers.smpcore.sell;

import java.math.BigDecimal;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** /sellmulti: the nine categories with progress to their next multiplier. */
public final class SellMultiMenu extends Menu {
    public SellMultiMenu(Player player) {
        super(3, Text.smallCaps("Sell Multiplier"));
        Map<SellCategory, Long> earned = SMPCore.get().sell().progress(player.getUniqueId());
        for (SellCategory category : SellCategory.values()) {
            button(9 + category.ordinal(), icon(category, earned.get(category)), event -> new ProgressMenu(player, category).open(player));
        }
    }

    /** A category's icon with "Progress to 1.1x" and a bar, as /sell and /sellmulti show it. */
    static ItemStack icon(SellCategory category, long earned) {
        Tiers tiers = SMPCore.get().sell().tiers();
        int reached = tiers.reached(earned);
        Icon icon = Icon.of(category.icon).name(category.label)
            .lore("Sell " + category.what + " to", "upgrade your sell multiplier!").lore(Component.empty());
        if (reached == tiers.count()) {
            BigDecimal max = tiers.multiplier(reached);
            return icon.lore(Text.of("Maxed at ", Text.GRAY, Tiers.label(max), Text.WHITE)).build();
        }
        return icon.lore(
            Text.of("Progress to ", Text.GRAY, Tiers.label(tiers.multiplier(reached + 1)), Text.WHITE),
            Buttons.bar(tiers.fraction(earned, reached)).append(Component.text(" " + tiers.percent(earned, reached), Text.accent()))).build();
    }
}
