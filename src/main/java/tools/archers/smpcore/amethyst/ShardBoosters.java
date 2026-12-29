package tools.archers.smpcore.amethyst;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.SMPCore;

/** Active Amethyst Shard Boosters (4x shard production for 24h), persisted in SQLite. */
public final class ShardBoosters {
    private final Database db;
    private final Map<UUID, Long> expires = new ConcurrentHashMap<>();

    public ShardBoosters(Database db) {
        this.db = db;
        long now = System.currentTimeMillis();
        for (var row : db.query("SELECT uuid, expires FROM shard_boosters", r -> Map.entry(UUID.fromString(r.getString(1)), r.getLong(2)))) {
            if (row.getValue() > now) expires.put(row.getKey(), row.getValue());
        }
    }

    /** Activates or extends a player's shard booster by `durationMillis`. Returns the new expiry timestamp. */
    public long activate(UUID uuid, long durationMillis) {
        long now = System.currentTimeMillis();
        long base = Math.max(now, expires.getOrDefault(uuid, 0L));
        long next = base + Math.max(0L, durationMillis);
        expires.put(uuid, next);
        db.update("INSERT INTO shard_boosters (uuid, expires) VALUES (?, ?) ON CONFLICT (uuid) DO UPDATE SET expires = excluded.expires", uuid, next);
        return next;
    }

    /** Multiplier for a player's shard earnings right now (default 4 while active, 1 otherwise). */
    public long multiplier(UUID uuid) {
        long exp = expires.getOrDefault(uuid, 0L);
        if (exp <= System.currentTimeMillis()) {
            if (exp > 0) expires.remove(uuid);
            return 1L;
        }
        return SMPCore.get() == null ? 4L : Math.max(1L, SMPCore.get().getConfig().getLong("amethyst.shard-booster-multiplier", 4));
    }

    public Duration remaining(UUID uuid) {
        long left = expires.getOrDefault(uuid, 0L) - System.currentTimeMillis();
        return left > 0 ? Duration.ofMillis(left) : Duration.ZERO;
    }
}
