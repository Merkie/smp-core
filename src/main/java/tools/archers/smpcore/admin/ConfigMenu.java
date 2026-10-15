package tools.archers.smpcore.admin;

import java.util.List;
import java.util.ArrayList;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;

/** Every supported config option, grouped, with the same validation as /smp config. */
public final class ConfigMenu extends AdminMenu {
    public ConfigMenu(Player player) {
        super(3, "Configuration");
        List<String> groups = ConfigOptions.ALL.stream().map(ConfigOptions.Option::group).distinct().toList();
        for (int i = 0; i < groups.size(); i++) {
            String group = groups.get(i);
            button(i, Icon.of(Material.COMPARATOR).name(group).lore("Click to edit").build(), e -> new GroupMenu(player, group).open(player));
        }
        button(18, Buttons.back(), e -> new SetupMenu(player).open(player));
    }

    private static final class GroupMenu extends AdminMenu {
        GroupMenu(Player player, String group) {
            super(4, group + " Settings");
            var config = SMPCore.get().getConfig();
            List<ConfigOptions.Option> options = ConfigOptions.ALL.stream().filter(o -> o.group().equals(group)).toList();
            for (int i = 0; i < options.size(); i++) {
                ConfigOptions.Option option = options.get(i);
                button(i, Icon.of(option.toggle() ? Material.LEVER : Material.OAK_SIGN).name(option.label())
                    .lore(Text.of("Currently: " + option.value(config), Text.WHITE)).lore(option.toggle() ? "Click to toggle" : "Click to change").build(), e -> {
                    if (option.path().equals("sell-multiplier.thresholds")) {
                        new ThresholdsMenu(player).open(player);
                    } else if (option.toggle()) {
                        run(player, "config", "set", option.path(), String.valueOf(!SMPCore.get().getConfig().getBoolean(option.path())));
                        new GroupMenu(player, group).open(player);
                    } else {
                        SMPCore.get().prompt().askLong(player, option.label(), typed -> {
                            run(player, "config", "set", option.path(), typed);
                            new GroupMenu(player, group).open(player);
                        }, () -> new GroupMenu(player, group).open(player));
                    }
                });
            }
            button(27, Buttons.back(), e -> new ConfigMenu(player).open(player));
        }
    }

    /** Each tier gets its own sign so the complete list never has to fit in two sign lines. */
    private static final class ThresholdsMenu extends AdminMenu {
        ThresholdsMenu(Player player) {
            super(4, "Multiplier Thresholds");
            List<Long> thresholds = SMPCore.get().getConfig().getLongList("sell-multiplier.thresholds");
            for (int i = 0; i < thresholds.size(); i++) {
                int tier = i;
                button(i, Icon.of(Material.YELLOW_STAINED_GLASS_PANE).name("Tier " + (i + 1)).lore("$" + thresholds.get(i))
                    .lore("Click to change", "Right-click to remove").build(), e -> {
                    if (e.isRightClick()) {
                        List<Long> changed = new ArrayList<>(thresholds);
                        changed.remove(tier);
                        save(player, changed);
                    } else ask(player, tier);
                });
            }
            if (thresholds.size() < 20) button(22, Icon.of(Material.LIME_STAINED_GLASS_PANE).name("Add Tier").lore("Click to enter a threshold").build(), e -> ask(player, thresholds.size()));
            button(27, Buttons.back(), e -> new GroupMenu(player, "Economy").open(player));
        }

        private static void ask(Player player, int tier) {
            SMPCore.get().prompt().ask(player, "Dollars", typed -> {
                long amount = tools.archers.smpcore.Money.count(typed);
                List<Long> values = new ArrayList<>(SMPCore.get().getConfig().getLongList("sell-multiplier.thresholds"));
                if (tier == values.size()) values.add(amount);
                else if (tier < values.size()) values.set(tier, amount);
                else {
                    player.sendMessage(Text.error("The tier list changed. Choose a tier again."));
                    new ThresholdsMenu(player).open(player);
                    return;
                }
                save(player, values);
            }, () -> new ThresholdsMenu(player).open(player));
        }

        private static void save(Player player, List<Long> values) {
            run(player, "config", "set", "sell-multiplier.thresholds", String.join(",", values.stream().map(Object::toString).toList()));
            new ThresholdsMenu(player).open(player);
        }
    }
}
