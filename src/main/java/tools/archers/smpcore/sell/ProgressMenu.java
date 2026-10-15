package tools.archers.smpcore.sell;

import java.util.stream.IntStream;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/**
 * One category's 20 tiers as a winding path of panes: lime for completed tiers, yellow for the one
 * being worked on, white for the rest.
 */
public final class ProgressMenu extends Menu {
    /** BagelSMP's path from 1.1x (slot 10) to 3.0x (slot 7). */
    private static final int[] PATH = {10, 19, 28, 37, 38, 39, 30, 21, 12, 13, 14, 23, 32, 41, 42, 43, 34, 25, 16, 7};

    public ProgressMenu(Player player, SellCategory category) {
        this(player, category, p -> new SellMultiMenu(p).open(p));
    }

    public ProgressMenu(Player player, SellCategory category, Consumer<Player> back) {
        super(6, Text.smallCaps(category.label + " Progress"));
        Tiers tiers = SMPCore.get().sell().tiers();
        long earned = SMPCore.get().sell().progress(player.getUniqueId()).get(category);
        int reached = tiers.reached(earned);

        fill(Icon.filler(Material.GRAY_STAINED_GLASS_PANE), IntStream.range(0, 54).toArray());
        button(1, Icon.of(category.icon).name(category.label)
            .lore("Sell " + category.what + " to", "upgrade your sell multiplier!").lore(Component.empty())
            .lore(Text.of("Click to view sellable items", Text.GRAY)).build(),
            event -> new CategoryItemsMenu(player, category, 0, p -> new ProgressMenu(p, category, back).open(p)).open(player));
        for (int i = 0; i < Math.min(tiers.count(), PATH.length); i++) {
            boolean done = i < reached, working = i == reached;
            Icon pane = done ? Icon.of(Material.LIME_STAINED_GLASS_PANE).name(Text.of(Text.smallCaps("Complete"), Text.ON))
                : working ? Icon.of(Material.YELLOW_STAINED_GLASS_PANE).name(Text.of(Text.smallCaps("Working"), Text.WORKING))
                : Icon.of(Material.WHITE_STAINED_GLASS_PANE).name(Text.of(Text.smallCaps("Incomplete"), Text.WHITE));
            String label = Tiers.label(tiers.multiplier(i + 1));
            set(PATH[i], pane.lore(
                Buttons.bar(tiers.fraction(earned, i)).append(Component.text(" " + label + " " + tiers.percent(earned, i), Text.WHITE)),
                Text.of(Money.brief(Math.min(earned, tiers.threshold(i))) + " / " + Money.brief(tiers.threshold(i)), Text.GRAY)).build());
        }
        button(45, Buttons.back(), event -> back.accept(player));
    }
}
