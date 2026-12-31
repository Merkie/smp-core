package tools.archers.smpcore.settings;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** /settings: one toggle per slot. A click flips it in place. */
public final class SettingsMenu extends Menu {
    private final Player player;
    private final List<Setting> shown = new ArrayList<>();

    public SettingsMenu(Player player) {
        super(4, Text.smallCaps("Settings"));
        this.player = player;
        boolean all = SMPCore.get().getConfig().getBoolean("settings.show-preference-only", false);
        for (Setting setting : Setting.values()) if (all || SMPCore.get().settings().available(setting)) shown.add(setting);
        for (int slot = 0; slot < shown.size(); slot++) draw(slot);
    }

    private void draw(int slot) {
        Setting setting = shown.get(slot);
        Settings settings = SMPCore.get().settings();
        boolean on = settings.on(player, setting);
        Icon icon = Icon.of(setting.icon).name(setting.label)
            .lore(Text.of("Currently: ", Text.WHITE).append(Component.text(on ? "ON" : "OFF", on ? Text.ON : Text.OFF).decorate(TextDecoration.BOLD)));
        for (String line : setting.description) icon.lore(Text.of(line, Text.GRAY));
        if (!settings.available(setting)) {
            set(slot, Icon.of(setting.icon).name(setting.label).lore(Text.of("Unavailable", Text.GRAY)).build());
            return;
        }
        if (setting.plusOnly) {
            icon.lore(Component.empty(), SMPCore.get().brand().plusOnly());
            SMPCore.get().plus().left(player).ifPresent(left -> icon.lore(Text.of("Yours ends in ", Text.GRAY, Text.duration(left), Text.WHITE)));
        }
        button(slot, icon.build(), event -> {
            if (setting == Setting.TEAM_CHAT && SMPCore.get().teams().teamOf(player.getUniqueId()) == null) {
                player.sendMessage(Text.error("Join a team first."));
                return;
            }
            if (setting.plusOnly && !player.hasPermission(Settings.PLUS_PERMISSION)) {
                player.sendMessage(Text.error("That setting is for " + SMPCore.get().brand().plainPlus() + " players only."));
                return;
            }
            settings.set(player.getUniqueId(), setting, !settings.on(player, setting));
            SMPCore.get().effects().apply(player, setting);
            draw(slot);
        });
    }
}
