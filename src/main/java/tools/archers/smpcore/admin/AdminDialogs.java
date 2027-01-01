package tools.archers.smpcore.admin;

import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Brand;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.amethyst.AmethystItems;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.crates.CrateType;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.spawners.Spawner;
import tools.archers.smpcore.spawners.SpawnerLoot;
import tools.archers.smpcore.spawners.SpawnerType;
import tools.archers.smpcore.spawners.Spawners;
import tools.archers.smpcore.ui.Dialogs;

/** Native Paper Dialog admin dashboard for /smp, /smp panel, /smp setup, /smp config, /smp player, and /smp spawners. */
public final class AdminDialogs {
    private AdminDialogs() {}

    /** Main /smp admin hub. */
    public static void openHub(Player admin) {
        SMPCore plugin = SMPCore.get();
        Brand brand = plugin.brand();
        String profile = plugin.getConfig().getString("spawners.loot-profile", "bagel");
        Component header = brand.title()
            .append(Text.of("\nPrices: ", Text.GRAY, plugin.catalog().entries().size() + " items", Text.WHITE,
                " | Spawner profile: ", Text.GRAY, profile, Text.accent()));

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Server Setup", Text.accent()), Text.of("Name, colors, sidebar, RTP, AFK, hoppers", Text.GRAY), 150,
                (p, v) -> openSetup(p)),
            Dialogs.adminButton(Text.of("Configuration", Text.accent()), Text.of("Edit any config group in one form", Text.GRAY), 150,
                (p, v) -> openConfigGroups(p)),
            Dialogs.adminButton(Text.of("Spawner Workbench", Text.accent()), Text.of("Inspect, boost rates, spawn & benchmark vs BagelSMP", Text.GRAY), 150,
                (p, v) -> openSpawners(p)),
            Dialogs.adminButton(Text.of(Names.get().amethyst() + " Items", AmethystItems.color()), Text.of("Give Tree Chopper, Sell Wand, Drill, Shovel, Elytra, Booster, Gift Box, Buckets", Text.GRAY), 150,
                (p, v) -> openAmethyst(p, p.getName())),
            Dialogs.adminButton(Text.of("Crates & Keys", Text.accent()), Text.of("Bind crate chests, set /crates warp, give keys, run Key-All", Text.GRAY), 150,
                (p, v) -> openCrates(p)),
            Dialogs.adminButton(Text.of("Manage Player", Text.accent()), Text.of("Balances, " + Names.get().inText() + ", + rank, spawners, progress", Text.GRAY), 150,
                (p, v) -> openPlayerPicker(p)),
            Dialogs.adminButton(Text.of("Set Held Item Worth", Text.accent()), Text.of("Price the item in your main hand", Text.GRAY), 150,
                (p, v) -> openSetWorth(p)),
            Dialogs.adminButton(Text.of("Manage Market", Text.accent()), Text.of("Inspect and close AH listings & orders", Text.GRAY), 150,
                (p, v) -> new MarketAdminMenu(p, false, 0).open(p)),
            Dialogs.adminButton(Text.of("Manage Teams", Text.accent()), Text.of("Inspect, transfer or disband teams", Text.GRAY), 150,
                (p, v) -> new TeamAdminMenu(p, 0).open(p)),
            Dialogs.adminButton(Text.of("Reload Files", Text.ON), Text.of("Reload config.yml, prices.yml, crates.yml, shop.yml, spawners.yml", Text.GRAY), 150, (p, v) -> {
                try {
                    AdminCommand.reload(p);
                    p.sendMessage(Text.of("SMPCore reloaded: " + SMPCore.get().catalog().entries().size() + " prices.", Text.MONEY));
                } catch (IllegalArgumentException e) {
                    p.sendMessage(Text.error(e.getMessage()));
                }
                openHub(p);
            }),
            Dialogs.adminButton(Text.of("Classic Chest Menu", Text.GRAY), Text.of("Open the chest-based /smp setup menu", Text.GRAY), 150,
                (p, v) -> new SetupMenu(p).open(p))
        );

        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("SMPCore Admin"),
            List.of(Dialogs.text(header)),
            List.of(),
            buttons,
            Dialogs.closeButton("Close"),
            2
        ));
    }

    /** Single-screen Server Setup form (replaces the multi-step sign wizard). */
    public static void openSetup(Player admin) {
        SMPCore plugin = SMPCore.get();
        var config = plugin.getConfig();
        Brand brand = plugin.brand();
        List<Dialogs.Choice> colorChoices = Arrays.stream(Brand.Color.values())
            .map(c -> new Dialogs.Choice(c.id(), Component.text(c.label(), c.text)))
            .toList();

        List<DialogInput> inputs = List.of(
            Dialogs.textInput("name", "Server Name (e.g. Archer -> ArcherSMP)", brand.name(), 16, 240),
            Dialogs.selectInput("theme", "Theme Color", colorChoices, brand.theme().id(), 240),
            Dialogs.selectInput("second", "Second Color", colorChoices, brand.second().id(), 240),
            Dialogs.textInput("region", "Region Label (e.g. NA East)", config.getString("server.region", ""), 32, 240),
            Dialogs.boolInput("sidebar", "Show Sidebar", config.getBoolean("sidebar.enabled", true)),
            Dialogs.textInput("footer", "Sidebar Footer (& color codes supported)", config.getString("sidebar.footer", ""), 48, 240),
            Dialogs.textInput("starting", "Starting Balance (e.g. 0, 5k)", config.getString("starting-balance", "0"), 24, 240),
            Dialogs.textInput("hoppers", "Hopper Speed (1 = vanilla, 12 = 30 items/s)", String.valueOf(config.getLong("hoppers.items-per-transfer", 12)), 12, 240),
            Dialogs.textInput("rtp_radius", "RTP Radius (blocks)", String.valueOf(config.getLong("rtp.radius", 10000)), 16, 240),
            Dialogs.textInput("rtp_cooldown", "RTP Cooldown (seconds)", String.valueOf(config.getLong("rtp.cooldown-seconds", 10)), 12, 240),
            Dialogs.boolInput("rtp_nether", "Allow Nether RTP", config.getBoolean("rtp.nether", true)),
            Dialogs.boolInput("rtp_end", "Allow End RTP", config.getBoolean("rtp.end", true)),
            Dialogs.boolInput("dialogs", "Use Native Dialog UI", config.getBoolean("ui.dialogs", true))
        );

        String afkDesc = plugin.afk().spot().map(spot -> "AFK Area: " + spot.getWorld().getName() + " " + spot.getBlockX() + ", " + spot.getBlockY() + ", " + spot.getBlockZ()).orElse("AFK Area: Not set");
        String rtpDesc = "RTP Center: " + config.getInt("rtp.center-x") + ", " + config.getInt("rtp.center-z");

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Save Setup", Text.ON), Text.of("Apply and save all fields above", Text.GRAY), 150, (p, view) -> {
                List<String> errors = new ArrayList<>();
                applyConfig(p, "server.name", Dialogs.textValue(view, "name", ""), errors);
                applyConfig(p, "server.theme", Dialogs.textValue(view, "theme", brand.theme().id()), errors);
                applyConfig(p, "server.second", Dialogs.textValue(view, "second", brand.second().id()), errors);
                applyConfig(p, "server.region", Dialogs.textValue(view, "region", ""), errors);
                applyConfig(p, "sidebar.enabled", String.valueOf(Dialogs.boolValue(view, "sidebar", true)), errors);
                applyConfig(p, "sidebar.footer", Dialogs.textValue(view, "footer", ""), errors);
                applyConfig(p, "starting-balance", Dialogs.textValue(view, "starting", "0"), errors);
                applyConfig(p, "hoppers.items-per-transfer", Dialogs.textValue(view, "hoppers", "12"), errors);
                applyConfig(p, "rtp.radius", Dialogs.textValue(view, "rtp_radius", "10000"), errors);
                applyConfig(p, "rtp.cooldown-seconds", Dialogs.textValue(view, "rtp_cooldown", "10"), errors);
                applyConfig(p, "rtp.nether", String.valueOf(Dialogs.boolValue(view, "rtp_nether", true)), errors);
                applyConfig(p, "rtp.end", String.valueOf(Dialogs.boolValue(view, "rtp_end", true)), errors);
                applyConfig(p, "ui.dialogs", String.valueOf(Dialogs.boolValue(view, "dialogs", true)), errors);
                SMPCore.get().saveConfig();
                SMPCore.get().applyConfiguration();
                if (errors.isEmpty()) p.sendMessage(Text.of("Saved server setup.", Text.MONEY));
                else errors.forEach(err -> p.sendMessage(Text.error(err)));
                openSetup(p);
            }),
            Dialogs.adminButton(Text.of("Set AFK Here", Text.accent()), Text.of("Set /afk destination to your current position", Text.GRAY), 150, (p, v) -> {
                AdminActionEvent.call(p, "config", null, "afk: " + AdminCommand.place(p.getLocation().getBlock()));
                SMPCore.get().afk().set(p.getLocation());
                p.sendMessage(Text.of("AFK area set to your current location.", Text.MONEY));
                openSetup(p);
            }),
            Dialogs.adminButton(Text.of("Set RTP Center Here", Text.accent()), Text.of("Center /rtp around your X/Z", Text.GRAY), 150, (p, v) -> {
                Location at = p.getLocation();
                AdminActionEvent.call(p, "config", null, "rtp.center: " + at.getBlockX() + ", " + at.getBlockZ());
                SMPCore.get().getConfig().set("rtp.center-x", at.getBlockX());
                SMPCore.get().getConfig().set("rtp.center-z", at.getBlockZ());
                SMPCore.get().saveConfig();
                p.sendMessage(Text.of("RTP center set to " + at.getBlockX() + ", " + at.getBlockZ() + ".", Text.MONEY));
                openSetup(p);
            }),
            Dialogs.adminButton(Text.of("Reset RTP Center (0,0)", Text.GRAY), null, 150, (p, v) -> {
                AdminActionEvent.call(p, "config", null, "rtp.center: 0, 0");
                SMPCore.get().getConfig().set("rtp.center-x", 0);
                SMPCore.get().getConfig().set("rtp.center-z", 0);
                SMPCore.get().saveConfig();
                p.sendMessage(Text.of("RTP center reset to 0, 0.", Text.MONEY));
                openSetup(p);
            })
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openHub(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Server Setup"),
            List.of(Dialogs.text(Text.of(afkDesc + " | " + rtpDesc, Text.GRAY))),
            inputs,
            buttons,
            back,
            2
        ));
    }

    /** Pick a config group to edit all of its keys in one Dialog form. */
    public static void openConfigGroups(Player admin) {
        List<String> groups = ConfigOptions.ALL.stream().map(ConfigOptions.Option::group).distinct().toList();
        List<ActionButton> buttons = new ArrayList<>();
        for (String group : groups) {
            long count = ConfigOptions.ALL.stream().filter(o -> o.group().equals(group)).count();
            buttons.add(Dialogs.adminButton(Text.of(group, Text.accent()), Text.of(count + " settings", Text.GRAY), 140,
                (p, v) -> openConfigGroup(p, group)));
        }
        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openHub(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Configuration"),
            List.of(Dialogs.text(Text.of("Choose a category to edit its settings:", Text.GRAY))),
            List.of(),
            buttons,
            back,
            2
        ));
    }

    /** Edits every ConfigOption in one group on a single Dialog screen. */
    public static void openConfigGroup(Player admin, String group) {
        var config = SMPCore.get().getConfig();
        List<ConfigOptions.Option> options = ConfigOptions.ALL.stream().filter(o -> o.group().equals(group)).toList();
        List<DialogInput> inputs = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) {
            ConfigOptions.Option opt = options.get(i);
            String key = "opt_" + i;
            if (opt.toggle()) {
                inputs.add(Dialogs.boolInput(key, opt.label(), config.getBoolean(opt.path())));
            } else if (opt.path().equals("spawners.loot-profile")) {
                inputs.add(Dialogs.selectInput(key, opt.label(), List.of(
                    Dialogs.Choice.of("bagel", "bagel (spawners.yml / measured)"),
                    Dialogs.Choice.of("donut", "donut (classic drops)"),
                    Dialogs.Choice.of("vanilla", "vanilla (mob loot tables)")
                ), config.getString(opt.path(), "bagel"), 260));
            } else if (opt.path().equals("crates.keyall-crate") && !CrateType.all().isEmpty()) {
                inputs.add(Dialogs.selectInput(key, opt.label(), crateChoices(), config.getString(opt.path()), 260));
            } else if (opt.path().equals("amethyst.sound")) {
                inputs.add(Dialogs.selectInput(key, opt.label(), List.of(
                    Dialogs.Choice.of("block_amethyst_block_resonate", "Amethyst Resonate (clean ring)"),
                    Dialogs.Choice.of("block_amethyst_block_break", "Amethyst Break (crystal shatter)"),
                    Dialogs.Choice.of("block_amethyst_block_hit", "Amethyst Hit (short ring)"),
                    Dialogs.Choice.of("block_amethyst_cluster_place", "Amethyst Cluster Place"),
                    Dialogs.Choice.of("block_amethyst_block_chime", "Amethyst Chime (sparkle)"),
                    Dialogs.Choice.of("none", "None (vanilla block sound only)")
                ), config.getString(opt.path(), "block_amethyst_block_resonate"), 260));
            } else if (opt.path().equals("server.theme") || opt.path().equals("server.second")) {
                List<Dialogs.Choice> colorChoices = Arrays.stream(Brand.Color.values())
                    .map(c -> new Dialogs.Choice(c.id(), Component.text(c.label(), c.text)))
                    .toList();
                inputs.add(Dialogs.selectInput(key, opt.label(), colorChoices, config.getString(opt.path(), "yellow"), 260));
            } else {
                inputs.add(Dialogs.textInput(key, opt.label(), opt.value(config), 256, 260));
            }
        }

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Save " + group, Text.ON), Text.of("Validate and apply all changes", Text.GRAY), 160, (p, view) -> {
                List<String> errors = new ArrayList<>();
                for (int i = 0; i < options.size(); i++) {
                    ConfigOptions.Option opt = options.get(i);
                    String key = "opt_" + i;
                    String raw = opt.toggle() ? String.valueOf(Dialogs.boolValue(view, key, config.getBoolean(opt.path())))
                        : Dialogs.textValue(view, key, opt.value(config));
                    applyConfig(p, opt.path(), raw, errors);
                }
                SMPCore.get().saveConfig();
                SMPCore.get().applyConfiguration();
                if (errors.isEmpty()) p.sendMessage(Text.of("Saved " + group + " settings.", Text.MONEY));
                else errors.forEach(err -> p.sendMessage(Text.error(err)));
                openConfigGroup(p, group);
            })
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openConfigGroups(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text(group + " Settings"),
            List.of(Dialogs.text(Text.of("Edit values below and click Save.", Text.GRAY))),
            inputs,
            buttons,
            back,
            1
        ));
    }

    // --- Spawner Workbench & Rate Testing

    private static final SpawnerType DEFAULT_SPAWNER = SpawnerType.parse("blaze");

    /** Spawner Workbench: inspects looked-at spawner (count, rate, live observed vs BagelSMP baseline) plus spawn/bench/rate tools. */
    public static void openSpawners(Player admin) {
        SMPCore plugin = SMPCore.get();
        Block block = admin.getTargetBlockExact(6);
        Spawner spawner = plugin.spawners().at(block).orElse(null);

        if (spawner == null) {
            List<ActionButton> buttons = List.of(
                Dialogs.adminButton(Text.of("Give Boosted Spawner", Text.accent()), Text.of("Spawn spawners with custom rate (1x, 10x, 100x...)", Text.GRAY), 160,
                    (p, v) -> openGiveSpawner(p, p.getName(), DEFAULT_SPAWNER)),
                Dialogs.adminButton(Text.of("Rate Benchmark", Text.accent()), Text.of("Simulate drops/hr & $/hr vs BagelSMP baseline", Text.GRAY), 160,
                    (p, v) -> openBenchmarkForm(p, DEFAULT_SPAWNER, 1, 1.0, 1.0)),
                Dialogs.adminButton(Text.of("Edit Drop Rates", Text.accent()), Text.of("Edit spawners.yml hourly rates live", Text.GRAY), 160,
                    (p, v) -> openMobRatesPicker(p)),
                Dialogs.adminButton(Text.of("Global Spawner Settings", Text.WHITE), Text.of("Cycle seconds, mobs/cycle, Silk Touch, sneak-mine", Text.GRAY), 160,
                    (p, v) -> openConfigGroup(p, "Spawners"))
            );
            ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openHub(p));
            Dialogs.show(admin, Dialogs.multiAction(
                Component.text("Spawner Workbench"),
                List.of(Dialogs.text(Text.of("Tip: Look at a placed shop spawner within 6 blocks to inspect and tune its stack size, rate multiplier, and live output.", Text.GRAY))),
                List.of(),
                buttons,
                back,
                2
            ));
            return;
        }

        var config = plugin.getConfig();
        String profile = config.getString("spawners.loot-profile", "bagel");
        long cycleSec = config.getLong("spawners.seconds-per-cycle", 25);
        int mobsPerCycle = config.getInt("spawners.mobs-per-cycle", 2);
        long capacity = spawner.capacity(config.getLong("spawners.capacity-per-spawner", 2304));
        long pct = Math.round(spawner.stored() * 100.0 / Math.max(1, capacity));

        Map<Material, Double> expected = SpawnerLoot.expectedPerHour(profile, spawner.type(), spawner.count(), spawner.rate(), cycleSec, mobsPerCycle);
        Map<Material, Double> baseline = SpawnerLoot.bagelBaselinePerHour(spawner.type(), spawner.count());
        Map<Material, Double> observed = spawner.observedPerHour(cycleSec);

        double expTotal = expected.values().stream().mapToDouble(Double::doubleValue).sum();
        double baseTotal = baseline.values().stream().mapToDouble(Double::doubleValue).sum();
        double obsTotal = observed.values().stream().mapToDouble(Double::doubleValue).sum();
        long expDollars = hourlyValueCents(expected);

        StringBuilder info = new StringBuilder();
        info.append(spawner.count()).append("x ").append(spawner.type().displayName()).append(" (Rate: ").append(Spawners.formatRate(spawner.rate())).append(")\n");
        info.append("Stored: ").append(Money.number(spawner.stored())).append(" / ").append(Money.number(capacity)).append(" (").append(pct).append("%)\n");
        info.append("Expected: ").append(fmtRate(expTotal)).append(" items/hr (").append(Money.brief(expDollars)).append("/hr @ 1.0x)\n");
        info.append("BagelSMP 1x Baseline: ").append(baseline.isEmpty() ? "Unmeasured" : fmtRate(baseTotal) + " items/hr").append("\n");
        if (spawner.activeCycles() > 0) {
            info.append("Live Observed: ").append(fmtRate(obsTotal)).append(" items/hr (").append(spawner.activeCycles()).append(" active cycles)");
        } else {
            info.append("Live Observed: Waiting for active cycle...");
        }

        List<DialogInput> inputs = List.of(
            Dialogs.textInput("count", "Stack Size", String.valueOf(spawner.count()), 16, 220),
            Dialogs.textInput("rate", "Rate Multiplier (e.g. 1x, 10x, 100x)", Spawners.formatRate(spawner.rate()), 16, 220)
        );

        String worldName = block.getWorld().getName();
        int bx = block.getX(), by = block.getY(), bz = block.getZ();

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Apply Stack & Rate", Text.ON), Text.of("Update this placed spawner now", Text.GRAY), 150, (p, view) -> {
                var w = Bukkit.getWorld(worldName);
                Block target = w == null ? null : w.getBlockAt(bx, by, bz);
                try {
                    long newCount = Money.count(Dialogs.textValue(view, "count", String.valueOf(spawner.count())));
                    if (newCount < 1 || newCount > Integer.MAX_VALUE) throw new IllegalArgumentException("Use a stack size of at least 1.");
                    double newRate = Spawners.parseRate(Dialogs.textValue(view, "rate", Spawners.formatRate(spawner.rate())));
                    AdminActionEvent.call(p, "spawner", null, spawner.type().displayName() + " at " + bx + ", " + by + ", " + bz + " in " + worldName + ": "
                        + newCount + "x @ " + Spawners.formatRate(newRate));
                    SMPCore.get().spawners().setCount(target, (int) newCount);
                    SMPCore.get().spawners().setRate(target, newRate);
                    p.sendMessage(Text.of("Updated spawner to " + newCount + "x @ " + Spawners.formatRate(newRate) + ".", Text.MONEY));
                } catch (IllegalArgumentException e) {
                    p.sendMessage(Text.error(e.getMessage()));
                }
                openSpawners(p);
            }),
            Dialogs.adminButton(Text.of("Benchmark This Stack", Text.accent()), Text.of("Simulate 1 hour vs BagelSMP baseline", Text.GRAY), 150, (p, v) -> {
                try {
                    var res = SpawnerLoot.benchmark(profile, spawner.type(), spawner.count(), 1.0, spawner.rate(), cycleSec, mobsPerCycle, ThreadLocalRandom.current());
                    openBenchmarkResult(p, res);
                } catch (IllegalArgumentException e) {
                    p.sendMessage(Text.error(e.getMessage()));
                    openSpawners(p);
                }
            }),
            Dialogs.adminButton(Text.of("Reset Live Timer", Text.WHITE), Text.of("Clear observed items/hr counter", Text.GRAY), 150, (p, v) -> {
                spawner.resetStats();
                p.sendMessage(Text.of("Reset live production stats for this spawner.", Text.GRAY));
                openSpawners(p);
            }),
            Dialogs.adminButton(Text.of("Give Boosted Spawner", Text.accent()), null, 150,
                (p, v) -> openGiveSpawner(p, p.getName(), spawner.type())),
            Dialogs.adminButton(Text.of("Edit Drop Rates", Text.WHITE), Text.of("Edit " + spawner.type().displayName() + " rates in spawners.yml", Text.GRAY), 150,
                (p, v) -> openEditMobRates(p, spawner.type())),
            Dialogs.adminButton(Text.of("Global Spawner Settings", Text.GRAY), null, 150,
                (p, v) -> openConfigGroup(p, "Spawners"))
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openHub(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Spawner: " + spawner.type().displayName()),
            List.of(Dialogs.item(plugin.shop().spawner(spawner.type(), spawner.rate()), Component.text(info.toString(), Text.WHITE))),
            inputs,
            buttons,
            back,
            2
        ));
    }

    /** Give normal or rate-boosted spawners to any online player. */
    public static void openGiveSpawner(Player admin, String targetName, SpawnerType defaultType) {
        List<Dialogs.Choice> mobChoices = SpawnerLoot.knownTypes().stream()
            .map(m -> Dialogs.Choice.of(m.key(), m.displayName()))
            .toList();
        List<DialogInput> inputs = List.of(
            Dialogs.textInput("player", "Online Player", targetName, 24, 240),
            Dialogs.selectInput("mob", "Spawner", mobChoices, defaultType.key(), 240),
            Dialogs.textInput("amount", "Amount (e.g. 1, 16, 64)", "1", 12, 240),
            Dialogs.textInput("rate", "Rate Multiplier (e.g. 1x, 10x, 100x)", "10x", 12, 240)
        );

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Give Custom Rate", Text.ON), Text.of("Give using the rate above", Text.GRAY), 150,
                (p, v) -> giveFromForm(p, v, null)),
            Dialogs.adminButton(Text.of("Give 1x (Normal)", Text.WHITE), null, 150,
                (p, v) -> giveFromForm(p, v, "1x")),
            Dialogs.adminButton(Text.of("Give 10x (Test)", Text.accent()), null, 150,
                (p, v) -> giveFromForm(p, v, "10x")),
            Dialogs.adminButton(Text.of("Give 100x (Fast Test)", Text.accent()), null, 150,
                (p, v) -> giveFromForm(p, v, "100x"))
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openSpawners(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Give Shop Spawner"),
            List.of(Dialogs.text(Text.of("Boosted spawners keep their rate when placed and mined, and stack only with matching rates.", Text.GRAY))),
            inputs,
            buttons,
            back,
            2
        ));
    }

    private static void giveFromForm(Player admin, io.papermc.paper.dialog.DialogResponseView view, String overrideRate) {
        String player = Dialogs.textValue(view, "player", admin.getName());
        String mob = Dialogs.textValue(view, "mob", "blaze");
        String amount = Dialogs.textValue(view, "amount", "1");
        String rate = overrideRate != null ? overrideRate : Dialogs.textValue(view, "rate", "1x");
        runAdminCommand(admin, "spawner", player, mob, amount, rate);
        SpawnerType type = SpawnerType.parse(mob);
        openGiveSpawner(admin, player, type == null ? DEFAULT_SPAWNER : type);
    }

    /** Benchmark form: simulate any spawner, stack, duration, and rate multiplier against BagelSMP measured rates. */
    public static void openBenchmarkForm(Player admin, SpawnerType type, int stack, double hours, double rate) {
        List<Dialogs.Choice> mobChoices = SpawnerLoot.knownTypes().stream()
            .map(m -> Dialogs.Choice.of(m.key(), m.displayName() + (SpawnerLoot.BAGEL.containsKey(m) ? " (Bagel measured)" : " (unmeasured)")))
            .toList();
        List<DialogInput> inputs = List.of(
            Dialogs.selectInput("mob", "Spawner", mobChoices, type.key(), 260),
            Dialogs.textInput("stack", "Stack Size", String.valueOf(stack), 12, 260),
            Dialogs.textInput("hours", "Simulated Hours (e.g. 1, 10, 24)", stripDouble(hours), 12, 260),
            Dialogs.textInput("rate", "Rate Multiplier (e.g. 1x, 10x)", Spawners.formatRate(rate), 12, 260)
        );

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Run Benchmark", Text.ON), Text.of("Run exact drop simulation now", Text.GRAY), 160, (p, view) -> {
                try {
                    String mobKey = Dialogs.textValue(view, "mob", "blaze");
                    SpawnerType chosen = SpawnerType.parse(mobKey);
                    if (chosen == null) throw new IllegalArgumentException("Unknown mob or block: " + mobKey);
                    long st = Money.count(Dialogs.textValue(view, "stack", "1"));
                    if (st < 1 || st > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid stack size.");
                    double hrs = Double.parseDouble(Dialogs.textValue(view, "hours", "1"));
                    double rt = Spawners.parseRate(Dialogs.textValue(view, "rate", "1x"));
                    var cfg = SMPCore.get().getConfig();
                    var res = SpawnerLoot.benchmark(
                        cfg.getString("spawners.loot-profile", "bagel"),
                        chosen, (int) st, hrs, rt,
                        cfg.getLong("spawners.seconds-per-cycle", 25),
                        cfg.getInt("spawners.mobs-per-cycle", 2),
                        ThreadLocalRandom.current()
                    );
                    openBenchmarkResult(p, res);
                } catch (IllegalArgumentException e) {
                    p.sendMessage(Text.error(e.getMessage()));
                    openBenchmarkForm(p, type, stack, hours, rate);
                }
            })
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openSpawners(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Spawner Rate Benchmark"),
            List.of(Dialogs.text(Text.of("Simulates your server's exact spawner drop math and compares it to BagelSMP's measured rates.", Text.GRAY))),
            inputs,
            buttons,
            back,
            1
        ));
    }

    /** Displays a benchmark result vs expected and BagelSMP measured baselines. */
    public static void openBenchmarkResult(Player admin, SpawnerLoot.BenchmarkResult res) {
        StringBuilder sb = new StringBuilder();
        sb.append(res.stack()).append("x ").append(res.type().displayName())
            .append(" @ ").append(Spawners.formatRate(res.rate()))
            .append(" (profile: ").append(res.profile()).append(")\n");
        sb.append("Simulated ").append(stripDouble(res.hours())).append("h (").append(Money.number(res.cycles())).append(" cycles, ")
            .append(Money.number(res.totalRolls())).append(" mob rolls)\n\n");

        Map<Material, Double> simHourly = new java.util.LinkedHashMap<>();
        for (SpawnerLoot.DropBench d : res.drops()) {
            simHourly.put(d.item(), d.simulatedPerHour());
            sb.append(Catalog.name(new ItemStack(d.item()))).append(":\n");
            sb.append("  Sim: ").append(fmtRate(d.simulatedPerHour())).append("/hr (total ").append(Money.number(d.totalSimulated())).append(")\n");
            sb.append("  Exp: ").append(fmtRate(d.expectedPerHour())).append("/hr");
            if (d.bagelBaselinePerHour() > 0) {
                double ratio = d.simulatedPerHour() / d.bagelBaselinePerHour();
                sb.append(" | Bagel 1x: ").append(fmtRate(d.bagelBaselinePerHour())).append("/hr (").append(String.format(Locale.US, "%.2fx", ratio)).append(")");
            }
            sb.append("\n");
        }
        long dollars1x = hourlyValueCents(simHourly);
        sb.append("\nValue/hr (prices.yml): ")
            .append(Money.brief(dollars1x)).append(" @ 1.0x | ")
            .append(Money.brief(dollars1x * 2)).append(" @ 2.0x | ")
            .append(Money.brief(dollars1x * 3)).append(" @ 3.0x");
        if (!res.measuredOnBagel()) sb.append("\n(Note: this spawner was not measured on BagelSMP)");

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Re-run", Text.ON), null, 130, (p, v) -> {
                var cfg = SMPCore.get().getConfig();
                var next = SpawnerLoot.benchmark(res.profile(), res.type(), res.stack(), res.hours(), res.rate(),
                    cfg.getLong("spawners.seconds-per-cycle", 25), cfg.getInt("spawners.mobs-per-cycle", 2), ThreadLocalRandom.current());
                openBenchmarkResult(p, next);
            }),
            Dialogs.adminButton(Text.of("Change Parameters", Text.accent()), null, 150,
                (p, v) -> openBenchmarkForm(p, res.type(), res.stack(), res.hours(), res.rate())),
            Dialogs.adminButton(Text.of("Edit Rates", Text.WHITE), null, 130,
                (p, v) -> openEditMobRates(p, res.type()))
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openSpawners(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Benchmark: " + res.type().displayName()),
            List.of(Dialogs.item(SMPCore.get().shop().spawner(res.type(), res.rate()), Component.text(sb.toString(), Text.WHITE))),
            List.of(),
            buttons,
            back,
            3
        ));
    }

    /** Pick a spawner whose spawners.yml hourly rates to edit. */
    public static void openMobRatesPicker(Player admin) {
        List<ActionButton> buttons = new ArrayList<>();
        for (SpawnerType type : SpawnerLoot.knownTypes()) {
            List<SpawnerLoot.Rate> rates = SpawnerLoot.bagelRates(type);
            double total = rates == null ? 0 : rates.stream().mapToDouble(SpawnerLoot.Rate::perHour).sum();
            String label = type.displayName();
            Component tip = Text.of((rates == null ? "No bagel rates" : fmtRate(total) + " items/hr @ 1x")
                + (SpawnerLoot.BAGEL.containsKey(type) ? " (Bagel measured)" : " (editable estimate)"), Text.GRAY);
            buttons.add(Dialogs.adminButton(Text.of(label, Text.accent()), tip, 140,
                (p, v) -> openEditMobRates(p, type)));
        }
        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openSpawners(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Edit spawners.yml Rates"),
            List.of(Dialogs.text(Text.of("Select a spawner to edit its drops per spawner per hour (at 1.0x rate):", Text.GRAY))),
            List.of(),
            buttons,
            back,
            3
        ));
    }

    /** Edits one spawner's drops/hr directly in spawners.yml and reloads. */
    public static void openEditMobRates(Player admin, SpawnerType type) {
        List<SpawnerLoot.Rate> rates = SpawnerLoot.bagelRates(type);
        List<SpawnerLoot.Rate> editable = rates == null ? List.of() : rates;
        List<DialogInput> inputs = new ArrayList<>();
        for (int i = 0; i < editable.size(); i++) {
            SpawnerLoot.Rate r = editable.get(i);
            inputs.add(Dialogs.textInput("drop_" + i, Catalog.name(new ItemStack(r.item())) + " (items/spawner/hr)", stripDouble(r.perHour()), 16, 240));
        }
        inputs.add(Dialogs.textInput("add_item", "Optional: Add Drop Item ID (e.g. bone)", "", 32, 240));
        inputs.add(Dialogs.textInput("add_rate", "Optional: New Drop Items/hr", "", 16, 240));

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Save Rates", Text.ON), Text.of("Write to spawners.yml and reload", Text.GRAY), 150, (p, view) -> {
                try {
                    File file = new File(SMPCore.get().getDataFolder(), "spawners.yml");
                    YamlConfiguration yaml = new YamlConfiguration();
                    if (file.exists()) yaml.load(file);
                    String mobPath = "mobs." + type.key() + ".drops";
                    yaml.set(mobPath, null);
                    for (int i = 0; i < editable.size(); i++) {
                        String raw = Dialogs.textValue(view, "drop_" + i, "0");
                        double val = Double.parseDouble(raw);
                        if (!Double.isFinite(val) || val < 0) throw new IllegalArgumentException("Rate must be >= 0.");
                        if (val > 0) yaml.set(mobPath + "." + editable.get(i).item().getKey().getKey(), val);
                    }
                    String addItem = Dialogs.textValue(view, "add_item", "");
                    String addRate = Dialogs.textValue(view, "add_rate", "");
                    if (!addItem.isEmpty()) {
                        Material m = Material.matchMaterial(addItem);
                        if (m == null || !m.isItem()) throw new IllegalArgumentException("Unknown item: " + addItem);
                        double val = Double.parseDouble(addRate.isEmpty() ? "0" : addRate);
                        if (!Double.isFinite(val) || val <= 0) throw new IllegalArgumentException("New drop rate must be > 0.");
                        yaml.set(mobPath + "." + m.getKey().getKey(), val);
                    }
                    AdminActionEvent.call(p, "spawner", null, "What " + type.displayName() + " spawners make");
                    yaml.save(file);
                    SMPCore.get().reload();
                    p.sendMessage(Text.of("Saved " + type.displayName() + " rates to spawners.yml.", Text.MONEY));
                } catch (Exception e) {
                    p.sendMessage(Text.error(e.getMessage()));
                }
                openEditMobRates(p, type);
            })
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openMobRatesPicker(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text(type.displayName() + " Drop Rates"),
            List.of(Dialogs.text(Text.of("Set a drop to 0 to remove it. Values are per 1 spawner per hour at 1.0x.", Text.GRAY))),
            inputs,
            buttons,
            back,
            1
        ));
    }

    // --- Player Management & Set Worth

    /** Pick an online player or enter any offline player's name. */
    public static void openPlayerPicker(Player admin) {
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(Dialogs.adminButton(Text.of("Open Typed Player", Text.ON), Text.of("Works for offline players too", Text.GRAY), 150, (p, view) -> {
            String name = Dialogs.textValue(view, "player", "");
            var account = SMPCore.get().accounts().find(name);
            if (account.isEmpty()) {
                p.sendMessage(Text.error("This user does not exist."));
                openPlayerPicker(p);
                return;
            }
            openPlayer(p, account.get());
        }));
        for (Player online : Bukkit.getOnlinePlayers()) {
            buttons.add(Dialogs.adminButton(Text.of(online.getName(), Text.WHITE), Text.of("Online — click to manage", Text.GRAY), 150, (p, v) -> {
                SMPCore.get().accounts().find(online.getName()).ifPresent(acc -> openPlayer(p, acc));
            }));
        }
        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openHub(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Manage Player"),
            List.of(Dialogs.text(Text.of("Type any known player name or click an online player:", Text.GRAY))),
            List.of(Dialogs.textInput("player", "Player Name", admin.getName(), 24, 240)),
            buttons,
            back,
            2
        ));
    }

    /** Single-screen player controls for balances, shards, + rank, and quick links. */
    public static void openPlayer(Player admin, Accounts.Account target) {
        SMPCore plugin = SMPCore.get();
        long bal = plugin.accounts().balance(target.uuid());
        long shards = plugin.shards().balance(target.uuid());
        boolean plus = plugin.plus().granted(target.uuid());
        long until = plugin.plus().until(target.uuid());

        List<DialogInput> inputs = List.of(
            Dialogs.textInput("balance", "Balance (e.g. 10k, 2.5m)", Money.plainDollars(bal), 24, 240),
            Dialogs.textInput("shards", Names.get().shards() + " (e.g. 500, 10k)", String.valueOf(shards), 24, 240),
            Dialogs.boolInput("plus", "Grant " + plugin.brand().plainPlus() + " Rank", plus),
            Dialogs.textInput("days", plugin.brand().plainPlus() + " Days (blank = for good)", "", 8, 240)
        );

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Save Player", Text.ON), Text.of("Apply balance, " + Names.get().inText() + ", and + rank", Text.GRAY), 150, (p, view) -> {
                String newBal = Dialogs.textValue(view, "balance", "");
                if (!newBal.isEmpty() && !newBal.equals(Money.plainDollars(bal))) {
                    plugin.getCommand("eco").execute(p, "eco", new String[] {"set", target.name(), newBal});
                }
                String newShards = Dialogs.textValue(view, "shards", "");
                if (!newShards.isEmpty() && !newShards.equals(String.valueOf(shards))) {
                    runAdminCommand(p, "shards", "set", target.name(), newShards);
                }
                boolean wantPlus = Dialogs.boolValue(view, "plus", plus);
                String days = Dialogs.textValue(view, "days", "");
                if (!wantPlus && plus) runAdminCommand(p, "plus", "remove", target.name());
                else if (wantPlus && !days.isEmpty()) runAdminCommand(p, "plus", "give", target.name(), days);
                else if (wantPlus && !plus) runAdminCommand(p, "plus", "give", target.name());
                openPlayer(p, target);
            }),
            Dialogs.adminButton(Text.of("Give Spawner", Text.accent()), Text.of("Give normal or boosted spawners", Text.GRAY), 150,
                (p, v) -> openGiveSpawner(p, target.name(), DEFAULT_SPAWNER)),
            Dialogs.adminButton(Text.of("Sell Progress", Text.WHITE), Text.of("Edit category sell progress", Text.GRAY), 150,
                (p, v) -> openPlayerProgress(p, target)),
            Dialogs.adminButton(Text.of("Settings & Homes (Chest)", Text.GRAY), Text.of("Open full chest controls for settings & homes", Text.GRAY), 150,
                (p, v) -> new PlayerAdminMenu(p, target).open(p))
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openPlayerPicker(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Player: " + target.name()),
            List.of(Dialogs.text(Text.of("Balance: ", Text.GRAY, Money.full(bal), Text.MONEY, " | " + Names.get().shards() + ": ", Text.GRAY, String.valueOf(shards), Names.get().shardColor(),
                !plus ? "" : " | " + plugin.brand().plainPlus() + ": " + (until == Plus.FOREVER ? "for good" : Text.duration(java.time.Duration.ofMillis(until - System.currentTimeMillis())) + " left"), Text.GRAY))),
            inputs,
            buttons,
            back,
            2
        ));
    }

    private static void openPlayerProgress(Player admin, Accounts.Account target) {
        var earned = SMPCore.get().sell().progress(target.uuid());
        List<DialogInput> inputs = new ArrayList<>();
        for (SellCategory cat : SellCategory.values()) {
            inputs.add(Dialogs.textInput(cat.id(), cat.label + " (dollars, e.g. 25k, 1b)", Money.plainDollars(earned.get(cat)), 24, 240));
        }
        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Save All Progress", Text.ON), null, 160, (p, view) -> {
                for (SellCategory cat : SellCategory.values()) {
                    String val = Dialogs.textValue(view, cat.id(), "0");
                    if (!val.equals(Money.plainDollars(earned.get(cat)))) {
                        runAdminCommand(p, "progress", target.name(), cat.id(), val);
                    }
                }
                openPlayer(p, target);
            })
        );
        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openPlayer(p, target));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text(target.name() + " Sell Progress"),
            List.of(Dialogs.text(Text.of("Edit money earned per sell category:", Text.GRAY))),
            inputs,
            buttons,
            back,
            1
        ));
    }

    /** Price the item in the admin's main hand using a Dialog with item preview. */
    public static void openSetWorth(Player admin) {
        ItemStack held = admin.getInventory().getItemInMainHand();
        if (held.isEmpty()) {
            admin.sendMessage(Text.error("Hold the item you want to price in your main hand."));
            openHub(admin);
            return;
        }
        String key = Catalog.key(held);
        var existing = SMPCore.get().catalog().entry(key);
        String currentPrice = existing.map(e -> Money.plainDollars(e.price())).orElse("0");
        String currentCat = existing.map(e -> e.category().id()).orElse("blocks");
        List<Dialogs.Choice> catChoices = Arrays.stream(SellCategory.values())
            .map(c -> Dialogs.Choice.of(c.id(), c.label))
            .toList();

        List<DialogInput> inputs = List.of(
            Dialogs.textInput("price", "Sell Price (0 removes sell value)", currentPrice, 24, 240),
            Dialogs.selectInput("category", "Sell Category", catChoices, currentCat, 240)
        );

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Save Price", Text.ON), Text.of("Write to prices.yml and reload", Text.GRAY), 150, (p, view) -> {
                String price = Dialogs.textValue(view, "price", "0");
                String cat = Dialogs.textValue(view, "category", currentCat);
                runAdminCommand(p, "setworth", "hand", price, cat);
                openHub(p);
            })
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openHub(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Set Held Item Worth"),
            List.of(Dialogs.item(held.asOne(), Text.of(Catalog.name(held), Text.WHITE, "\nKey: ", Text.GRAY, key, Text.GRAY))),
            inputs,
            buttons,
            back,
            1
        ));
    }

    // --- Helpers

    /** Dialog to give any of the Amethyst items with optional custom self-destruct duration. */
    public static void openAmethyst(Player admin, String defaultPlayer) {
        List<DialogInput> inputs = List.of(
            Dialogs.textInput("player", "Online Player", defaultPlayer, 24, 240),
            Dialogs.textInput("amount", "Amount", "1", 8, 240),
            Dialogs.textInput("hours", "Self Destruct Hours (blank = as usual, 0 = never)", "", 12, 240)
        );
        List<ActionButton> buttons = new ArrayList<>();
        for (AmethystItems.Type type : AmethystItems.Type.values()) {
            String desc = type.description().isEmpty() ? "" : type.description().getFirst();
            buttons.add(Dialogs.adminButton(Text.of(type.label(), AmethystItems.color()), Text.of(desc, Text.GRAY), 160, (p, view) -> {
                String target = Dialogs.textValue(view, "player", p.getName());
                String amt = Dialogs.textValue(view, "amount", "1");
                String hrs = Dialogs.textValue(view, "hours", "");
                if (hrs.isEmpty()) runAdminCommand(p, "amethyst", target, type.id, amt);
                else runAdminCommand(p, "amethyst", target, type.id, amt, hrs);
                openAmethyst(p, target);
            }));
        }
        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openHub(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text(Names.get().amethyst() + " Items"),
            List.of(Dialogs.text(Text.of("Click an item to give it with the player, amount, and timer above:", Text.GRAY))),
            inputs,
            buttons,
            back,
            2
        ));
    }

    /** Dialog to bind physical crate chests, set /crates warp, trigger Key-All, and grant keys. */
    public static void openCrates(Player admin) {
        if (CrateType.all().isEmpty()) {
            admin.sendMessage(Text.error("crates.yml has no crates."));
            return;
        }
        var crates = SMPCore.get().crates();
        String last = CrateType.all().getLast().id;
        Block target = admin.getTargetBlockExact(6);
        var bound = crates.crateAt(target);
        String targetLine = target == null || target.getType().isAir()
            ? "Look at a chest within 6 blocks to bind it as a crate."
            : "Looking at: " + target.getType().name().toLowerCase(Locale.ROOT)
                + (bound.isPresent() ? " (bound to " + bound.get().crateName() + ")" : " (not a crate)");
        var until = crates.timeUntilKeyAll();
        String keyAllLine = until == null ? "Key-All: Disabled" : "Next Key-All: " + Text.countdown(until);

        List<DialogInput> inputs = List.of(
            Dialogs.textInput("player", "Player for Keys", admin.getName(), 24, 240),
            Dialogs.selectInput("crate", "Crate Type", crateChoices(), last, 240),
            Dialogs.textInput("amount", "Key Amount", "1", 12, 240)
        );

        List<ActionButton> buttons = List.of(
            Dialogs.adminButton(Text.of("Give Keys", Text.ON), Text.of("Add keys to the player's balance", Text.GRAY), 150, (p, view) -> {
                runAdminCommand(p, "keys", "give",
                    Dialogs.textValue(view, "player", p.getName()),
                    Dialogs.textValue(view, "crate", last),
                    Dialogs.textValue(view, "amount", "1"));
                openCrates(p);
            }),
            Dialogs.adminButton(Text.of("Bind Looked-At Block", Text.accent()), Text.of("Make the block you're looking at open the selected crate", Text.GRAY), 150, (p, view) -> {
                runAdminCommand(p, "crates", "set", Dialogs.textValue(view, "crate", last));
                openCrates(p);
            }),
            Dialogs.adminButton(Text.of("Unbind Looked-At Block", Text.OFF), Text.of("Remove crate binding from looked-at block", Text.GRAY), 150, (p, v) -> {
                runAdminCommand(p, "crates", "remove");
                openCrates(p);
            }),
            Dialogs.adminButton(Text.of("Set /crates Warp Here", Text.accent()), Text.of("Set /crates teleport destination to your position", Text.GRAY), 150, (p, v) -> {
                runAdminCommand(p, "crates", "setwarp");
                openCrates(p);
            }),
            Dialogs.adminButton(Text.of("Trigger Key-All Now", Text.ON), Text.of("Give all online players the configured Key-All reward", Text.GRAY), 150, (p, v) -> {
                runAdminCommand(p, "crates", "keyall");
                openCrates(p);
            }),
            Dialogs.adminButton(Text.of("Crates Config", Text.WHITE), Text.of("Edit Key-All interval, crate, and amount", Text.GRAY), 150,
                (p, v) -> openConfigGroup(p, "Crates"))
        );

        ActionButton back = Dialogs.adminButton(Text.of("Back", Text.OFF), null, 150, (p, v) -> openHub(p));
        Dialogs.show(admin, Dialogs.multiAction(
            Component.text("Crates & Keys"),
            List.of(Dialogs.text(Text.of(targetLine + "\nPlaced crates: " + crates.blockCount() + " | " + keyAllLine, Text.GRAY))),
            inputs,
            buttons,
            back,
            2
        ));
    }

    private static List<Dialogs.Choice> crateChoices() {
        return CrateType.all().stream().map(crate -> new Dialogs.Choice(crate.id, Component.text(crate.label, crate.color))).toList();
    }

    private static void applyConfig(Player admin, String path, String raw, List<String> errors) {
        var opt = ConfigOptions.find(path);
        if (opt.isEmpty()) return;
        try {
            Object parsed = opt.get().parse(raw);
            var config = SMPCore.get().getConfig();
            String before = opt.get().value(config);
            // The dialogs send all their fields. Only what is new gets announced
            if (!before.equals(raw.trim())) AdminActionEvent.call(admin, "config", null, path + ": " + raw.trim());
            config.set(path, parsed);
        } catch (IllegalArgumentException e) {
            errors.add(opt.get().label() + ": " + e.getMessage());
        }
    }

    private static void runAdminCommand(Player admin, String... args) {
        var cmd = SMPCore.get().getCommand("smp");
        if (cmd != null && admin.hasPermission(Access.ALL)) cmd.execute(admin, "smp", args);
    }

    private static long hourlyValueCents(Map<Material, Double> itemsPerHour) {
        var catalog = SMPCore.get().catalog();
        double cents = 0;
        for (var e : itemsPerHour.entrySet()) {
            long unit = catalog.price(new ItemStack(e.getKey()));
            if (unit > 0) cents += unit * e.getValue();
        }
        return Math.round(cents);
    }

    private static String fmtRate(double value) {
        return value >= 1000 ? Money.number(Math.round(value)) : String.format(Locale.US, "%.1f", value);
    }

    private static String stripDouble(double value) {
        return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
