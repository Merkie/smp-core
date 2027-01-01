package tools.archers.smpcore.economy;

import java.util.Collection;
import java.util.UUID;
import tools.archers.smpcore.Database;

/**
 * People who don't exist, made up by another plugin: to fill a new server's market, for example. Each has
 * a row in players with npc = 1, so leaderboards, /bal and the stats pages show them like anybody else.
 * What must go to a real person (a prize, a list of players for staff) has to ask for npc = 0.
 */
public final class Npcs {
    /** One NPC's row. Money is in cents, playtime in seconds. */
    public record Row(UUID uuid, String name, long balance, long firstJoin, long lastSeen, long playtime, long kills, long deaths,
                      long mobsKilled, long blocksPlaced, long blocksBroken, long sold, long spent) {}

    private final Database db;

    public Npcs(Database db) {
        this.db = db;
    }

    /** Writes these rows over what they had. Never touches a real player, even one with the same UUID. */
    public void save(Collection<Row> rows) {
        db.transaction(() -> rows.forEach(row -> db.update(
            "INSERT INTO players (uuid, name, balance, first_join, last_seen, playtime, kills, deaths, mobs_killed, blocks_placed, blocks_broken, money_sold, money_spent, npc) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1) ON CONFLICT (uuid) DO UPDATE SET name = excluded.name, balance = excluded.balance, "
                + "first_join = excluded.first_join, last_seen = excluded.last_seen, playtime = excluded.playtime, kills = excluded.kills, deaths = excluded.deaths, "
                + "mobs_killed = excluded.mobs_killed, blocks_placed = excluded.blocks_placed, blocks_broken = excluded.blocks_broken, "
                + "money_sold = excluded.money_sold, money_spent = excluded.money_spent WHERE npc = 1",
            row.uuid(), row.name(), row.balance(), row.firstJoin(), row.lastSeen(), row.playtime(), row.kills(), row.deaths(), row.mobsKilled(),
            row.blocksPlaced(), row.blocksBroken(), row.sold(), row.spent())));
    }

    /** Takes every NPC off the server's books. Returns how many there were. */
    public int clear() {
        return db.update("DELETE FROM players WHERE npc = 1");
    }

    public long count() {
        return db.number("SELECT COUNT(*) FROM players WHERE npc = 1");
    }
}
