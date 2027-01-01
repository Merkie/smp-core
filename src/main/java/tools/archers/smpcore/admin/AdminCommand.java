package tools.archers.smpcore.admin;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.amethyst.AmethystItems;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.crates.CrateType;
import tools.archers.smpcore.cupid.CupidSet;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.economy.Shards;
import tools.archers.smpcore.spawners.SpawnerLoot;
import tools.archers.smpcore.spawners.SpawnerType;
import tools.archers.smpcore.spawners.Spawners;

/** /smp: server setup and admin tools. Most of it takes smpcore.admin, and some only a part of it: see {@link Access}. */
public final class AdminCommand implements TabExecutor {
    private static final List<String> SUBCOMMANDS = List.of("panel", "setup", "config", "player", "settings", "progress", "home", "team", "auction", "order", "setworth", "plus", "shards", "spawner", "spawners", "amethyst", "cupid", "keys", "crates", "reload", "help");

    private final SMPCore plugin;

    public AdminCommand(SMPCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        String sub = args.length == 0 ? "" : subcommand(args[0]);
        // The help is for everybody who may use anything here. It lists only that
        if (SUBCOMMANDS.contains(sub) && !sub.equals("help") && !sender.hasPermission(Access.of(sub))) {
            sender.sendMessage(Text.error("You don't have permission to do that."));
            return true;
        }
        try {
            switch (sub) {
                case "panel" -> {
                    if (sender instanceof Player player) AdminDialogs.openHub(player);
                    else sender.sendMessage(Text.error("Run /smp panel in game."));
                }
                case "setup" -> {
                    if (sender instanceof Player player) {
                        if (plugin.useDialogs()) AdminDialogs.openSetup(player);
                        else SetupMenu.start(player);
                    } else sender.sendMessage(Text.error("Run /smp setup in game."));
                }
                case "setworth" -> setWorth(sender, args);
                case "plus" -> plus(sender, args);
                case "shards" -> shards(sender, args);
                case "spawner" -> spawner(sender, args);
                case "spawners" -> spawners(sender, args);
                case "amethyst" -> amethyst(sender, args);
                case "cupid" -> cupid(sender, args);
                case "keys" -> keys(sender, args);
                case "crates" -> crates(sender, args);
                case "config" -> config(sender, args);
                case "player", "settings", "progress", "home", "team", "auction", "order" -> manage(sender, args);
                case "reload" -> {
                    reload(sender);
                    sender.sendMessage(Text.of("SMPCore reloaded: " + plugin.catalog().entries().size() + " prices.", Text.MONEY));
                }
                case "" -> {
                    if (usesDialogs(sender)) AdminDialogs.openHub((Player) sender);
                    else printHelp(sender);
                }
                default -> printHelp(sender);
            }
        } catch (IllegalArgumentException | ArithmeticException e) {
            sender.sendMessage(Text.error(e.getMessage() == null ? "That value is too large." : e.getMessage()));
        }
        return true;
    }

    /** The subcommand, also under this server's names: /smp stars is /smp shards, /smp cloud is /smp amethyst. */
    private static String subcommand(String typed) {
        String sub = typed.toLowerCase(Locale.ROOT);
        if (SUBCOMMANDS.contains(sub)) return sub;
        return sub.equals(Names.get().command()) ? "shards" : sub.equals(Names.get().amethystCommand()) ? "amethyst" : sub;
    }

    /** The dialogs do everything, so they need all of smpcore.admin. */
    private boolean usesDialogs(CommandSender sender) {
        return sender instanceof Player && sender.hasPermission(Access.ALL) && plugin.useDialogs();
    }

    static void reload(CommandSender sender) {
        AdminActionEvent.call(sender, "reload", null, "All files");
        SMPCore.get().reload();
    }

    private void printHelp(CommandSender sender) {
        sender.sendMessage(Text.of("SMPCore admin commands:", Text.accent()));
        for (String line : List.of(
            "/smp panel - native Dialog admin dashboard",
            "/smp setup - name, colors, random teleport, AFK area",
            "/smp config [list|get|set] [key] [value] - all configuration options",
            "/smp player [player] - player controls",
            "/smp settings (player) (setting) on|off - change a player setting",
            "/smp progress (player) (category) (amount) - set sell progress",
            "/smp home list|goto|delete (player) [slot] - inspect, visit or remove homes",
            "/smp team list|info|kick|transfer|rename|disband|delhome [team] [player or new name]",
            "/smp auction list|close|remove [id] - return listings to their owner, or delete them with the item",
            "/smp order list|close [id] - refund unfilled orders",
            "/smp setworth (item|hand) (price) [category] - set a sell price",
            "/smp plus give (player) [days] - give the + rank for good, or add days to it",
            "/smp plus remove (player) - take the + rank",
            "/smp plus list - everyone with the + rank",
            "/smp " + Names.get().command() + " give|take|set (player) (amount)",
            "/smp spawner (player) (mob or block) [amount] [rate] - give shop spawners (e.g. 10x)",
            "/smp spawners [info|count|rate|reset|bench|setrate] - spawner tools & BagelSMP benchmark",
            "/smp " + Names.get().amethystCommand() + " [player] [item] [amount] [hours] - give " + Names.get().amethyst() + " tools/items",
            "/smp cupid [player] [set|helmet|chestplate|leggings|boots] - give the Cupid Set",
            "/smp keys give|take|set (player) (crate) (amount) - manage crate key balances",
            "/smp crates [set|remove|setwarp|keyall] - place crate chests, warp, and Key-All",
            "/smp crates rename (old id) (crate) - turn all keys of one crate into keys of another",
            "/smp reload - re-read config.yml, prices.yml, crates.yml, shop.yml and spawners.yml")) {
            if (sender.hasPermission(Access.of(subcommand(line.split(" ")[1])))) sender.sendMessage(Text.of(line, Text.GRAY));
        }
    }

    private void config(CommandSender sender, String[] args) {
        if (args.length < 2 && sender instanceof Player player && plugin.useDialogs()) {
            AdminDialogs.openConfigGroups(player);
            return;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            for (var option : ConfigOptions.ALL) sender.sendMessage(Text.of(option.path() + ": " + option.value(plugin.getConfig()), Text.GRAY));
            return;
        }
        if (args.length < 3) throw new IllegalArgumentException("Usage: /smp config get|set (key) [value]");
        var option = ConfigOptions.find(args[2]).orElseThrow(() -> new IllegalArgumentException("Unknown setting. Use /smp config list."));
        if (args[1].equalsIgnoreCase("get")) {
            sender.sendMessage(Text.of(option.path() + ": " + option.value(plugin.getConfig()), Text.GRAY));
            return;
        }
        if (!args[1].equalsIgnoreCase("set") || args.length < 4) throw new IllegalArgumentException("Usage: /smp config set (key) (value)");
        Object value = option.parse(String.join(" ", java.util.Arrays.copyOfRange(args, 3, args.length)));
        AdminActionEvent.call(sender, "config", null, option.path() + ": " + String.join(" ", java.util.Arrays.copyOfRange(args, 3, args.length)));
        plugin.getConfig().set(option.path(), value);
        plugin.saveConfig();
        plugin.applyConfiguration();
        sender.sendMessage(Text.of(option.path() + " is now " + option.value(plugin.getConfig()) + ".", Text.GRAY));
    }

    private Accounts.Account target(String name) {
        return plugin.accounts().find(name).orElseThrow(() -> new IllegalArgumentException("This user does not exist."));
    }

    private void spawners(CommandSender sender, String[] args) {
        if (args.length < 2 && sender instanceof Player player && plugin.useDialogs()) {
            AdminDialogs.openSpawners(player);
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "info";
        if (action.equals("bench")) {
            benchSpawners(sender, args);
            return;
        }
        if (action.equals("setrate")) {
            setSpawnerDropRate(sender, args);
            return;
        }
        boolean setCount = action.equals("count");
        boolean setRate = action.equals("rate");
        boolean reset = action.equals("reset");
        if (!setCount && !setRate && !reset && !action.equals("info") || (setCount || setRate) && args.length < 3) {
            throw new IllegalArgumentException("Usage: /smp spawners info|count|rate|reset|bench|setrate ...");
        }
        int at = (setCount || setRate) ? 3 : 2;
        org.bukkit.block.Block block;
        if (args.length == at + 4) {
            var world = Bukkit.getWorld(args[at]);
            if (world == null) throw new IllegalArgumentException("That world is unavailable.");
            int x = Integer.parseInt(args[at + 1]), y = Integer.parseInt(args[at + 2]), z = Integer.parseInt(args[at + 3]);
            if (y < world.getMinHeight() || y >= world.getMaxHeight() || Math.abs((long) x) > 30_000_000 || Math.abs((long) z) > 30_000_000) throw new IllegalArgumentException("Those coordinates are invalid.");
            block = world.getBlockAt(x, y, z);
        } else if (args.length <= at && sender instanceof Player player) block = player.getTargetBlockExact(6);
        else throw new IllegalArgumentException("Look at a shop spawner in game, or specify world x y z.");
        var spawner = plugin.spawners().at(block).orElseThrow(() -> new IllegalArgumentException("That block is not a shop spawner."));
        if (setCount || setRate) AdminActionEvent.call(sender, "spawner", null, spawner.type().displayName() + " at " + place(block) + ": " + action + " " + args[2]);
        if (setCount) plugin.spawners().setCount(block, Math.toIntExact(Money.count(args[2])));
        if (setRate) plugin.spawners().setRate(block, Spawners.parseRate(args[2]));
        if (reset) spawner.resetStats();

        var cfg = plugin.getConfig();
        String profile = cfg.getString("spawners.loot-profile", "bagel");
        long cycleSec = cfg.getLong("spawners.seconds-per-cycle", 25);
        int mobsPerCycle = cfg.getInt("spawners.mobs-per-cycle", 2);
        var expected = SpawnerLoot.expectedPerHour(profile, spawner.type(), spawner.count(), spawner.rate(), cycleSec, mobsPerCycle);
        var baseline = SpawnerLoot.bagelBaselinePerHour(spawner.type(), spawner.count());
        var observed = spawner.observedPerHour(cycleSec);
        double expTotal = expected.values().stream().mapToDouble(Double::doubleValue).sum();
        double baseTotal = baseline.values().stream().mapToDouble(Double::doubleValue).sum();
        double obsTotal = observed.values().stream().mapToDouble(Double::doubleValue).sum();

        sender.sendMessage(Text.of(spawner.type().displayName() + ": " + spawner.count() + " spawners @ " + Spawners.formatRate(spawner.rate())
            + ", " + spawner.stored() + " stored items.", Text.GRAY));
        sender.sendMessage(Text.of("Expected: " + String.format(Locale.US, "%.1f", expTotal) + "/hr"
            + (baseline.isEmpty() ? " | Bagel 1x: unmeasured" : " | Bagel 1x: " + String.format(Locale.US, "%.1f", baseTotal) + "/hr")
            + (spawner.activeCycles() > 0 ? " | Observed: " + String.format(Locale.US, "%.1f", obsTotal) + "/hr (" + spawner.activeCycles() + " cycles)" : ""), Text.GRAY));
    }

    static String place(org.bukkit.block.Block block) {
        return block.getX() + ", " + block.getY() + ", " + block.getZ() + " in " + block.getWorld().getName();
    }

    private void benchSpawners(CommandSender sender, String[] args) {
        if (args.length < 3) throw new IllegalArgumentException("Usage: /smp spawners bench (mob or block) [stack=1] [hours=1] [rate=1x]");
        SpawnerType type = SpawnerType.parse(args[2]);
        if (type == null) throw new IllegalArgumentException("There is no mob or block called " + args[2] + ".");
        int stack = args.length > 3 ? Math.toIntExact(Money.count(args[3])) : 1;
        double hours = args.length > 4 ? Double.parseDouble(args[4]) : 1.0;
        double rate = args.length > 5 ? Spawners.parseRate(args[5]) : 1.0;
        var cfg = plugin.getConfig();
        var res = SpawnerLoot.benchmark(
            cfg.getString("spawners.loot-profile", "bagel"),
            type, stack, hours, rate,
            cfg.getLong("spawners.seconds-per-cycle", 25),
            cfg.getInt("spawners.mobs-per-cycle", 2),
            ThreadLocalRandom.current()
        );
        if (sender instanceof Player player && plugin.useDialogs()) {
            AdminDialogs.openBenchmarkResult(player, res);
            return;
        }
        sender.sendMessage(Text.of("Benchmark " + res.stack() + "x " + type.displayName() + " @ "
            + Spawners.formatRate(res.rate()) + " (" + String.format(Locale.US, "%.2f", res.hours()) + "h, " + res.cycles() + " cycles):", Text.accent()));
        for (var d : res.drops()) {
            String base = d.bagelBaselinePerHour() > 0
                ? String.format(Locale.US, " | Bagel 1x: %.1f/hr (%.2fx)", d.bagelBaselinePerHour(), d.simulatedPerHour() / d.bagelBaselinePerHour())
                : " | Bagel 1x: unmeasured";
            sender.sendMessage(Text.of("  " + Catalog.name(new ItemStack(d.item())) + ": sim " + String.format(Locale.US, "%.1f/hr", d.simulatedPerHour())
                + " (exp " + String.format(Locale.US, "%.1f/hr", d.expectedPerHour()) + ")" + base, Text.GRAY));
        }
    }

    private void setSpawnerDropRate(CommandSender sender, String[] args) {
        if (args.length != 5) throw new IllegalArgumentException("Usage: /smp spawners setrate (mob or block) (item) (perHour)");
        SpawnerType type = SpawnerType.parse(args[2]);
        if (type == null) throw new IllegalArgumentException("There is no mob or block called " + args[2] + ".");
        Material item = Material.matchMaterial(args[3]);
        if (item == null || !item.isItem()) throw new IllegalArgumentException("There is no item called " + args[3] + ".");
        double perHour = Double.parseDouble(args[4]);
        if (!Double.isFinite(perHour) || perHour < 0) throw new IllegalArgumentException("Rate must be 0 or greater.");
        AdminActionEvent.call(sender, "spawner", null, type.displayName() + ": " + Catalog.name(new ItemStack(item)) + " " + perHour + " an hour");
        File file = new File(plugin.getDataFolder(), "spawners.yml");
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            if (file.exists()) yaml.load(file);
            String path = "mobs." + type.key() + ".drops." + item.getKey().getKey();
            yaml.set(path, perHour == 0 ? null : perHour);
            yaml.save(file);
        } catch (Exception e) {
            throw new IllegalArgumentException("Cannot save spawners.yml: " + e.getMessage(), e);
        }
        plugin.reload();
        sender.sendMessage(Text.of("Set " + type.displayName() + " " + Catalog.name(new ItemStack(item))
            + " rate to " + perHour + "/spawner/hr.", Text.MONEY));
    }

    private void manage(CommandSender sender, String[] args) {
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("player")) {
            if (!(sender instanceof Player player)) throw new IllegalArgumentException("Usage in game: /smp player [player]");
            if (args.length < 2) {
                if (plugin.useDialogs()) AdminDialogs.openPlayerPicker(player);
                else throw new IllegalArgumentException("Usage in game: /smp player (player)");
                return;
            }
            if (plugin.useDialogs()) AdminDialogs.openPlayer(player, target(args[1]));
            else new PlayerAdminMenu(player, target(args[1])).open(player);
        } else if (sub.equals("settings")) {
            if (args.length != 4) throw new IllegalArgumentException("Usage: /smp settings (player) (setting) on|off");
            var account = target(args[1]);
            var setting = tools.archers.smpcore.settings.Setting.valueOf(args[2].toUpperCase(Locale.ROOT));
            if (!plugin.settings().available(setting)) throw new IllegalArgumentException("That setting is unavailable.");
            boolean enabled = switch (args[3].toLowerCase(Locale.ROOT)) {
                case "on", "true" -> true;
                case "off", "false" -> false;
                default -> throw new IllegalArgumentException("Use on or off.");
            };
            Player online = Bukkit.getPlayer(account.uuid());
            if (enabled && setting == tools.archers.smpcore.settings.Setting.TEAM_CHAT && plugin.teams().teamOf(account.uuid()) == null) throw new IllegalArgumentException("That player is not in a team.");
            if (enabled && setting.plusOnly && !(plugin.plus().granted(account.uuid()) || online != null && online.hasPermission("smpcore.plus"))) {
                throw new IllegalArgumentException("That setting requires the + rank.");
            }
            AdminActionEvent.call(sender, "setting", account, setting.label + (enabled ? " on" : " off"));
            plugin.settings().set(account.uuid(), setting, enabled);
            if (online != null) plugin.effects().apply(online, setting);
            sender.sendMessage(Text.of(account.name() + "'s " + setting.label + " is now " + (enabled ? "ON" : "OFF") + ".", Text.GRAY));
        } else if (sub.equals("progress")) {
            if (args.length != 4) throw new IllegalArgumentException("Usage: /smp progress (player) (category) (amount)");
            var account = target(args[1]);
            SellCategory category = SellCategory.parse(args[2]).orElseThrow(() -> new IllegalArgumentException("Unknown sell category."));
            long amount = Money.parse(args[3]);
            if (amount < 0) throw new IllegalArgumentException("That number is invalid.");
            AdminActionEvent.call(sender, "progress", account, category.label + ": " + Money.full(amount));
            plugin.sell().setProgress(account.uuid(), category, amount);
            sender.sendMessage(Text.of(account.name() + "'s " + category.label + " progress is now " + Money.full(amount) + ".", Text.GRAY));
        } else if (sub.equals("home")) {
            String usage = "Usage: /smp home list|goto|delete (player) [slot]";
            if (args.length < 3) throw new IllegalArgumentException(usage);
            var account = target(args[2]);
            if (args[1].equalsIgnoreCase("list")) {
                for (var home : plugin.homes().of(account.uuid())) sender.sendMessage(Text.of(home.slot() + ": " + home.title(), Text.GRAY));
                return;
            }
            if (args.length != 4) throw new IllegalArgumentException(usage);
            int slot = Math.toIntExact(Money.count(args[3]));
            if (args[1].equalsIgnoreCase("delete")) {
                plugin.admin().deleteHome(sender, account, slot);
                sender.sendMessage(Text.of("Removed home " + slot + " for " + account.name() + ".", Text.GRAY));
            } else if (args[1].equalsIgnoreCase("goto")) {
                if (!(sender instanceof Player player)) throw new IllegalArgumentException("Run /smp home goto in game.");
                plugin.admin().goHome(player, account, slot);
            } else throw new IllegalArgumentException(usage);
        } else if (sub.equals("team")) {
            team(sender, args);
        } else {
            market(sender, args, sub.equals("auction"));
        }
    }

    private void team(CommandSender sender, String[] args) {
        if (args.length < 2) throw new IllegalArgumentException("Usage: /smp team list|info|kick|transfer|rename|disband|delhome [team] [player or new name]");
        if (args[1].equalsIgnoreCase("list")) {
            for (var team : plugin.teams().all()) sender.sendMessage(Text.of(team.name() + ": " + team.size() + " members", Text.GRAY));
            return;
        }
        if (args.length < 3) throw new IllegalArgumentException("Specify a team name.");
        var team = plugin.teams().named(args[2]).orElseThrow(() -> new IllegalArgumentException("That team doesn't exist."));
        String action = args[1].toLowerCase(Locale.ROOT);
        if (List.of("kick", "transfer", "rename").contains(action) && args.length != 4) throw new IllegalArgumentException(action.equals("rename") ? "Specify a new name." : "Specify a member name.");
        switch (action) {
            case "info" -> {
                sender.sendMessage(Text.of(team.name() + ": " + String.join(", ", plugin.teams().memberNames(team)), Text.GRAY));
                return;
            }
            case "disband" -> plugin.admin().disband(sender, team);
            case "delhome" -> plugin.admin().deleteHome(sender, team);
            case "kick" -> plugin.admin().kick(sender, team, target(args[3]).uuid());
            case "transfer" -> plugin.admin().transfer(sender, team, target(args[3]).uuid());
            case "rename" -> plugin.admin().rename(sender, team, args[3]);
            default -> throw new IllegalArgumentException("Unknown team action.");
        }
        sender.sendMessage(Text.of("Updated team " + team.name() + ".", Text.GRAY));
    }

    private void market(CommandSender sender, String[] args, boolean auction) {
        String sub = auction ? "auction" : "order", action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
        if (action.equals("list")) {
            if (auction) for (var listing : plugin.auctions().active()) sender.sendMessage(Text.of("#" + listing.id() + " " + listing.sellerName() + ": " + tools.archers.smpcore.auction.AuctionHouse.describe(listing.item()), Text.GRAY));
            else for (var order : plugin.orders().open()) sender.sendMessage(Text.of("#" + order.id() + " " + plugin.accounts().name(order.owner()) + ": " + plugin.orders().name(order), Text.GRAY));
        } else if (action.equals("close") && args.length == 3) {
            long id = Money.count(args[2]);
            if (auction) plugin.admin().closeListing(sender, id);
            else plugin.admin().closeOrder(sender, id);
            sender.sendMessage(Text.of("Closed " + sub + " #" + id + ". Its owner can reclaim remaining items.", Text.GRAY));
        } else if (auction && action.equals("remove") && args.length == 3) {
            long id = Money.count(args[2]);
            plugin.admin().removeListing(sender, id);
            sender.sendMessage(Text.of("Removed auction #" + id + ". Nobody gets its item.", Text.GRAY));
        } else throw new IllegalArgumentException("Usage: /smp " + sub + (auction ? " list|close|remove [id]" : " list|close [id]"));
    }

    /** Sets an item's sell price in prices.yml and reloads it. A new item needs a category; it defaults to blocks. */
    private void setWorth(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Text.error("Usage: /smp setworth (item|hand) (price) [category]"));
            return;
        }
        String key = itemKey(sender, args[1]);
        if (key == null) return;
        long price = Money.parse(args[2]);
        if (price < 0) {
            sender.sendMessage(Text.error("That number is invalid."));
            return;
        }
        Optional<SellCategory> category = args.length > 3 ? SellCategory.parse(args[3]) : Optional.empty();
        if (args.length > 3 && category.isEmpty()) {
            sender.sendMessage(Text.error("Categories: " + String.join(", ", categoryNames())));
            return;
        }
        AdminActionEvent.call(sender, "worth", null, key + ": " + Money.full(price));
        File file = new File(plugin.getDataFolder(), "prices.yml");
        YamlConfiguration prices = new YamlConfiguration();
        try { prices.load(file); }
        catch (IOException | org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IllegalArgumentException("Cannot read prices.yml: " + e.getMessage(), e);
        }
        Optional<Catalog.Entry> existing = plugin.catalog().entry(key);
        BigDecimal dollars = BigDecimal.valueOf(price, 2).stripTrailingZeros();
        prices.set(key + ".price", dollars.toPlainString());
        if (category.isPresent() || existing.isEmpty()) prices.set(key + ".category", category.map(SellCategory::id).orElse("blocks"));
        if (existing.isEmpty()) {
            Material material = Material.matchMaterial(key);
            prices.set(key + ".group", material != null ? plugin.catalog().group(new ItemStack(material)).name().toLowerCase(Locale.ROOT) : "utilities");
        }
        try {
            prices.save(file);
        } catch (IOException e) {
            sender.sendMessage(Text.error("Couldn't save prices.yml: " + e.getMessage()));
            return;
        }
        plugin.reload();
        String name = plugin.catalog().entry(key).map(Catalog.Entry::name).orElse(key);
        sender.sendMessage(price == 0
            ? Text.of("1 " + name, Text.NAME, " now sells for nothing.", Text.GRAY)
            : Text.of("1 " + name, Text.NAME, " is now worth ", Text.GRAY, Money.brief(price), Text.MONEY, ".", Text.GRAY));
    }

    /** prices.yml key for "hand", an item name ("Diamond"), an id ("diamond") or a full key ("enchanted_book[sharpness=5]"). */
    private String itemKey(CommandSender sender, String typed) {
        if (typed.equalsIgnoreCase("hand")) {
            if (!(sender instanceof Player player) || player.getInventory().getItemInMainHand().isEmpty()) {
                sender.sendMessage(Text.error("Hold the item you want to price."));
                return null;
            }
            return Catalog.key(player.getInventory().getItemInMainHand());
        }
        Optional<Catalog.Entry> entry = plugin.catalog().find(typed.replace('_', ' '));
        if (entry.isPresent()) return entry.get().key();
        String key = typed.toLowerCase(Locale.ROOT).replace("minecraft:", "");
        if (plugin.catalog().entry(key).isPresent()) return key;
        Material material = Material.matchMaterial(key);
        if (material == null || !material.isItem() || material.isAir()) {
            sender.sendMessage(Text.error("There is no item called " + typed + "."));
            return null;
        }
        return Catalog.key(new ItemStack(material));
    }

    private void plus(CommandSender sender, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        String rank = plugin.brand().plainPlus();
        if (action.equals("list")) {
            List<String> names = plugin.plus().names();
            sender.sendMessage(Text.of(rank + " players (" + names.size() + "): ", Text.GRAY, names.isEmpty() ? "none" : String.join(", ", names), Text.NAME));
            return;
        }
        if (args.length < 3 || !List.of("give", "remove").contains(action)) {
            sender.sendMessage(Text.error("Usage: /smp plus give (player) [days], /smp plus remove (player) or /smp plus list"));
            return;
        }
        Accounts.Account who = target(args[2]);
        if (action.equals("give")) {
            long days = args.length > 3 ? Money.count(args[3]) : 0;
            if (args.length > 3 && (days < 1 || days > 36_500)) throw new IllegalArgumentException("Use 1 to 36500 days, or none to give it for good.");
            String length = plugin.admin().plus(sender, who, days == 0 ? null : Duration.ofDays(days));
            sender.sendMessage(Text.of("Gave ", Text.GRAY, who.name(), Text.NAME, " ", Text.GRAY).append(plugin.brand().plus()).append(Text.of(length + ".", Text.GRAY)));
        } else {
            plugin.admin().endPlus(sender, who);
            sender.sendMessage(Text.of("Took ", Text.GRAY).append(plugin.brand().plus()).append(Text.of(" from ", Text.GRAY, who.name(), Text.NAME, ".", Text.GRAY)));
        }
    }

    /** Gives shop spawners, which make loot instead of mobs, like the Shard Shop's. Optional 4th arg sets a custom rate multiplier (e.g. 10x). */
    private void spawner(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Text.error("Usage: /smp spawner (player) (mob or block) [amount] [rate]"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        SpawnerType type = SpawnerType.parse(args[2]);
        long amount = args.length > 3 ? Money.count(args[3]) : 1; // "1k" works
        double rate = args.length > 4 ? Spawners.parseRate(args[4]) : 1.0;
        if (target == null) {
            sender.sendMessage(Text.error("This user is offline or does not exist."));
        } else if (type == null) {
            sender.sendMessage(Text.error("There is no mob or block called " + args[2] + "."));
        } else if (amount < 1) {
            sender.sendMessage(Text.error("That number is invalid."));
        } else {
            // Only what fits in their inventory, rather than thousands of items on the ground
            ItemStack item = plugin.shop().spawner(type, rate);
            long given = Math.min(amount, Items.room(target, item));
            if (given > 0) announceItem(sender, target, given, item);
            for (long left = given; left > 0; left -= item.getMaxStackSize()) target.getInventory().addItem(item.asQuantity((int) Math.min(left, item.getMaxStackSize())));
            String rateSuffix = Math.abs(rate - 1.0) >= 1e-6 ? " @ " + Spawners.formatRate(rate) : "";
            sender.sendMessage(Text.of("Gave ", Text.GRAY, target.getName(), Text.NAME, " " + given + " ", Text.GRAY).append(item.effectiveName()).append(Text.of(rateSuffix + ".", Text.GRAY)));
            if (given < amount) sender.sendMessage(Text.error((amount - given) + " didn't fit in their inventory."));
        }
    }

    private void shards(CommandSender sender, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (args.length < 4 || !List.of("give", "take", "set").contains(action)) {
            sender.sendMessage(Text.error("Usage: /smp " + Names.get().command() + " give|take|set (player) (amount)"));
            return;
        }
        Accounts.Account who = target(args[2]);
        plugin.admin().shards(sender, who, AdminActions.Op.parse(action), Money.count(args[3])); // "10k" works
        sender.sendMessage(Text.of(who.name(), Text.NAME, " now has ", Text.GRAY, Shards.format(plugin.shards().balance(who.uuid())), Names.get().shardColor(), ".", Text.GRAY));
    }

    private static void announceItem(CommandSender sender, Player target, long count, ItemStack item) {
        AdminActionEvent.call(sender, "item", new Accounts.Account(target.getUniqueId(), target.getName()), "+" + count + " " + Text.plain(item.effectiveName()));
    }

    private void cupid(CommandSender sender, String[] args) {
        if (args.length < 2 && !(sender instanceof Player)) throw new IllegalArgumentException("Usage: /smp cupid (player) [set|helmet|chestplate|leggings|boots]");
        Player target = args.length < 2 ? (Player) sender : Bukkit.getPlayerExact(args[1]);
        if (target == null) throw new IllegalArgumentException("This user is offline or does not exist.");
        String which = args.length < 3 ? "set" : args[2].toLowerCase(Locale.ROOT);
        if (!CupidSet.names().contains(which)) throw new IllegalArgumentException("Use set, helmet, chestplate, leggings or boots.");
        for (CupidSet.Piece piece : CupidSet.Piece.values()) {
            if (!which.equals("set") && !which.equals(piece.id)) continue;
            ItemStack item = CupidSet.create(piece);
            announceItem(sender, target, 1, item);
            Items.give(target, item);
        }
        sender.sendMessage(Text.of("Gave ", Text.GRAY, target.getName(), Text.NAME, " the ", Text.GRAY, "Cupid " + Text.titleCase(which), CupidSet.COLOR, ".", Text.GRAY));
    }

    private void amethyst(CommandSender sender, String[] args) {
        if (args.length < 2 && usesDialogs(sender)) {
            AdminDialogs.openAmethyst((Player) sender, sender.getName());
            return;
        }
        if (args.length < 3) throw new IllegalArgumentException("Usage: /smp " + Names.get().amethystCommand() + " (player) (item) [amount=1] [hours]");
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) throw new IllegalArgumentException("This user is offline or does not exist.");
        AmethystItems.Type type = AmethystItems.Type.parse(args[2])
            .orElseThrow(() -> new IllegalArgumentException("Unknown " + Names.get().amethyst() + " item. Options: " + String.join(", ", amethystIds())));
        int amount = args.length > 3 ? Math.toIntExact(Money.count(args[3])) : 1;
        if (amount < 1 || amount > 64) throw new IllegalArgumentException("Use an amount from 1 to 64.");
        Long hours = args.length > 4 ? Money.count(args[4]) : null;
        if (hours != null && hours < 0) throw new IllegalArgumentException("Hours must be 0 or greater.");
        announceItem(sender, target, amount, AmethystItems.create(type, hours));
        for (int i = 0; i < amount; i++) Items.give(target, AmethystItems.create(type, hours));
        sender.sendMessage(Text.of("Gave ", Text.GRAY, target.getName(), Text.NAME, " " + amount + "x ", Text.GRAY, type.label(), AmethystItems.color(), ".", Text.GRAY));
    }

    private void keys(CommandSender sender, String[] args) {
        if (args.length < 2 && usesDialogs(sender)) {
            AdminDialogs.openCrates((Player) sender);
            return;
        }
        if (args.length < 5) throw new IllegalArgumentException("Usage: /smp keys give|take|set (player) (" + String.join("|", CrateType.ids()) + ") (amount)");
        AdminActions.Op op = AdminActions.Op.parse(args[1]);
        Accounts.Account account = target(args[2]);
        CrateType crate = CrateType.named(args[3]);
        var change = plugin.admin().keys(sender, account, crate, op, Money.count(args[4]));
        sender.sendMessage(Text.of(account.name(), Text.NAME, " now has ", Text.GRAY, change.after() + " " + crate.keyName() + "s", crate.color, ".", Text.GRAY));
    }

    private void crates(CommandSender sender, String[] args) {
        if (args.length < 2 && sender instanceof Player player && plugin.useDialogs()) {
            AdminDialogs.openCrates(player);
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (action) {
            case "set" -> {
                if (!(sender instanceof Player player) || args.length < 3) throw new IllegalArgumentException("Usage in game: /smp crates set (" + String.join("|", CrateType.ids()) + ")");
                CrateType crate = CrateType.named(args[2]);
                var block = player.getTargetBlockExact(6);
                if (block == null || block.getType().isAir()) throw new IllegalArgumentException("Look at a chest or block within 6 blocks.");
                AdminActionEvent.call(sender, "crate", null, crate.crateName() + " at " + place(block));
                plugin.crates().setBlock(block, crate);
                sender.sendMessage(Text.of("Bound block to ", Text.GRAY, crate.crateName(), crate.color, ".", Text.GRAY));
            }
            case "remove" -> {
                if (!(sender instanceof Player player)) throw new IllegalArgumentException("Run /smp crates remove in game.");
                var block = player.getTargetBlockExact(6);
                if (!plugin.crates().isCrate(block)) throw new IllegalArgumentException("That block is not a crate.");
                AdminActionEvent.call(sender, "crate", null, "Removed the one at " + place(block));
                plugin.crates().removeBlock(block);
                sender.sendMessage(Text.of("Removed crate binding from that block.", Text.GRAY));
            }
            case "setwarp" -> {
                if (!(sender instanceof Player player)) throw new IllegalArgumentException("Run /smp crates setwarp in game.");
                AdminActionEvent.call(sender, "crate", null, "/crates goes to " + place(player.getLocation().getBlock()));
                plugin.crates().setWarp(player.getLocation());
                sender.sendMessage(Text.of("Set /crates warp to your current location.", Text.MONEY));
            }
            case "keyall" -> {
                AdminActionEvent.call(sender, "keys.all", null, "Key-All now");
                int count = plugin.crates().triggerKeyAll();
                sender.sendMessage(Text.of("Triggered Key-All for " + count + " online player(s).", Text.MONEY));
            }
            case "rename" -> {
                if (args.length != 4) throw new IllegalArgumentException("Usage: /smp crates rename (old id) (crate)");
                String from = args[2].toLowerCase(Locale.ROOT);
                CrateType to = CrateType.named(args[3]);
                AdminActionEvent.call(sender, "crate", null, "All " + from + " keys become " + to.id + " keys");
                int players = plugin.crates().rename(from, to);
                plugin.crates().spawnHolograms();
                sender.sendMessage(Text.of("The " + from + " keys of " + players + (players == 1 ? " player are now " : " players are now ") + to.id + " keys.", Text.MONEY));
            }
            default -> throw new IllegalArgumentException("Usage: /smp crates set|remove|setwarp|keyall|rename");
        }
    }

    private static List<String> amethystIds() {
        return java.util.Arrays.stream(AmethystItems.Type.values()).map(t -> t.id).toList();
    }

    private static List<String> categoryNames() {
        List<String> names = new ArrayList<>();
        for (SellCategory category : SellCategory.values()) names.add(category.shortName());
        return names;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        String sub = args.length > 1 ? subcommand(args[0]) : "";
        if (!sender.hasPermission(Access.of(sub)) && !sub.isEmpty()) return List.of();
        List<String> options = switch (args.length) {
            case 1 -> SUBCOMMANDS.stream().filter(s -> sender.hasPermission(Access.of(s))).map(s -> s.equals("shards") ? Names.get().command() : s.equals("amethyst") ? Names.get().amethystCommand() : s).toList();
            case 2 -> switch (sub) {
                case "config" -> List.of("list", "get", "set");
                case "player", "settings", "progress" -> plugin.accounts().names();
                case "home" -> List.of("list", "goto", "delete");
                case "team" -> List.of("list", "info", "kick", "transfer", "rename", "disband", "delhome");
                case "auction" -> List.of("list", "close", "remove");
                case "order" -> List.of("list", "close");
                case "spawners" -> List.of("info", "count", "rate", "reset", "bench", "setrate");
                case "amethyst", "cupid" -> null;
                case "keys" -> List.of("give", "take", "set");
                case "crates" -> List.of("set", "remove", "setwarp", "keyall", "rename");
                case "setworth" -> {
                    List<String> items = new ArrayList<>(List.of("hand"));
                    plugin.catalog().entries().forEach(e -> items.add(e.key()));
                    yield items;
                }
                case "plus" -> List.of("give", "remove", "list");
                case "shards" -> List.of("give", "take", "set");
                case "spawner" -> null;
                default -> List.of();
            };
            case 3 -> sub.equals("config") ? ConfigOptions.ALL.stream().map(ConfigOptions.Option::path).toList()
                : sub.equals("settings") ? java.util.Arrays.stream(tools.archers.smpcore.settings.Setting.values()).filter(plugin.settings()::available).map(tools.archers.smpcore.settings.Setting::id).toList()
                : sub.equals("progress") ? categoryNames()
                : sub.equals("team") ? plugin.teams().all().stream().map(tools.archers.smpcore.teams.Team::name).toList()
                : sub.equals("home") ? plugin.accounts().names()
                : sub.equals("plus") || sub.equals("shards") ? plugin.accounts().names()
                : sub.equals("spawner") ? Stream.concat(SpawnerLoot.knownTypes().stream().filter(SpawnerType::isBlock).map(SpawnerType::key),
                    Registry.ENTITY_TYPE.stream().filter(t -> t.isAlive() && t.isSpawnable()).map(t -> t.getKey().getKey())).toList()
                : sub.equals("spawners") && args.length == 3 && (args[1].equalsIgnoreCase("bench") || args[1].equalsIgnoreCase("setrate"))
                    ? SpawnerLoot.knownTypes().stream().map(SpawnerType::key).toList()
                : sub.equals("amethyst") ? amethystIds()
                : sub.equals("cupid") ? CupidSet.names()
                : sub.equals("keys") ? plugin.accounts().names()
                : sub.equals("crates") && args[1].equalsIgnoreCase("set") ? CrateType.ids()
                : List.of();
            case 4 -> sub.equals("setworth") ? categoryNames() : sub.equals("settings") ? List.of("on", "off") : sub.equals("team") && !args[1].equalsIgnoreCase("rename") ? plugin.accounts().names()
                : sub.equals("spawner") ? List.of("1", "16", "64")
                : sub.equals("keys") || sub.equals("crates") && args[1].equalsIgnoreCase("rename") ? CrateType.ids()
                : sub.equals("plus") && args[1].equalsIgnoreCase("give") ? List.of("1", "7", "30")
                : List.of();
            case 5 -> sub.equals("spawner") ? List.of("1x", "5x", "10x", "50x", "100x")
                : sub.equals("keys") ? List.of("1", "5", "10", "64")
                : List.of();
            default -> List.of();
        };
        if (options == null) return null;
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(last)).limit(100).toList();
    }
}
