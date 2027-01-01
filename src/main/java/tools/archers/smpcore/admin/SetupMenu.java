package tools.archers.smpcore.admin;

import java.util.Locale;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Brand;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.stats.Sidebar;
import tools.archers.smpcore.world.AfkArea;

/**
 * /smp setup. Left: the server's name and colors, then the sidebar and starting balance. Middle:
 * hopper speed. Right: random teleport and the AFK area. Reload at the bottom. Before the server has a name, it runs as
 * a wizard: name, then theme color, then second color, then this menu.
 */
public final class SetupMenu extends AdminMenu {
    public static void start(Player player) {
        if (SMPCore.get().brand().named()) {
            new SetupMenu(player).open(player);
            return;
        }
        askName(player, p -> new ColorMenu(p, true, p2 -> new ColorMenu(p2, false, p3 -> new SetupMenu(p3).open(p3)).open(p2)).open(p));
    }

    private static void askName(Player player, Consumer<Player> then) {
        SMPCore.get().prompt().ask(player, "Server Name", typed -> {
            if (!player.hasPermission(Access.ALL)) return;
            String name = Brand.cleanName(typed);
            if (name == null) {
                player.sendMessage(Text.error("Use up to 16 letters, numbers or underscores."));
                askName(player, then);
                return;
            }
            AdminActionEvent.call(player, "config", null, "server.name: " + name);
            SMPCore.get().brand(SMPCore.get().brand().withName(name));
            player.sendMessage(Text.of("Your server is now ", Text.GRAY).append(SMPCore.get().brand().title()).append(Text.of(".", Text.GRAY)));
            then.accept(player);
        }, () -> new SetupMenu(player).open(player));
    }

    public SetupMenu(Player player) {
        super(4, "SMP Setup");
        SMPCore plugin = SMPCore.get();
        var config = plugin.getConfig();
        Brand brand = plugin.brand();
        set(4, Icon.of(Material.NETHER_STAR).name(brand.title().decorate(TextDecoration.BOLD))
            .lore(Text.of("Plus rank: ", Text.GRAY).append(brand.plus())).build());

        button(10, Icon.of(Material.NAME_TAG).name("Name")
            .lore(current(brand.named() ? brand.name() : "Not set"))
            .lore(Text.of("Shown as ", Text.GRAY).append(brand.title()), Component.empty())
            .lore("Click to change").build(), e -> askName(player, p -> new SetupMenu(p).open(p)));
        button(11, Icon.of(brand.theme().pane).name("Theme Color")
            .lore(Text.of("Currently: ", Text.WHITE, brand.theme().label(), brand.theme().text))
            .lore(Text.of("Colors the name and", Text.GRAY), Text.of("menu buttons", Text.GRAY), Component.empty())
            .lore("Click to change").build(), e -> new ColorMenu(player, true, p -> new SetupMenu(p).open(p)).open(player));
        button(12, Icon.of(brand.second().pane).name("Second Color")
            .lore(Text.of("Currently: ", Text.WHITE, brand.second().label(), brand.second().text))
            .lore(Text.of("Colors SMP and the +", Text.GRAY), Component.empty())
            .lore("Click to change").build(), e -> new ColorMenu(player, false, p -> new SetupMenu(p).open(p)).open(player));

        button(14, Icon.of(Material.COMPASS).name("RTP Radius")
            .lore(current(String.format(Locale.US, "%,d blocks", config.getLong("rtp.radius"))))
            .lore(Text.of("Random teleports land up to", Text.GRAY), Text.of("this far from the center", Text.GRAY), Component.empty())
            .lore("Click to change").build(),
            e -> askNumber(player, "Radius", "rtp.radius"));
        button(15, Icon.of(Material.LODESTONE).name("RTP Center")
            .lore(current(config.getInt("rtp.center-x") + ", " + config.getInt("rtp.center-z")), Component.empty())
            .lore("Click to center it where you stand", "Right-click to center it on 0, 0").build(), e -> {
            Location at = player.getLocation();
            boolean reset = e.isRightClick();
            AdminActionEvent.call(player, "config", null, "rtp.center: " + (reset ? "0, 0" : at.getBlockX() + ", " + at.getBlockZ()));
            config.set("rtp.center-x", reset ? 0 : at.getBlockX());
            config.set("rtp.center-z", reset ? 0 : at.getBlockZ());
            save(player);
        });
        button(16, Icon.of(Material.CLOCK).name("RTP Cooldown")
            .lore(current(config.getLong("rtp.cooldown-seconds") + " seconds"), Component.empty())
            .lore("Click to change").build(),
            e -> askNumber(player, "Seconds", "rtp.cooldown-seconds"));

        boolean sidebar = config.getBoolean("sidebar.enabled");
        button(19, toggle(Material.LECTERN, "Sidebar", sidebar, "Money, " + Names.get().inText() + ", kills, deaths", "and playtime on the right"), e -> {
            AdminActionEvent.call(player, "config", null, "sidebar.enabled: " + !sidebar);
            config.set("sidebar.enabled", !sidebar);
            save(player);
        });
        button(20, Icon.of(Material.OAK_SIGN).name("Sidebar Text")
            .lore(Text.of("Currently: ", Text.WHITE).append(Sidebar.footer()))
            .lore(Text.of("The bottom line of the sidebar,", Text.GRAY), Text.of("before your ping. Any text, with", Text.GRAY),
                Text.of("& color codes: &b, &l, &#FF8800", Text.GRAY), Text.of("Long text continues on the", Text.GRAY),
                Text.of("sign's second line", Text.GRAY), Component.empty())
            .lore("Click to change").build(), e -> plugin.prompt().askLong(player, "Sidebar Text", typed -> {
            AdminActionEvent.call(player, "config", null, "sidebar.footer: " + typed);
            config.set("sidebar.footer", typed);
            plugin.saveConfig();
            player.sendMessage(Text.of("The sidebar now ends with ", Text.GRAY).append(Sidebar.footer()).append(Text.of(".", Text.GRAY)));
            new SetupMenu(player).open(player);
        }, () -> new SetupMenu(player).open(player)));
        long starting = Money.parse(config.getString("starting-balance", "0"));
        button(21, Icon.of(Material.EMERALD).name("Starting Balance")
            .lore(Text.of("Currently: ", Text.WHITE, Money.brief(Math.max(0, starting)), Text.MONEY))
            .lore(Text.of("What new players start with", Text.GRAY), Component.empty())
            .lore("Click to change").build(), e -> plugin.prompt().ask(player, "Amount", typed -> {
            run(player, "config", "set", "starting-balance", typed);
            new SetupMenu(player).open(player);
        }, () -> new SetupMenu(player).open(player)));

        long hopperItems = config.getLong("hoppers.items-per-transfer", 12);
        button(22, Icon.of(Material.HOPPER).name("Hopper Speed")
            .lore(current(hopperItems <= 1 ? "Vanilla" : hopperItems + "x"))
            .lore(Text.of("Items a hopper moves each", Text.GRAY), Text.of("cycle. 1 is vanilla, 12 moves", Text.GRAY),
                Text.of("30 items a second", Text.GRAY), Component.empty())
            .lore("Click to change").build(),
            e -> askNumber(player, "Items", "hoppers.items-per-transfer"));

        boolean nether = config.getBoolean("rtp.nether");
        button(23, toggle(Material.NETHERRACK, "Nether RTP", nether, "/rtp nether"), e -> {
            config.set("rtp.nether", !nether);
            save(player);
        });
        boolean end = config.getBoolean("rtp.end");
        button(24, toggle(Material.END_STONE, "End RTP", end, "/rtp end"), e -> {
            config.set("rtp.end", !end);
            save(player);
        });
        AfkArea afk = plugin.afk();
        Icon afkIcon = Icon.of(Names.get().afkIcon()).name("AFK Area");
        afkIcon.lore(afk.spot().map(spot -> Text.of("Currently: ", Text.WHITE).append(AfkArea.describe(spot))).orElse(current("Not set")));
        long perMinute = config.getLong("afk.shards-per-minute");
        afkIcon.lore(Text.of("Players within " + config.getInt("afk.radius") + " blocks earn", Text.GRAY),
            Text.of(Names.get().countInText(perMinute) + " a minute (/afk)", Text.GRAY), Component.empty());
        afkIcon.lore("Click to set it where you stand", "Right-click to remove it");
        button(25, afkIcon.build(), e -> {
            afk.set(e.isRightClick() ? null : player.getLocation());
            new SetupMenu(player).open(player);
        });

        button(28, Icon.of(Material.COMPARATOR).name("Configuration").lore("Edit all server settings").build(), e -> new ConfigMenu(player).open(player));
        button(29, Icon.of(Material.PLAYER_HEAD).name("Manage Player").lore("Balances, rank, settings and homes").build(), e -> PlayerAdminMenu.ask(player));
        button(30, Icon.of(Material.WHITE_BANNER).name("Manage Teams").lore("Members, leaders and shared homes").build(), e -> new TeamAdminMenu(player, 0).open(player));
        button(32, Icon.of(Material.CHEST).name("Manage Market").lore("Close listings and orders safely").build(), e -> new MarketAdminMenu(player, false, 0).open(player));
        button(33, Icon.of(Material.SPAWNER).name("Spawner Controls").lore("Inspect the spawner you are looking at").build(), e -> new SpawnerAdminMenu(player).open(player));
        button(31, Icon.of(Material.ANVIL).name("Reload")
            .lore(Text.of("Re-reads config.yml, prices.yml,", Text.GRAY), Text.of("crates.yml, shop.yml and spawners.yml", Text.GRAY), Component.empty())
            .lore("Click to reload").build(), e -> {
            plugin.reload();
            player.sendMessage(Text.of("SMPCore reloaded: " + plugin.catalog().entries().size() + " prices.", Text.MONEY));
            new SetupMenu(player).open(player);
        });
    }

    private static Component current(String value) {
        return Text.of("Currently: ", Text.WHITE, value, Text.accent());
    }

    private static ItemStack toggle(Material icon, String name, boolean on, String... about) {
        Icon item = Icon.of(icon).name(name)
            .lore(Text.of("Currently: ", Text.WHITE).append(Component.text(on ? "ON" : "OFF", on ? Text.ON : Text.OFF).decorate(TextDecoration.BOLD)));
        for (String line : about) item.lore(Text.of(line, Text.GRAY));
        return item.lore(Component.empty()).lore("Click to toggle").build();
    }

    /** Asks for a whole number on a sign, stores it if valid, and comes back here. */
    private static void askNumber(Player player, String label, String path) {
        SMPCore.get().prompt().ask(player, label, typed -> {
            run(player, "config", "set", path, typed);
            new SetupMenu(player).open(player);
        }, () -> new SetupMenu(player).open(player));
    }

    private static void save(Player player) {
        SMPCore.get().saveConfig();
        new SetupMenu(player).open(player);
    }
}
