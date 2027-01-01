package tools.archers.smpcore.economy;

import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Database;

/** Player rows: balance (cents), name, and the totals the leaderboards and stats pages show. */
public final class Accounts {
    public record Account(UUID uuid, String name) {}

    private final Database db;
    private final LongSupplier startingBalance;

    /** startingBalance is read when a new player joins, so /smp setup changes apply at once. */
    public Accounts(Database db, LongSupplier startingBalance) {
        this.db = db;
        this.startingBalance = startingBalance;
    }

    /** Creates the row on first join and keeps the name current. */
    public void joined(Player player) {
        long now = System.currentTimeMillis();
        db.update(
            "INSERT INTO players (uuid, name, balance, first_join, last_seen) VALUES (?, ?, ?, ?, ?) "
                + "ON CONFLICT (uuid) DO UPDATE SET name = excluded.name, last_seen = excluded.last_seen",
            player.getUniqueId(), player.getName(), startingBalance.getAsLong(), now, now);
    }

    public void seen(UUID uuid) {
        db.update("UPDATE players SET last_seen = ? WHERE uuid = ?", System.currentTimeMillis(), uuid);
    }

    public boolean exists(UUID uuid) {
        return db.number("SELECT COUNT(*) FROM players WHERE uuid = ?", uuid) > 0;
    }

    /** Creates a row for a player who has never joined (for Vault and plugins that pay them). */
    public void create(UUID uuid, String name) {
        long now = System.currentTimeMillis();
        db.update("INSERT OR IGNORE INTO players (uuid, name, balance, first_join, last_seen) VALUES (?, ?, ?, ?, ?)",
            uuid, name == null ? uuid.toString().substring(0, 8) : name, startingBalance.getAsLong(), now, now);
    }

    public long balance(UUID uuid) {
        return db.number("SELECT balance FROM players WHERE uuid = ?", uuid);
    }

    public void deposit(UUID uuid, long cents) {
        nonnegative(cents);
        if (db.update("UPDATE players SET balance = balance + ? WHERE uuid = ? AND balance <= ?", cents, uuid, Long.MAX_VALUE - cents) != 1) {
            throw new ArithmeticException("That balance would exceed the supported amount.");
        }
    }

    /** Takes the amount only if the balance covers it. */
    public boolean withdraw(UUID uuid, long cents) {
        nonnegative(cents);
        return db.update("UPDATE players SET balance = balance - ? WHERE uuid = ? AND balance >= ?", cents, uuid, cents) == 1;
    }

    public void set(UUID uuid, long cents) {
        nonnegative(cents);
        db.update("UPDATE players SET balance = ? WHERE uuid = ?", cents, uuid);
    }

    /** Money earned through /sell and order deliveries. */
    public void addSold(UUID uuid, long cents) {
        nonnegative(cents);
        db.update("UPDATE players SET money_sold = CASE WHEN money_sold > ? THEN ? ELSE money_sold + ? END WHERE uuid = ?", Long.MAX_VALUE - cents, Long.MAX_VALUE, cents, uuid);
    }

    /** Money spent on auctions and orders. */
    public void addSpent(UUID uuid, long cents) {
        nonnegative(cents);
        db.update("UPDATE players SET money_spent = CASE WHEN money_spent > ? THEN ? ELSE money_spent + ? END WHERE uuid = ?", Long.MAX_VALUE - cents, Long.MAX_VALUE, cents, uuid);
    }

    private static void nonnegative(long amount) {
        if (amount < 0) throw new IllegalArgumentException("Amount cannot be negative.");
    }

    /** A player who has joined before, by name, ignoring case. */
    public Optional<Account> find(String name) {
        return db.first("SELECT uuid, name FROM players WHERE name = ? COLLATE NOCASE ORDER BY last_seen DESC LIMIT 1",
            r -> new Account(UUID.fromString(r.getString(1)), r.getString(2)), name);
    }

    public String name(UUID uuid) {
        return db.first("SELECT name FROM players WHERE uuid = ?", r -> r.getString(1), uuid).orElse("?");
    }

    /** Everybody who has played here, without NPCs: the suggestions of admin commands. */
    public java.util.List<String> names() {
        return db.query("SELECT name FROM players WHERE npc = 0 ORDER BY name COLLATE NOCASE", r -> r.getString(1));
    }
}
