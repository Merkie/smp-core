package tools.archers.smpcore.admin;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.economy.Shards;

/** /smp: server setup and admin tools (smpcore.admin). */
public final class AdminCommand implements TabExecutor {
    private static final List<String> SUBCOMMANDS = List.of("setup", "config", "player", "settings", "progress", "home", "team", "auction", "order", "setworth", "plus", "shards", "spawner", "spawners", "reload");

    private final SMPCore plugin;

    public AdminCommand(SMPCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        if (!sender.hasPermission("smpcore.admin")) {
            sender.sendMessage(Text.error("You don't have permission to do that."));
            return true;
        }
        try {
            String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "setup" -> {
                    if (sender instanceof Player player) SetupMenu.start(player);
                    else sender.sendMessage(Text.error("Run /smp setup in game."));
                }
                case "setworth" -> setWorth(sender, args);
                case "plus" -> plus(sender, args);
                case "shards" -> shards(sender, args);
                case "spawner" -> spawner(sender, args);
                case "spawners" -> spawners(sender, args);
                case "config" -> config(sender, args);
                case "player", "settings", "progress", "home", "team", "auction", "order" -> manage(sender, args);
                case "reload" -> {
                    plugin.reload();
                    sender.sendMessage(Text.of("SMPCore reloaded: " + plugin.catalog().entries().size() + " prices.", Text.MONEY));
                }
                default -> {
                    sender.sendMessage(Text.of("SMPCore admin commands:", Text.accent()));
                    for (String line : List.of(
                        "/smp setup - name, colors, random teleport, AFK area",
                        "/smp config [list|get|set] [key] [value] - all configuration options",
                        "/smp player (player) - player controls in a menu",
                        "/smp settings (player) (setting) on|off - change a player setting",
                        "/smp progress (player) (category) (amount) - set sell progress",
                        "/smp home list|delete (player) [slot] - inspect or remove homes",
                        "/smp team list|info|kick|transfer|disband|delhome [team] [player]",
                        "/smp auction list|close [id] - return listings to their owner",
                        "/smp order list|close [id] - refund unfilled orders",
                        "/smp setworth (item|hand) (price) [category] - set a sell price",
                        "/smp plus give|remove (player) - give or take the + rank",
                        "/smp plus list - everyone with the + rank",
                        "/smp shards give|take|set (player) (amount)",
                        "/smp spawner (player) (mob) [amount] - give shop spawners",
                        "/smp spawners info|count [amount] [world x y z] - inspect or edit a stack",
                        "/smp reload - re-read config.yml, prices.yml and shop.yml")) {
                        sender.sendMessage(Text.of(line, Text.GRAY));
                    }
                }
            }
        } catch (IllegalArgumentException | ArithmeticException e) {
            sender.sendMessage(Text.error(e.getMessage() == null ? "That value is too large." : e.getMessage()));
        }
        return true;
    }

    private void config(CommandSender sender, String[] args) {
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
        plugin.getConfig().set(option.path(), value);
        plugin.saveConfig();
        plugin.applyConfiguration();
        sender.sendMessage(Text.of(option.path() + " is now " + option.value(plugin.getConfig()) + ".", Text.GRAY));
    }

    private Accounts.Account target(String name) {
        return plugin.accounts().find(name).orElseThrow(() -> new IllegalArgumentException("This user does not exist."));
    }

    private void spawners(CommandSender sender, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "info";
        boolean set = action.equals("count");
        if (!set && !action.equals("info") || set && args.length < 3) throw new IllegalArgumentException("Usage: /smp spawners info|count [amount] [world x y z]");
        int at = set ? 3 : 2;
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
        if (set) plugin.spawners().setCount(block, Math.toIntExact(Money.count(args[2])));
        sender.sendMessage(Text.of(spawner.mobName() + ": " + spawner.count() + " spawners, " + spawner.stored() + " stored items.", Text.GRAY));
    }

    private void manage(CommandSender sender, String[] args) {
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("player")) {
            if (!(sender instanceof Player player) || args.length < 2) throw new IllegalArgumentException("Usage in game: /smp player (player)");
            new PlayerAdminMenu(player, target(args[1])).open(player);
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
            plugin.settings().set(account.uuid(), setting, enabled);
            if (online != null) plugin.effects().apply(online, setting);
            sender.sendMessage(Text.of(account.name() + "'s " + setting.label + " is now " + (enabled ? "ON" : "OFF") + ".", Text.GRAY));
        } else if (sub.equals("progress")) {
            if (args.length != 4) throw new IllegalArgumentException("Usage: /smp progress (player) (category) (amount)");
            var account = target(args[1]);
            SellCategory category = SellCategory.parse(args[2]).orElseThrow(() -> new IllegalArgumentException("Unknown sell category."));
            long amount = Money.parse(args[3]);
            if (amount < 0) throw new IllegalArgumentException("That number is invalid.");
            plugin.sell().setProgress(account.uuid(), category, amount);
            sender.sendMessage(Text.of(account.name() + "'s " + category.label + " progress is now " + Money.full(amount) + ".", Text.GRAY));
        } else if (sub.equals("home")) {
            if (args.length < 3) throw new IllegalArgumentException("Usage: /smp home list|delete (player) [slot]");
            var account = target(args[2]);
            if (args[1].equalsIgnoreCase("list")) {
                for (var home : plugin.homes().of(account.uuid())) sender.sendMessage(Text.of(home.slot() + ": " + home.title(), Text.GRAY));
            } else if (args[1].equalsIgnoreCase("delete") && args.length == 4) {
                int slot = Math.toIntExact(Money.count(args[3]));
                var home = plugin.homes().get(account.uuid(), slot).orElseThrow(() -> new IllegalArgumentException("That home doesn't exist."));
                plugin.homes().delete(home);
                sender.sendMessage(Text.of("Removed home " + slot + " for " + account.name() + ".", Text.GRAY));
            } else throw new IllegalArgumentException("Usage: /smp home list|delete (player) [slot]");
        } else if (sub.equals("team")) {
            if (args.length < 2) throw new IllegalArgumentException("Usage: /smp team list|info|kick|transfer|disband|delhome [team] [player]");
            if (args[1].equalsIgnoreCase("list")) {
                for (var team : plugin.teams().all()) sender.sendMessage(Text.of(team.name() + ": " + team.size() + " members", Text.GRAY));
                return;
            }
            if (args.length < 3) throw new IllegalArgumentException("Specify a team name.");
            var team = plugin.teams().named(args[2]).orElseThrow(() -> new IllegalArgumentException("That team doesn't exist."));
            switch (args[1].toLowerCase(Locale.ROOT)) {
                case "info" -> sender.sendMessage(Text.of(team.name() + ": " + String.join(", ", plugin.teams().memberNames(team)), Text.GRAY));
                case "disband" -> plugin.teams().disband(team);
                case "delhome" -> plugin.teams().homes().delete(team);
                case "kick", "transfer" -> {
                    if (args.length != 4) throw new IllegalArgumentException("Specify a member name.");
                    UUID member = target(args[3]).uuid();
                    if (args[1].equalsIgnoreCase("kick")) plugin.teams().kick(team, member);
                    else plugin.teams().transfer(team, member);
                }
                default -> throw new IllegalArgumentException("Unknown team action.");
            }
            if (!args[1].equalsIgnoreCase("info")) sender.sendMessage(Text.of("Updated team " + team.name() + ".", Text.GRAY));
        } else {
            boolean auction = sub.equals("auction");
            String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
            if (action.equals("list")) {
                if (auction) for (var listing : plugin.auctions().active()) sender.sendMessage(Text.of("#" + listing.id() + " " + listing.sellerName() + ": " + tools.archers.smpcore.auction.AuctionHouse.describe(listing.item()), Text.GRAY));
                else for (var order : plugin.orders().open()) sender.sendMessage(Text.of("#" + order.id() + " " + plugin.accounts().name(order.owner()) + ": " + plugin.orders().name(order), Text.GRAY));
            } else if (action.equals("close") && args.length == 3) {
                long id = Money.count(args[2]);
                if (auction) {
                    if (!plugin.auctions().expire(id)) throw new IllegalArgumentException("That active listing doesn't exist.");
                } else {
                    var order = plugin.orders().get(id).filter(tools.archers.smpcore.orders.Order::open).orElseThrow(() -> new IllegalArgumentException("That open order doesn't exist."));
                    plugin.orders().cancel(order);
                }
                sender.sendMessage(Text.of("Closed " + sub + " #" + id + ". Its owner can reclaim remaining items.", Text.GRAY));
            } else throw new IllegalArgumentException("Usage: /smp " + sub + " list|close [id]");
        }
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
            sender.sendMessage(Text.error("Usage: /smp plus give|remove (player) or /smp plus list"));
            return;
        }
        Optional<Accounts.Account> target = plugin.accounts().find(args[2]);
        if (target.isEmpty()) {
            sender.sendMessage(Text.error("This user does not exist."));
            return;
        }
        UUID uuid = target.get().uuid();
        String name = target.get().name();
        if (action.equals("give")) {
            if (!plugin.plus().grant(uuid)) {
                sender.sendMessage(Text.error(name + " already has " + rank + "."));
                return;
            }
            sender.sendMessage(Text.of("Gave ", Text.GRAY, name, Text.NAME, " ", Text.GRAY).append(plugin.brand().plus()).append(Text.of(".", Text.GRAY)));
            Player online = Bukkit.getPlayer(uuid);
            if (online != null) online.sendMessage(Text.of("You now have ", Text.GRAY).append(plugin.brand().plus()).append(Text.of("!", Text.GRAY)));
        } else {
            if (!plugin.plus().revoke(uuid)) {
                sender.sendMessage(Text.error(name + " doesn't have " + rank + " from /smp plus."));
                return;
            }
            sender.sendMessage(Text.of("Took ", Text.GRAY).append(plugin.brand().plus()).append(Text.of(" from ", Text.GRAY, name, Text.NAME, ".", Text.GRAY)));
        }
    }

    /** Gives shop spawners, which make loot instead of mobs, like the Shard Shop's. */
    private void spawner(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Text.error("Usage: /smp spawner (player) (mob) [amount]"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        EntityType mob = Registry.ENTITY_TYPE.get(NamespacedKey.minecraft(args[2].toLowerCase(Locale.ROOT).replace("minecraft:", "")));
        long amount = args.length > 3 ? Money.count(args[3]) : 1; // "1k" works
        if (target == null) {
            sender.sendMessage(Text.error("This user is offline or does not exist."));
        } else if (mob == null || !mob.isAlive() || !mob.isSpawnable()) {
            sender.sendMessage(Text.error("There is no mob called " + args[2] + "."));
        } else if (amount < 1) {
            sender.sendMessage(Text.error("That number is invalid."));
        } else {
            // Only what fits in their inventory, rather than thousands of items on the ground
            ItemStack item = plugin.shop().spawner(mob);
            long given = Math.min(amount, Items.room(target, item));
            for (long left = given; left > 0; left -= item.getMaxStackSize()) target.getInventory().addItem(item.asQuantity((int) Math.min(left, item.getMaxStackSize())));
            sender.sendMessage(Text.of("Gave ", Text.GRAY, target.getName(), Text.NAME, " " + given + " ", Text.GRAY).append(item.effectiveName()).append(Text.of(".", Text.GRAY)));
            if (given < amount) sender.sendMessage(Text.error((amount - given) + " didn't fit in their inventory."));
        }
    }

    private void shards(CommandSender sender, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (args.length < 4 || !List.of("give", "take", "set").contains(action)) {
            sender.sendMessage(Text.error("Usage: /smp shards give|take|set (player) (amount)"));
            return;
        }
        Optional<Accounts.Account> target = plugin.accounts().find(args[2]);
        long amount = Money.count(args[3]); // "10k" works
        if (target.isEmpty()) {
            sender.sendMessage(Text.error("This user does not exist."));
            return;
        }
        if (amount < 0) {
            sender.sendMessage(Text.error("That number is invalid."));
            return;
        }
        UUID uuid = target.get().uuid();
        Shards shards = plugin.shards();
        switch (action) {
            case "give" -> shards.add(uuid, amount);
            case "take" -> shards.set(uuid, Math.max(0, shards.balance(uuid) - amount));
            default -> shards.set(uuid, amount);
        }
        sender.sendMessage(Text.of(target.get().name(), Text.NAME, " now has ", Text.GRAY, Shards.format(shards.balance(uuid)), Text.SHARDS, ".", Text.GRAY));
    }

    private static List<String> categoryNames() {
        List<String> names = new ArrayList<>();
        for (SellCategory category : SellCategory.values()) names.add(category.shortName());
        return names;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        if (!sender.hasPermission("smpcore.admin")) return List.of();
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        String sub = args.length > 1 ? args[0].toLowerCase(Locale.ROOT) : "";
        List<String> options = switch (args.length) {
            case 1 -> SUBCOMMANDS;
            case 2 -> switch (sub) {
                case "config" -> List.of("list", "get", "set");
                case "player", "settings", "progress" -> plugin.accounts().names();
                case "home" -> List.of("list", "delete");
                case "team" -> List.of("list", "info", "kick", "transfer", "disband", "delhome");
                case "auction", "order" -> List.of("list", "close");
                case "spawners" -> List.of("info", "count");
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
                : sub.equals("spawner") ? Registry.ENTITY_TYPE.stream().filter(t -> t.isAlive() && t.isSpawnable()).map(t -> t.getKey().getKey()).toList()
                : List.of();
            case 4 -> sub.equals("setworth") ? categoryNames() : sub.equals("settings") ? List.of("on", "off") : sub.equals("team") ? plugin.accounts().names() : List.of();
            default -> List.of();
        };
        if (options == null) return null;
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(last)).limit(100).toList();
    }
}
