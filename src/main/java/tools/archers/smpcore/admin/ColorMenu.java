package tools.archers.smpcore.admin;

import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Brand;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;

/**
 * Picks the theme color (the name and menu buttons) or the second color (SMP and the +) from the 16
 * glass panes. Each pane's lore previews the name in that color. Picking one runs then.
 */
public final class ColorMenu extends AdminMenu {
    private static final int[] SLOTS = {9, 10, 11, 12, 13, 14, 15, 16, 17, 19, 20, 21, 22, 23, 24, 25};

    public ColorMenu(Player player, boolean theme, Consumer<Player> then) {
        super(4, theme ? "Theme Color" : "Second Color");
        Brand brand = SMPCore.get().brand();
        set(4, Icon.of(Material.NAME_TAG).name(brand.title()).lore(Text.of("Plus rank: ", Text.GRAY).append(brand.plus())).build());
        Brand.Color[] colors = Brand.Color.values();
        for (int i = 0; i < colors.length; i++) {
            Brand.Color color = colors[i];
            Brand candidate = theme ? brand.withTheme(color) : brand.withSecond(color);
            boolean selected = color == (theme ? brand.theme() : brand.second());
            Icon icon = Icon.of(color.pane).name(Text.of(Text.smallCaps(color.label()), color.text))
                .lore(candidate.title(), Component.empty())
                .lore(selected ? Text.of("● Selected", Text.WHITE) : Text.of("Click to pick", Text.WHITE));
            var item = icon.build();
            if (selected) item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
            button(SLOTS[i], item, e -> {
                AdminActionEvent.call(player, "config", null, (theme ? "server.theme: " : "server.second: ") + color.id());
                Brand now = SMPCore.get().brand();
                SMPCore.get().brand(theme ? now.withTheme(color) : now.withSecond(color));
                then.accept(player);
            });
        }
        button(27, Buttons.back(), e -> new SetupMenu(player).open(player));
    }
}
