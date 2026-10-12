package tools.archers.smpcore.economy;

import java.util.UUID;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Money;

/** Shards, BagelSMP's second currency: earned in the AFK area, spent in the Shard Shop. Whole numbers. */
public final class Shards {
    private final Database db;

    public Shards(Database db) {
        this.db = db;
    }

    public long balance(UUID uuid) {
        return db.number("SELECT amount FROM shards WHERE uuid = ?", uuid);
    }

    public void add(UUID uuid, long amount) {
        db.update("INSERT INTO shards (uuid, amount) VALUES (?, ?) ON CONFLICT (uuid) DO UPDATE SET amount = amount + excluded.amount", uuid, amount);
    }

    /** Takes the amount only if the balance covers it. */
    public boolean take(UUID uuid, long amount) {
        return db.update("UPDATE shards SET amount = amount - ? WHERE uuid = ? AND amount >= ?", amount, uuid, amount) == 1;
    }

    public void set(UUID uuid, long amount) {
        db.update("INSERT INTO shards (uuid, amount) VALUES (?, ?) ON CONFLICT (uuid) DO UPDATE SET amount = excluded.amount", uuid, amount);
    }

    /** "★1.2K", as /shards shows it. */
    public static String format(long shards) {
        return "★" + Money.number(shards);
    }
}
