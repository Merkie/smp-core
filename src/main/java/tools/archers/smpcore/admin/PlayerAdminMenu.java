package tools.archers.smpcore.admin;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.settings.Setting;

/** Controls a known player, including while they are offline. */
public final class PlayerAdminMenu extends AdminMenu {
    static void ask(Player admin) {
        SMPCore.get().prompt().ask(admin, "Player", typed -> run(admin, "player", typed), () -> new SetupMenu(admin).open(admin));
    }

    public PlayerAdminMenu(Player admin, Accounts.Account target) {
        super(4, target.name() + " Controls");
        SMPCore plugin = SMPCore.get();
        button(10, Icon.of(Material.EMERALD).name("Balance").lore(Money.full(plugin.accounts().balance(target.uuid()))).lore("Click to set balance").build(), e ->
            plugin.prompt().ask(admin, "Amount", typed -> {
                if (admin.hasPermission("smpcore.admin")) plugin.getCommand("eco").execute(admin, "eco", new String[] {"set", target.name(), typed});
                new PlayerAdminMenu(admin, target).open(admin);
            }, () -> new PlayerAdminMenu(admin, target).open(admin)));
        button(11, Icon.of(Names.get().shardIcon()).name(Names.get().shards()).lore(String.valueOf(plugin.shards().balance(target.uuid()))).lore("Click to set " + Names.get().inText()).build(), e ->
            plugin.prompt().ask(admin, "Amount", typed -> {
                run(admin, "shards", "set", target.name(), typed);
                new PlayerAdminMenu(admin, target).open(admin);
            }, () -> new PlayerAdminMenu(admin, target).open(admin)));
        boolean plus = plugin.plus().granted(target.uuid());
        button(12, Icon.of(Material.GOLDEN_HELMET).name("Plus Rank").lore(plus ? "Granted here" : "Not granted here").lore("Click to toggle this grant").build(), e -> {
            run(admin, "plus", plus ? "remove" : "give", target.name());
            new PlayerAdminMenu(admin, target).open(admin);
        });
        button(14, Icon.of(Material.LEVER).name("Player Settings").lore("Click to inspect and change settings").build(), e -> new Preferences(admin, target).open(admin));
        button(15, Icon.of(Material.EXPERIENCE_BOTTLE).name("Sell Progress").lore("Click to edit category progress").build(), e -> new Progress(admin, target).open(admin));
        button(16, Icon.of(Material.WHITE_BED).name("Homes").lore("Click to inspect and remove homes").build(), e -> new HomeControls(admin, target).open(admin));
        button(20, Icon.of(Material.SPAWNER).name("Give Spawner").lore("Click to enter a mob, then an amount").build(), e ->
            plugin.prompt().ask(admin, "Mob", mob -> plugin.prompt().ask(admin, "Amount", amount -> {
                run(admin, "spawner", target.name(), mob, amount);
                new PlayerAdminMenu(admin, target).open(admin);
            }, () -> new PlayerAdminMenu(admin, target).open(admin)), () -> new PlayerAdminMenu(admin, target).open(admin)));
        button(21, Icon.of(Material.PRISMARINE_SHARD).name("Set Held Item Price").lore("Hold the item you want to price").lore("Click to enter its sell price").build(), e ->
            plugin.prompt().ask(admin, "Price", typed -> {
                run(admin, "setworth", "hand", typed);
                new PlayerAdminMenu(admin, target).open(admin);
            }, () -> new PlayerAdminMenu(admin, target).open(admin)));
        button(27, Buttons.back(), e -> new SetupMenu(admin).open(admin));
    }

    private static final class Preferences extends AdminMenu {
        Preferences(Player admin, Accounts.Account target) {
            super(5, target.name() + " Settings");
            var plugin = SMPCore.get();
            int slot = 0;
            for (Setting setting : Setting.values()) {
                if (!plugin.settings().available(setting)) continue;
                boolean enabled = plugin.settings().on(target.uuid(), setting);
                button(slot++, Icon.of(setting.icon).name(setting.label).lore("Stored: " + (enabled ? "ON" : "OFF"))
                    .lore(setting.plusOnly ? "Requires the + rank" : "Click to toggle").build(), e -> {
                    run(admin, "settings", target.name(), setting.id(), plugin.settings().on(target.uuid(), setting) ? "off" : "on");
                    new Preferences(admin, target).open(admin);
                });
            }
            button(36, Buttons.back(), e -> new PlayerAdminMenu(admin, target).open(admin));
        }
    }

    private static final class Progress extends AdminMenu {
        Progress(Player admin, Accounts.Account target) {
            super(3, target.name() + " Progress");
            var earned = SMPCore.get().sell().progress(target.uuid());
            for (SellCategory category : SellCategory.values()) {
                button(9 + category.ordinal(), Icon.of(category.icon).name(category.label).lore(Money.full(earned.get(category))).lore("Click to set progress").build(), e ->
                    SMPCore.get().prompt().ask(admin, "Amount", typed -> {
                        run(admin, "progress", target.name(), category.id(), typed);
                        new Progress(admin, target).open(admin);
                    }, () -> new Progress(admin, target).open(admin)));
            }
            button(18, Buttons.back(), e -> new PlayerAdminMenu(admin, target).open(admin));
        }
    }

    private static final class HomeControls extends AdminMenu {
        HomeControls(Player admin, Accounts.Account target) {
            super(3, target.name() + " Homes");
            for (var home : SMPCore.get().homes().of(target.uuid())) {
                button(9 + home.slot(), Icon.of(home.bedMaterial()).name(home.label()).lore(home.world() + ": " + home.x() + ", " + home.y() + ", " + home.z()).lore("Click to remove this home").build(), e ->
                    new ConfirmMenu("Delete Home", Icon.of(home.bedMaterial()).name(home.label()).build(), "Click to keep it", "Click to remove it")
                        .onConfirm(p -> {
                            run(p, "home", "delete", target.name(), String.valueOf(home.slot()));
                            new HomeControls(p, target).open(p);
                        }).back(p -> new HomeControls(p, target).open(p)).open(admin));
            }
            button(18, Buttons.back(), e -> new PlayerAdminMenu(admin, target).open(admin));
        }
    }
}
