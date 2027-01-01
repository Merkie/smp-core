package tools.archers.smpcore.admin;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongFunction;
import java.util.function.ObjLongConsumer;
import java.util.function.ToLongFunction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.auction.AuctionHouse;
import tools.archers.smpcore.auction.AuctionHouse.Listing;
import tools.archers.smpcore.crates.CrateType;
import tools.archers.smpcore.economy.Accounts.Account;
import tools.archers.smpcore.economy.Shards;
import tools.archers.smpcore.homes.Home;
import tools.archers.smpcore.homes.Homes;
import tools.archers.smpcore.orders.Order;
import tools.archers.smpcore.teams.Team;

/**
 * What admins change for players. /eco, /smp, the admin menus and other plugins all do it here, so that each change is checked the same way
 * and announced once as an {@link AdminActionEvent}. What can't be done is an IllegalArgumentException or an ArithmeticException, with a
 * message for the admin. Who may do it is the caller's to check: see {@link Access}.
 */
public final class AdminActions {
    public enum Op {
        GIVE, TAKE, SET;

        /** "give", "take" or "set". */
        public static Op parse(String text) {
            for (Op op : values()) if (op.id().equalsIgnoreCase(text)) return op;
            throw new IllegalArgumentException("Use give, take or set.");
        }

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Change(long before, long after) {}

    private static final Duration LONGEST_PLUS = Duration.ofDays(36_500);

    private final SMPCore plugin;

    public AdminActions(SMPCore plugin) {
        this.plugin = plugin;
    }

    // --- Money, shards and keys

    /** In cents. Taking more than they have takes all of it. */
    public Change money(CommandSender by, Account who, Op op, long cents) {
        Change change = change(plugin.accounts().balance(who.uuid()), op, cents);
        announce(by, "money", who, op, change, cents, Money::full, "");
        plugin.accounts().set(who.uuid(), change.after);
        return change;
    }

    public Change shards(CommandSender by, Account who, Op op, long amount) {
        Change change = change(plugin.shards().balance(who.uuid()), op, amount);
        announce(by, "shards", who, op, change, amount, AdminActions::format, "");
        plugin.shards().set(who.uuid(), change.after);
        return change;
    }

    public Change keys(CommandSender by, Account who, CrateType crate, Op op, long amount) {
        Change change = change(plugin.crates().keys(who.uuid(), crate), op, amount);
        announce(by, "keys", who, op, change, amount, AdminActions::format, " " + crate.keyName() + "s");
        plugin.crates().setKeys(who.uuid(), crate, change.after);
        return change;
    }

    static Change change(long before, Op op, long amount) {
        // -1 is what Money reads from a text that is no number
        if (amount < 0 || amount == 0 && op != Op.SET) throw new IllegalArgumentException("That number is invalid.");
        return new Change(before, switch (op) {
            case GIVE -> {
                if (amount > Long.MAX_VALUE - before) throw new ArithmeticException("That balance would exceed the supported amount.");
                yield before + amount;
            }
            case TAKE -> Math.max(0, before - amount);
            case SET -> amount;
        });
    }

    private static String format(long amount) {
        return String.format(Locale.US, "%,d", amount);
    }

    private static void announce(CommandSender by, String what, Account who, Op op, Change change, long amount, LongFunction<String> format, String unit) {
        String did = switch (op) {
            case GIVE -> "+" + format.apply(amount) + unit;
            case TAKE -> "-" + format.apply(change.before - change.after) + unit;
            case SET -> "Was " + format.apply(change.before) + unit;
        };
        AdminActionEvent.call(by, what + "." + op.id(), who, did + ", now " + format.apply(change.after), change.after - change.before);
    }

    /** Gives it to everybody online, or to nobody if it can't be given to one of them. Returns how many got it. */
    public int moneyAll(CommandSender by, long cents) {
        return all(by, "money", cents, Money.full(cents), Text.MONEY, plugin.accounts()::balance, plugin.accounts()::deposit);
    }

    public int shardsAll(CommandSender by, long amount) {
        return all(by, "shards", amount, Shards.format(amount), Names.get().shardColor(), plugin.shards()::balance, plugin.shards()::add);
    }

    public int keysAll(CommandSender by, CrateType crate, long amount) {
        return all(by, "keys", amount, format(amount) + " " + crate.keyName() + (amount == 1 ? "" : "s"), crate.color,
            uuid -> plugin.crates().keys(uuid, crate), (uuid, count) -> plugin.crates().addKeys(uuid, crate, count));
    }

    private int all(CommandSender by, String what, long amount, String label, TextColor color, ToLongFunction<UUID> balance, ObjLongConsumer<UUID> give) {
        List<Player> online = List.copyOf(Bukkit.getOnlinePlayers());
        if (online.isEmpty()) throw new IllegalArgumentException("Nobody is online.");
        for (Player player : online) change(balance.applyAsLong(player.getUniqueId()), Op.GIVE, amount);
        AdminActionEvent.call(by, what + ".all", null, "+" + label + " for " + online.size() + (online.size() == 1 ? " player" : " players"),
            amount > Long.MAX_VALUE / online.size() ? Long.MAX_VALUE : amount * online.size());
        plugin.database().transaction(() -> online.forEach(player -> give.accept(player.getUniqueId(), amount)));
        Component news = Text.of("Everybody online got ", Text.GRAY, label, color, ".", Text.GRAY);
        online.forEach(player -> player.sendMessage(news));
        return online.size();
    }

    // --- The + rank

    /** Adds time to their + rank, or gives it for good if time is null. Returns what they got in words: " for 7 more days". */
    public String plus(CommandSender by, Account who, Duration time) {
        if (time != null && (time.compareTo(Duration.ofMinutes(1)) < 0 || time.compareTo(LONGEST_PLUS) > 0)) throw new IllegalArgumentException("Use 1 to 36500 days, or none to give it for good.");
        String rank = plugin.brand().plainPlus();
        if (plugin.plus().until(who.uuid()) == Plus.FOREVER) throw new IllegalArgumentException(who.name() + " already has " + rank + " for good.");
        String more = plugin.plus().granted(who.uuid()) ? " more" : "";
        String length = time == null ? "" : " for " + length(time, more);
        AdminActionEvent.call(by, "plus", who, rank + (time == null ? " for good" : length));
        if (time == null) plugin.plus().grant(who.uuid());
        else plugin.plus().extend(who.uuid(), time);
        Player online = Bukkit.getPlayer(who.uuid());
        if (online != null) online.sendMessage(Text.of("You now have ", Text.GRAY).append(plugin.brand().plus()).append(Text.of(length + "!", Text.GRAY)));
        return length;
    }

    /** "7 more days", "1 day", or "12h 30m more". */
    private static String length(Duration time, String more) {
        if (time.toSeconds() % 86_400 != 0) return Text.duration(time).replace(" 0m", "") + more;
        long days = time.toDays();
        return days + more + (days == 1 ? " day" : " days");
    }

    public void endPlus(CommandSender by, Account who) {
        if (!plugin.plus().granted(who.uuid())) throw new IllegalArgumentException(who.name() + " doesn't have " + plugin.brand().plainPlus() + " from here.");
        AdminActionEvent.call(by, "plus.take", who, plugin.brand().plainPlus() + " taken");
        plugin.plus().revoke(who.uuid());
    }

    // --- Homes

    private Home home(Account who, int slot) {
        return plugin.homes().get(who.uuid(), slot).orElseThrow(() -> new IllegalArgumentException("That home doesn't exist."));
    }

    private static String place(Home home) {
        return home.title() + " at " + home.x() + ", " + home.y() + ", " + home.z() + " in " + home.world();
    }

    /** At once, without the countdown, and also where the bed is gone. */
    public CompletableFuture<Boolean> goHome(Player by, Account who, int slot) {
        Home home = home(who, slot);
        World world = Bukkit.getWorld(home.world());
        if (world == null) throw new IllegalArgumentException("That home's world is unavailable.");
        AdminActionEvent.call(by, "home.goto", who, place(home));
        Location beside = Homes.standSpot(home);
        return plugin.cupid().teleport(by, beside != null ? beside : new Location(world, home.x() + 0.5, home.y(), home.z() + 0.5, by.getYaw(), by.getPitch()));
    }

    public void deleteHome(CommandSender by, Account who, int slot) {
        Home home = home(who, slot);
        AdminActionEvent.call(by, "home.delete", who, place(home));
        plugin.homes().delete(home);
    }

    // --- Teams

    private Account member(Team team, UUID member) {
        if (!team.has(member)) throw new IllegalArgumentException("That player isn't in the team.");
        return new Account(member, plugin.accounts().name(member));
    }

    private Account leader(Team team) {
        return new Account(team.owner(), plugin.accounts().name(team.owner()));
    }

    public void kick(CommandSender by, Team team, UUID who) {
        Account member = member(team, who);
        if (team.owner().equals(who)) throw new IllegalArgumentException("Transfer leadership before removing the leader.");
        AdminActionEvent.call(by, "team.kick", member, "From the team " + team.name(), leader(team));
        plugin.teams().kick(team, who);
    }

    public void transfer(CommandSender by, Team team, UUID who) {
        Account member = member(team, who);
        if (team.owner().equals(who)) throw new IllegalArgumentException(member.name() + " already leads the team.");
        AdminActionEvent.call(by, "team.transfer", member, "Now leads the team " + team.name(), leader(team));
        plugin.teams().transfer(team, who);
    }

    public void rename(CommandSender by, Team team, String name) {
        plugin.teams().checkName(team, name);
        AdminActionEvent.call(by, "team.rename", null, team.name() + " is now " + name, leader(team));
        plugin.teams().rename(team, name);
    }

    public void disband(CommandSender by, Team team) {
        AdminActionEvent.call(by, "team.disband", null, team.name() + ": " + String.join(", ", plugin.teams().memberNames(team)), leader(team));
        plugin.teams().disband(team);
    }

    public void deleteHome(CommandSender by, Team team) {
        if (plugin.teams().homes().get(team).isEmpty()) throw new IllegalArgumentException("That team has no home.");
        AdminActionEvent.call(by, "team.delhome", null, team.name(), leader(team));
        plugin.teams().homes().delete(team);
    }

    // --- Auctions and orders

    /** Its owner can take the item back. */
    public void closeListing(CommandSender by, long id) {
        Listing listing = plugin.auctions().get(number(id)).filter(l -> !l.expired(System.currentTimeMillis())).orElseThrow(() -> new IllegalArgumentException("That active listing doesn't exist."));
        AdminActionEvent.call(by, "listing.close", new Account(listing.seller(), listing.sellerName()), words(listing));
        plugin.auctions().expire(id);
    }

    /** Nobody gets the item, also if its owner only had to take it back. */
    public void removeListing(CommandSender by, long id) {
        Listing listing = plugin.auctions().get(number(id)).orElseThrow(() -> new IllegalArgumentException("That listing doesn't exist."));
        AdminActionEvent.call(by, "listing.remove", new Account(listing.seller(), listing.sellerName()), words(listing), listing.item());
        plugin.auctions().remove(id);
    }

    private static String words(Listing listing) {
        return "#" + listing.id() + ": " + AuctionHouse.describe(listing.item()) + " for " + Money.full(listing.price());
    }

    /** The number of a listing or an order. Money reads -1 from a text that is no number. */
    static long number(long id) {
        if (id < 1) throw new IllegalArgumentException("That number is invalid.");
        return id;
    }

    /** Its owner gets the unused money back, and can collect what was delivered. */
    public void closeOrder(CommandSender by, long id) {
        Order order = plugin.orders().get(number(id)).filter(Order::open).orElseThrow(() -> new IllegalArgumentException("That open order doesn't exist."));
        AdminActionEvent.call(by, "order.close", new Account(order.owner(), plugin.accounts().name(order.owner())),
            "#" + id + ": " + order.delivered() + " of " + order.amount() + " " + plugin.orders().name(order) + " for " + Money.full(order.price()) + " each");
        plugin.orders().cancel(order);
    }
}
