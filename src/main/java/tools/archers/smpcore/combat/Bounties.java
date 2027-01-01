package tools.archers.smpcore.combat;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Online;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.settings.Setting;
import tools.archers.smpcore.teams.Team;

/** Money on players' heads. It's paid when the bounty is set, adds up, and all of it goes to whoever kills them. */
public final class Bounties {
    public record Bounty(UUID uuid, String name, long amount) {}

    private final Database db;
    private final Accounts accounts;

    public Bounties(Database db, Accounts accounts) {
        this.db = db;
        this.accounts = accounts;
    }

    public long amount(UUID uuid) {
        return db.number("SELECT amount FROM bounties WHERE uuid = ?", uuid);
    }

    /** Every bounty, the highest first. */
    public List<Bounty> all() {
        return db.query("SELECT b.uuid, p.name, b.amount FROM bounties b JOIN players p ON p.uuid = b.uuid",
            r -> new Bounty(UUID.fromString(r.getString(1)), r.getString(2), r.getLong(3))).stream()
            .sorted(Comparator.comparingLong(Bounty::amount).reversed().thenComparing(Bounty::name)).toList();
    }

    /** /bounty add: takes the money now. */
    public void add(Player from, String name, String typed) {
        Accounts.Account target = accounts.find(name).orElse(null);
        long amount = Money.parse(typed);
        long minimum = Money.parse(SMPCore.get().getConfig().getString("bounty.minimum", "1000"));
        if (target == null) {
            from.sendMessage(Text.error("This user does not exist."));
            return;
        }
        long before = amount(target.uuid());
        if (target.uuid().equals(from.getUniqueId())) from.sendMessage(Text.error("You can't put a bounty on yourself."));
        else if (areTeammates(from.getUniqueId(), target.uuid())) from.sendMessage(Text.error("You can't put a bounty on your own team."));
        else if (amount < 0 || amount > Long.MAX_VALUE - before) from.sendMessage(Text.error("That number is invalid."));
        else if (amount < minimum) from.sendMessage(Text.error("The minimum bounty is " + Money.brief(minimum) + "."));
        else if (!pay(from, target.uuid(), amount)) from.sendMessage(Text.error("You don't have enough funds to do this."));
        else {
            Component line = Text.of(from.getName(), Text.NAME, " put a bounty of ", Text.GRAY, Money.brief(amount), Text.MONEY, " on ", Text.GRAY, target.name(), Text.NAME, ".", Text.GRAY);
            tellAll(before == 0 ? line : line.append(Text.of(" It is now ", Text.GRAY, Money.brief(before + amount), Text.MONEY, ".", Text.GRAY)));
            refresh(target.uuid());
        }
    }

    private boolean pay(Player from, UUID target, long amount) {
        boolean[] paid = new boolean[1];
        db.transaction(() -> {
            paid[0] = accounts.withdraw(from.getUniqueId(), amount);
            if (paid[0]) db.update("INSERT INTO bounties (uuid, amount) VALUES (?, ?) ON CONFLICT (uuid) DO UPDATE SET amount = amount + excluded.amount", target, amount);
        });
        return paid[0];
    }

    /** Pays the bounty on victim to killer, unless they could have arranged it. */
    void claim(Player killer, Player victim) {
        long amount = amount(victim.getUniqueId());
        if (amount == 0 || Online.isVanished(killer) || areTeammates(killer.getUniqueId(), victim.getUniqueId()) || SMPCore.get().combat().isExcepted(killer, victim)) return;
        if (isSameConnection(killer, victim)) {
            killer.sendMessage(Text.error("You don't get the bounty on " + victim.getName() + ": you both play from the same connection."));
            return;
        }
        try {
            db.transaction(() -> {
                db.update("DELETE FROM bounties WHERE uuid = ?", victim.getUniqueId());
                accounts.deposit(killer.getUniqueId(), amount);
            });
        } catch (ArithmeticException e) { // more than an account can hold, so the bounty stays
            killer.sendMessage(Text.error(e.getMessage()));
            return;
        }
        tellAll(Text.of(killer.getName(), Text.NAME, " killed ", Text.GRAY, victim.getName(), Text.NAME, " and got the bounty of ", Text.GRAY, Money.brief(amount), Text.MONEY, ".", Text.GRAY));
        refresh(victim.getUniqueId());
    }

    private static boolean isSameConnection(Player a, Player b) {
        var from = a.getAddress();
        var other = b.getAddress();
        return from != null && other != null && from.getAddress().equals(other.getAddress());
    }

    private static boolean areTeammates(UUID a, UUID b) {
        Team team = SMPCore.get().teams().teamOf(a);
        return team != null && team.has(b);
    }

    /** The card that shows when somebody points at their name in chat. */
    private static void refresh(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) SMPCore.get().cards().update(player);
    }

    private static void tellAll(Component message) {
        for (Player player : Bukkit.getOnlinePlayers()) SMPCore.get().effects().alert(player.getUniqueId(), Setting.BOUNTY_ALERTS, message);
    }
}
