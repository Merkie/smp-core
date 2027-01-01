package tools.archers.smpcore;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import java.util.function.LongFunction;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import tools.archers.smpcore.admin.Access;
import tools.archers.smpcore.admin.AdminActions;
import tools.archers.smpcore.auction.AuctionMenu;
import tools.archers.smpcore.auction.YourListingsMenu;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.catalog.Group;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.combat.BountyMenu;
import tools.archers.smpcore.crates.CrateMenu;
import tools.archers.smpcore.crates.CrateType;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.economy.Shards;
import tools.archers.smpcore.homes.Home;
import tools.archers.smpcore.homes.HomesMenu;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.orders.OrdersMenu;
import tools.archers.smpcore.sell.ProgressMenu;
import tools.archers.smpcore.sell.QuickSell;
import tools.archers.smpcore.sell.SellHistoryMenu;
import tools.archers.smpcore.sell.SellMenu;
import tools.archers.smpcore.sell.SellMultiMenu;
import tools.archers.smpcore.sell.WorthMenu;
import tools.archers.smpcore.settings.Setting;
import tools.archers.smpcore.settings.SettingsMenu;
import tools.archers.smpcore.shop.Shop;
import tools.archers.smpcore.shop.ShopMenu;
import tools.archers.smpcore.stats.Board;
import tools.archers.smpcore.stats.LeaderboardMenu;
import tools.archers.smpcore.stats.LeaderboardsMenu;
import tools.archers.smpcore.stats.StatsMenu;
import tools.archers.smpcore.teams.Team;
import tools.archers.smpcore.teams.TeamLeaderboardMenu;
import tools.archers.smpcore.teams.TeamMenu;
import tools.archers.smpcore.teams.Teams;
import tools.archers.smpcore.world.RandomTeleport;
import tools.archers.smpcore.world.RtpMenu;

/** Every command in plugin.yml. */
public final class Commands implements TabExecutor {
    private static final List<String> TEAM_COMMANDS = List.of("create", "info", "invite", "join", "leave", "kick", "transfer", "disband", "chat", "leaderboard", "home", "sethome", "delhome", "manage");

    /** What admins can do with money, shards and keys. */
    private static final List<String> CHANGES = List.of("give", "take", "set", "giveall");

    private final SMPCore plugin;
    private final Map<UUID, UUID> lastMessaged = new ConcurrentHashMap<>();

    public Commands(SMPCore plugin) {
        this.plugin = plugin;
    }

    /** Whom /r would answer, or null. For other plugins. */
    public UUID lastMessaged(UUID player) {
        return lastMessaged.get(player);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        String name = command.getName();
        try {
            switch (name) {
                case "balance" -> balance(sender, args);
                case "pay" -> pay(sender, args);
                case "eco" -> eco(sender, args);
                case "shards" -> shards(sender, args);
                case "keys" -> keys(sender, args);
                case "msg" -> message(sender, args);
                case "reply" -> reply(sender, args);
                case "playtime" -> playtime(sender, args);
                case "ping" -> ping(sender, args);
                default -> {
                    if (!(sender instanceof Player player)) {
                        sender.sendMessage(Text.error("Only players can use this."));
                        return true;
                    }
                    playerCommand(player, name, args);
                }
            }
        } catch (IllegalArgumentException | ArithmeticException e) {
            sender.sendMessage(Text.error(e.getMessage() == null ? "That value is too large." : e.getMessage()));
        }
        return true;
    }

    private void playerCommand(Player player, String name, String[] args) {
        String rest = String.join(" ", args);
        switch (name) {
            case "sell" -> {
                if (args.length > 0 && args[0].equalsIgnoreCase("multi")) new SellMultiMenu(player).open(player);
                else if (args.length > 0 && args[0].equalsIgnoreCase("history")) new SellHistoryMenu(player, new SellHistoryMenu.View(0, 0, Group.ALL)).open(player);
                else new SellMenu(player).open(player);
            }
            case "sellmulti" -> {
                Optional<SellCategory> category = args.length > 0 ? SellCategory.parse(args[0]) : Optional.empty();
                if (category.isPresent()) new ProgressMenu(player, category.get()).open(player);
                else new SellMultiMenu(player).open(player);
            }
            case "sellhistory" -> new SellHistoryMenu(player, new SellHistoryMenu.View(0, 0, Group.ALL)).open(player);
            case "sellall" -> QuickSell.all(player);
            case "sellhand" -> QuickSell.hand(player);
            case "worth" -> worth(player, rest);
            case "ah" -> {
                if (args.length >= 1 && args[0].equalsIgnoreCase("sell")) {
                    if (args.length < 2) player.sendMessage(Text.error("Usage: /ah sell (price)"));
                    else YourListingsMenu.sellHeld(player, args[1]);
                } else {
                    AuctionMenu.open(player, args.length == 0 ? null : rest);
                }
            }
            case "orders" -> OrdersMenu.open(player, args.length == 0 ? null : rest);
            case "settings" -> new SettingsMenu(player).open(player);
            case "team" -> team(player, args);
            case "leaderboard" -> {
                if (args.length == 0) new LeaderboardsMenu(player).open(player);
                else if (args[0].equalsIgnoreCase("teams")) new TeamLeaderboardMenu(player, 1, 0).open(player);
                else Board.parse(args[0]).ifPresentOrElse(board -> new LeaderboardMenu(player, board, 0).open(player),
                    () -> player.sendMessage(Text.error("Unknown leaderboard.")));
            }
            case "baltop" -> new LeaderboardMenu(player, Board.MONEY, 0).open(player);
            case "shop" -> {
                if (args.length == 0) new ShopMenu(player).open(player);
                else plugin.shop().category(args[0]).ifPresentOrElse(category -> new ShopMenu.CategoryMenu(player, category).open(player),
                    () -> player.sendMessage(Text.error("Unknown shop.")));
            }
            case "rtp" -> {
                if (args.length == 0) new RtpMenu(player).open(player);
                else RandomTeleport.Dimension.parse(args[0]).ifPresentOrElse(dimension -> plugin.rtp().teleport(player, dimension),
                    () -> player.sendMessage(Text.error("Usage: /rtp [overworld|nether|end]")));
            }
            case "afk" -> plugin.afk().teleport(player);
            case "crates" -> crates(player, args);
            case "tpa", "tpahere" -> {
                if (args.length == 0) player.sendMessage(Text.error("Usage: /" + name + " (player)"));
                else plugin.requests().request(player, args[0], name.equals("tpahere"));
            }
            case "tpaccept" -> plugin.requests().accept(player, args.length > 0 ? args[0] : null);
            case "tpadeny" -> plugin.requests().deny(player, args.length > 0 ? args[0] : null);
            case "tpacancel" -> plugin.requests().cancel(player, args.length > 0 ? args[0] : null);
            case "tpauto" -> plugin.requests().toggleAuto(player);
            case "homes" -> new HomesMenu(player).open(player);
            case "home" -> {
                if (args.length == 0) {
                    new HomesMenu(player).open(player);
                    return;
                }
                plugin.homes().find(player, rest).ifPresent(home -> plugin.homes().teleport(player, home));
            }
            case "delhome" -> {
                if (args.length == 0) player.sendMessage(Text.error("Usage: /delhome (number or name)"));
                else plugin.homes().find(player, rest).ifPresent(home -> plugin.homes().delete(player, home));
            }
            case "renamehome" -> renameHome(player, args);
            case "sethome" -> {
                Integer slot = null;
                if (args.length > 0) {
                    try {
                        slot = Integer.parseInt(args[0]);
                    } catch (NumberFormatException e) {
                        player.sendMessage(Text.error("Usage: /sethome [1-" + plugin.homes().slots() + "]"));
                        return;
                    }
                }
                plugin.homes().startSetHome(player, slot);
            }
            case "bounty" -> {
                if (args.length == 0) new BountyMenu(player, 0).open(player);
                else if (args.length == 3 && args[0].equalsIgnoreCase("add")) plugin.bounties().add(player, args[1], args[2]);
                else player.sendMessage(Text.error("Usage: /bounty add (player) (amount)"));
            }
            case "ignore" -> {
                if (args.length == 0) plugin.ignores().show(player);
                else plugin.ignores().add(player, args[0]);
            }
            case "unignore" -> {
                if (args.length == 0) plugin.ignores().show(player);
                else plugin.ignores().remove(player, args[0]);
            }
            case "stats" -> {
                plugin.stats().saveAll(false);
                account(player, args).ifPresent(account -> new StatsMenu(player, account.uuid()).open(player));
            }
            case "nightvision" -> {
                boolean on = !plugin.settings().on(player, Setting.NIGHT_VISION);
                plugin.settings().set(player.getUniqueId(), Setting.NIGHT_VISION, on);
                plugin.effects().apply(player, Setting.NIGHT_VISION);
                player.sendMessage(Text.of(Text.smallCaps("Night vision is now "), Text.NAME, Text.smallCaps(on ? "on" : "off"), on ? Text.ON : Text.OFF));
            }
            default -> player.sendMessage(Text.error("Unknown command."));
        }
    }

    /** A home's name can have spaces, so the first words that are one of their homes count as the old name. */
    private void renameHome(Player player, String[] args) {
        List<Home> homes = plugin.homes().of(player.getUniqueId());
        for (int words = args.length - 1; words > 0; words--) {
            String old = String.join(" ", Arrays.copyOf(args, words));
            Optional<Home> home = homes.stream().filter(h -> h.isCalled(old)).findFirst();
            if (home.isEmpty()) continue;
            plugin.homes().rename(player, home.get(), String.join(" ", Arrays.copyOfRange(args, words, args.length)));
            return;
        }
        if (args.length < 2) player.sendMessage(Text.error("Usage: /renamehome (number or name) (new name)"));
        else plugin.homes().find(player, args[0]); // says that there is none
    }

    private void crates(Player player, String[] args) {
        if (plugin.combat().stops(player)) return;
        if (args.length > 0 && args[0].equalsIgnoreCase("menu")) {
            new CrateMenu.HubMenu(player).open(player);
            return;
        }
        if (args.length > 0) {
            CrateType.parse(args[0]).ifPresentOrElse(
                crate -> plugin.crates().menu(player, crate, null),
                () -> player.sendMessage(Text.error("Usage: /crates [menu|" + String.join("|", CrateType.ids()) + "]")));
            return;
        }
        var warp = plugin.crates().warpSpot();
        if (warp.isPresent()) {
            tools.archers.smpcore.teleport.Teleports.countdown(player, () -> plugin.cupid().teleport(player, warp.get()).thenAccept(ok -> {
                if (ok) player.sendMessage(Text.of("You were warped to ", Text.GRAY, Text.smallCaps("Crates"), Text.accent(), ".", Text.GRAY));
            }));
        } else {
            new CrateMenu.HubMenu(player).open(player);
        }
    }

    private void keys(CommandSender sender, String[] args) {
        boolean everybody = args.length == 3 && args[0].equalsIgnoreCase("giveall");
        if (args.length > 2 && sender.hasPermission(Access.KEYS) && CHANGES.contains(args[0].toLowerCase(Locale.ROOT))) {
            if (!everybody && args.length != 4) throw new IllegalArgumentException("Usage: /keys give|take|set (player) (crate) (amount), /keys giveall (crate) (amount)");
            CrateType crate = CrateType.named(args[everybody ? 1 : 2]);
            change(sender, args, Access.KEYS, crate.color, amount -> amount + " " + crate.keyName() + "s", 1, () -> plugin.admin().keysAll(sender, crate, Money.count(args[2])),
                (who, op) -> plugin.admin().keys(sender, who, crate, op, Money.count(args[3])));
            return;
        }
        Accounts.Account target;
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Text.error("Usage: /keys (player)"));
                return;
            }
            target = plugin.accounts().find(player.getName()).orElse(null);
        } else {
            target = plugin.accounts().find(args[0]).orElse(null);
        }
        if (target == null) {
            sender.sendMessage(Text.error("This user does not exist."));
            return;
        }
        var map = plugin.crates().allKeys(target.uuid());
        Component line = Text.of(target.name() + "'s keys: ", Text.GRAY);
        boolean first = true;
        for (var held : map.entrySet()) {
            if (!first) line = line.append(Text.of(" | ", Text.GRAY));
            line = line.append(Text.of(held.getKey().label + " ", held.getKey().color, String.valueOf(held.getValue()), Text.WHITE));
            first = false;
        }
        sender.sendMessage(line);
    }

    /** The player named in args, or the sender themselves. Tells them if there is none. */
    private Optional<Accounts.Account> account(CommandSender sender, String[] args) {
        Optional<Accounts.Account> found = plugin.accounts().find(args.length > 0 ? args[0] : sender.getName());
        if (found.isEmpty()) sender.sendMessage(Text.error("This user does not exist."));
        return found;
    }

    private void playtime(CommandSender sender, String[] args) {
        plugin.stats().saveAll(false);
        account(sender, args).flatMap(account -> plugin.stats().of(account.uuid())).ifPresent(stats -> {
            String time = Text.duration(Duration.ofSeconds(stats.playtime()));
            if (args.length == 0) sender.sendMessage(Text.of("You have played for ", Text.GRAY, time, Text.WHITE, ".", Text.GRAY));
            else sender.sendMessage(Text.of(stats.name(), Text.NAME, " has played for ", Text.GRAY, time, Text.WHITE, ".", Text.GRAY));
        });
    }

    private void ping(CommandSender sender, String[] args) {
        Player target = args.length > 0 ? Online.find(sender, args[0]) : sender instanceof Player player ? player : null;
        if (target == null) sender.sendMessage(Text.error("That player isn't online."));
        else sender.sendMessage(Text.of(target == sender ? "Your" : target.getName() + "'s", Text.NAME, " ping is ", Text.GRAY, target.getPing() + "ms", Text.WHITE, ".", Text.GRAY));
    }

    private void worth(Player player, String query) {
        if (query.isBlank()) {
            new WorthMenu(player, new WorthMenu.View(0, 0, Group.ALL)).open(player);
            return;
        }
        ItemStack item;
        if (query.equalsIgnoreCase("hand")) {
            item = player.getInventory().getItemInMainHand();
            if (item.isEmpty()) {
                player.sendMessage(Text.error("Hold the item you want to check."));
                return;
            }
        } else {
            Optional<Catalog.Entry> entry = plugin.catalog().find(query);
            if (entry.isEmpty()) {
                player.sendMessage(Text.error("That item can't be sold."));
                return;
            }
            item = entry.get().icon();
        }
        long each = plugin.catalog().price(item);
        if (each == 0) {
            player.sendMessage(Text.error("That item can't be sold."));
            return;
        }
        player.sendMessage(Text.of(item.getAmount() + " " + Catalog.name(item), Text.NAME, " is worth ", Text.GRAY,
            Money.brief(Math.multiplyExact(each, item.getAmount())), Text.MONEY, ".", Text.GRAY));
    }

    private void balance(CommandSender sender, String[] args) {
        if (args.length == 0 && sender instanceof Player player) {
            sender.sendMessage(Text.of("You have ", Text.GRAY, Money.full(plugin.accounts().balance(player.getUniqueId())), Text.MONEY, ".", Text.GRAY));
            return;
        }
        if (args.length == 0) {
            sender.sendMessage(Text.error("Usage: /bal (player)"));
            return;
        }
        plugin.accounts().find(args[0]).ifPresentOrElse(account -> sender.sendMessage(Text.of(account.name(), Text.NAME, " has ", Text.GRAY,
            Money.full(plugin.accounts().balance(account.uuid())), Text.MONEY, ".", Text.GRAY)), () -> sender.sendMessage(Text.error("This user does not exist.")));
    }

    private void shards(CommandSender sender, String[] args) {
        if (change(sender, args, Access.SHARDS, Names.get().shardColor(), Shards::format, 0, () -> plugin.admin().shardsAll(sender, Money.count(args[1])),
            (who, op) -> plugin.admin().shards(sender, who, op, Money.count(args[2])))) return;
        if (args.length == 0 && sender instanceof Player player) {
            sender.sendMessage(Text.of("You have ", Text.GRAY, Shards.format(plugin.shards().balance(player.getUniqueId())), Names.get().shardColor(), ".", Text.GRAY));
            return;
        }
        if (args.length == 0) {
            sender.sendMessage(Text.error("Usage: /" + Names.get().command() + " (player)"));
            return;
        }
        plugin.accounts().find(args[0]).ifPresentOrElse(account -> sender.sendMessage(Text.of(account.name(), Text.NAME, " has ", Text.GRAY,
            Shards.format(plugin.shards().balance(account.uuid())), Names.get().shardColor(), ".", Text.GRAY)), () -> sender.sendMessage(Text.error("This user does not exist.")));
    }

    private void pay(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.error("Only players can pay. Use /eco give."));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Text.error("Usage: /pay (player) (amount)"));
            return;
        }
        Optional<Accounts.Account> target = plugin.accounts().find(args[0]);
        long amount = Money.parse(args[1]);
        long minimum = Money.parse(plugin.getConfig().getString("pay.minimum", "1"));
        if (target.isEmpty()) player.sendMessage(Text.error("This user does not exist."));
        else if (target.get().uuid().equals(player.getUniqueId())) player.sendMessage(Text.error("You can not pay yourself."));
        else if (args[1].trim().startsWith("-") || (amount >= 0 && amount < minimum)) player.sendMessage(Text.error("The minimum payment is " + Money.brief(minimum) + "."));
        else if (amount < 0) player.sendMessage(Text.error("That number is invalid."));
        else if (!plugin.settings().on(target.get().uuid(), Setting.PAYMENTS)) player.sendMessage(Text.error(target.get().name() + " has payments turned off."));
        else {
            boolean[] paid = new boolean[1];
            plugin.database().transaction(() -> {
                paid[0] = plugin.accounts().withdraw(player.getUniqueId(), amount);
                if (paid[0]) plugin.accounts().deposit(target.get().uuid(), amount);
            });
            if (!paid[0]) {
                player.sendMessage(Text.error("You don't have enough funds to do this."));
                return;
            }
            player.sendMessage(Text.of("You paid ", Text.GRAY, target.get().name() + " ", Text.NAME, Money.brief(amount), Text.MONEY, ".", Text.GRAY));
            plugin.effects().alert(target.get().uuid(), Setting.PAY_ALERTS,
                Text.of(player.getName(), Text.NAME, " paid you ", Text.GRAY, Money.brief(amount), Text.MONEY, ".", Text.GRAY));
        }
    }

    private void eco(CommandSender sender, String[] args) {
        if (!change(sender, args, Access.MONEY, Text.MONEY, Money::full, 0, () -> plugin.admin().moneyAll(sender, Money.parse(args[1])),
            (who, op) -> plugin.admin().money(sender, who, op, Money.parse(args[2])))) sender.sendMessage(Text.error("Usage: /eco give|take|set (player) (amount), /eco giveall (amount)"));
    }

    private interface Changer {
        AdminActions.Change change(Accounts.Account who, AdminActions.Op op);
    }

    /**
     * The part of /eco, /shards and /keys that is for admins: give|take|set (player) ... (amount), and giveall ... (amount). False if
     * it isn't that, or they may not do it.
     *
     * @param more how many words there are between the player and the amount
     */
    private boolean change(CommandSender sender, String[] args, String permission, TextColor color, LongFunction<String> format, int more, IntSupplier all, Changer one) {
        if (args.length == 0 || !CHANGES.contains(args[0].toLowerCase(Locale.ROOT)) || !sender.hasPermission(permission)) return false;
        boolean everybody = args[0].equalsIgnoreCase("giveall");
        if (args.length != (everybody ? 2 : 3) + more) return false;
        if (everybody) {
            int players = all.getAsInt();
            if (!(sender instanceof Player)) sender.sendMessage(Text.of("Gave it to " + players + (players == 1 ? " player." : " players."), Text.GRAY));
            return true;
        }
        Accounts.Account who = plugin.accounts().find(args[1]).orElseThrow(() -> new IllegalArgumentException("This user does not exist."));
        long now = one.change(who, AdminActions.Op.parse(args[0])).after();
        sender.sendMessage(Text.of(who.name(), Text.NAME, " now has ", Text.GRAY, format.apply(now), color, ".", Text.GRAY));
        return true;
    }

    private void message(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Text.error("Usage: /msg (player) (message)"));
            return;
        }
        Player target = Online.find(sender, args[0]);
        if (target == null) {
            sender.sendMessage(Text.error("That player isn't online."));
            return;
        }
        deliver(sender, target, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
    }

    private void reply(CommandSender sender, String[] args) {
        UUID last = sender instanceof Player player ? lastMessaged.get(player.getUniqueId()) : null;
        Player target = last == null ? null : Online.find(sender, last);
        if (target == null) sender.sendMessage(Text.error("You have nobody to reply to."));
        else if (args.length == 0) sender.sendMessage(Text.error("Usage: /r (message)"));
        else deliver(sender, target, String.join(" ", args));
    }

    // BagelSMP's format: "YOU -> name: message" for the sender, "name -> YOU: message" for the receiver
    private void deliver(CommandSender sender, Player target, String message) {
        if (sender == target) {
            sender.sendMessage(Text.error("You can't message yourself."));
            return;
        }
        if (!plugin.settings().on(target, Setting.PRIVATE_MESSAGES)) {
            sender.sendMessage(Text.error(target.getName() + " has private messages turned off."));
            return;
        }
        if (sender instanceof Player player && !plugin.settings().on(player, Setting.PRIVATE_MESSAGES)) {
            sender.sendMessage(Text.error("Turn on private messages in /settings first."));
            return;
        }
        if (sender instanceof Player player) {
            if (plugin.ignores().refuses(target, player)) return;
            if (plugin.ignores().isIgnoring(player, target)) { // they couldn't answer
                player.sendMessage(Text.error("You are ignoring " + target.getName() + "."));
                return;
            }
        }
        sender.sendMessage(Text.of("YOU", Text.NAME, " -> ", Text.GRAY, target.getName(), Text.NAME, ": ", Text.GRAY, message, Text.WHITE));
        target.sendMessage(Text.of(sender.getName(), Text.NAME, " -> ", Text.GRAY, "YOU", Text.NAME, ": ", Text.GRAY, message, Text.WHITE));
        if (plugin.settings().on(target, Setting.SOUND_NOTIFICATIONS)) target.playSound(target, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
        if (sender instanceof Player player) {
            lastMessaged.put(player.getUniqueId(), target.getUniqueId());
            lastMessaged.put(target.getUniqueId(), player.getUniqueId());
        }
    }

    private void team(Player player, String[] args) {
        Teams teams = plugin.teams();
        if (args.length == 0) {
            Team mine = teams.teamOf(player.getUniqueId());
            if (mine == null) new tools.archers.smpcore.teams.TeamManageMenu(player).open(player);
            else new TeamMenu(player, mine).open(player);
            return;
        }
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        String arg = args.length > 1 ? args[1] : null;
        switch (sub) {
            case "manage" -> new tools.archers.smpcore.teams.TeamManageMenu(player).open(player);
            case "home" -> teams.homes().teleport(player);
            case "sethome" -> teams.homes().set(player);
            case "delhome" -> teams.homes().delete(player);
            case "create" -> {
                if (arg == null) player.sendMessage(Text.error("Usage: /team create (name)"));
                else teams.create(player, arg);
            }
            case "info" -> {
                Team team = arg == null ? teams.teamOf(player.getUniqueId()) : teams.named(arg).orElse(null);
                if (team != null) new TeamMenu(player, team).open(player);
                else if (arg == null) player.sendMessage(Text.of("You are not in a team. Use ", Text.GRAY, "/team create (name)", Text.accent(), ".", Text.GRAY));
                else player.sendMessage(Text.error("That team doesn't exist."));
            }
            case "invite" -> {
                if (arg == null) player.sendMessage(Text.error("Usage: /team invite (player)"));
                else teams.invite(player, arg);
            }
            case "join" -> {
                if (arg == null) player.sendMessage(Text.error("Usage: /team join (team)"));
                else teams.join(player, arg);
            }
            case "leave" -> teams.leave(player);
            case "kick" -> {
                if (arg == null) player.sendMessage(Text.error("Usage: /team kick (player)"));
                else teams.kick(player, arg);
            }
            case "transfer" -> {
                if (arg == null) player.sendMessage(Text.error("Usage: /team transfer (player)"));
                else teams.transfer(player, arg);
            }
            case "disband" -> {
                Team team = teams.teamOf(player.getUniqueId());
                if (team == null || !team.owner().equals(player.getUniqueId())) {
                    player.sendMessage(Text.error("Only the team leader can do that."));
                    return;
                }
                new ConfirmMenu("Disband Team", Icon.of(Material.WHITE_BANNER)
                    .name(Teams.display(team)).lore("Everyone will be removed", "from the team.").build(), "Click to keep the team", "Click to disband it")
                    .onConfirm(teams::disband)
                    .open(player);
            }
            case "chat" -> {
                if (teams.teamOf(player.getUniqueId()) == null) {
                    player.sendMessage(Text.error("You are not in a team."));
                    return;
                }
                if (args.length > 1) {
                    teams.chat(player, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                    return;
                }
                boolean on = !plugin.settings().on(player, Setting.TEAM_CHAT);
                plugin.settings().set(player.getUniqueId(), Setting.TEAM_CHAT, on);
                player.sendMessage(Text.of(Text.smallCaps("Team chat is now "), Text.NAME, Text.smallCaps(on ? "on" : "off"), on ? Text.ON : Text.OFF));
            }
            case "leaderboard", "top" -> new TeamLeaderboardMenu(player, 1, 0).open(player);
            default -> player.sendMessage(Component.text("Team commands: /team " + String.join(", ", TEAM_COMMANDS), Text.GRAY));
        }
    }

    /** give|take|set|giveall for an admin, and names for everybody. Null is the names of who is online. */
    private static List<String> changes(CommandSender sender, String[] args, String permission) {
        if (!sender.hasPermission(permission)) return args.length == 1 ? null : List.of();
        if (args.length == 2) return CHANGES.subList(0, 3).contains(args[0].toLowerCase(Locale.ROOT)) ? null : List.of();
        if (args.length != 1) return List.of();
        List<String> options = new ArrayList<>(CHANGES);
        for (Player player : Bukkit.getOnlinePlayers()) if (!(sender instanceof Player p) || p.canSee(player)) options.add(player.getName());
        return options;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        String last = args.length == 0 ? "" : args[args.length - 1];
        List<String> options = switch (command.getName()) {
            case "worth" -> {
                String typed = String.join(" ", args).toLowerCase(Locale.ROOT);
                List<String> names = new ArrayList<>(List.of("hand"));
                names.addAll(plugin.catalog().names());
                // Complete the whole name, but hand the client only the words after what's already typed
                int done = typed.lastIndexOf(' ') + 1;
                yield names.stream().filter(n -> n.toLowerCase(Locale.ROOT).startsWith(typed)).map(n -> n.substring(done)).limit(200).toList();
            }
            case "sell" -> args.length == 1 ? List.of("multi", "history") : List.of();
            case "sellmulti" -> args.length == 1 ? Arrays.stream(SellCategory.values()).map(SellCategory::shortName).toList() : List.of();
            case "ah" -> args.length == 1 ? List.of("sell") : List.of();
            case "leaderboard" -> {
                List<String> boards = new ArrayList<>(Arrays.stream(Board.values()).map(Board::id).toList());
                boards.add("teams");
                yield args.length == 1 ? boards : List.of();
            }
            case "team" -> {
                if (args.length == 1) yield TEAM_COMMANDS;
                if (args.length != 2) yield List.of();
                yield switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "join", "info" -> plugin.teams().all().stream().map(Team::name).toList();
                    case "invite" -> null;
                    case "kick", "transfer" -> sender instanceof Player p && plugin.teams().teamOf(p.getUniqueId()) instanceof Team t
                        ? plugin.teams().memberNames(t) : List.of();
                    default -> List.of();
                };
            }
            case "eco" -> changes(sender, args, Access.MONEY);
            case "shards" -> changes(sender, args, Access.SHARDS);
            case "keys" -> args.length == 3 && !args[0].equalsIgnoreCase("giveall") && sender.hasPermission(Access.KEYS) || args.length == 2 && args[0].equalsIgnoreCase("giveall")
                ? CrateType.ids() : changes(sender, args, Access.KEYS);
            case "pay", "balance", "tpa", "tpahere", "ignore", "stats", "playtime", "ping" -> args.length == 1 ? null : List.of();
            case "bounty" -> args.length == 1 ? List.of("add") : args.length == 2 ? null : List.of();
            case "unignore" -> args.length == 1 && sender instanceof Player p ? plugin.ignores().names(p) : List.of();
            case "crates" -> args.length == 1 ? Stream.concat(Stream.of("menu"), CrateType.ids().stream()).toList() : List.of();
            case "tpaccept", "tpadeny" -> args.length == 1 && sender instanceof Player p ? plugin.requests().requesters(p) : List.of();
            case "tpacancel" -> args.length == 1 && sender instanceof Player p ? plugin.requests().asked(p) : List.of();
            case "home", "delhome", "renamehome" -> args.length == 1 && sender instanceof Player p
                ? plugin.homes().of(p.getUniqueId()).stream().map(h -> h.name() != null ? h.name() : String.valueOf(h.slot())).toList() : List.of();
            case "sethome" -> {
                if (args.length != 1 || !(sender instanceof Player p)) yield List.of();
                List<String> slots = new ArrayList<>();
                for (int i = 1; i <= plugin.homes().limit(p); i++) slots.add(String.valueOf(i));
                yield slots;
            }
            case "shop" -> args.length == 1 ? plugin.shop().categories().stream().map(Shop.Category::command).toList() : List.of();
            case "rtp" -> args.length == 1
                ? Arrays.stream(RandomTeleport.Dimension.values()).filter(d -> plugin.rtp().world(d).isPresent()).map(RandomTeleport.Dimension::id).toList()
                : List.of();
            case "msg" -> args.length == 1 ? null : List.of();
            default -> List.of();
        };
        if (options == null) return null;
        String prefix = command.getName().equals("worth") ? "" : last.toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
