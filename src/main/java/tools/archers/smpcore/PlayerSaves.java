package tools.archers.smpcore;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Writes players to disk after a trade between their inventory and the database. The database keeps
 * its side at once, but the game saves players only every few minutes. A crash in between would lose
 * what they bought, or give back what they sold.
 */
public final class PlayerSaves {
    /** A player who keeps trading is written once in this time. One write takes several milliseconds. */
    private static final long WAIT = 10_000;
    /** Players to write and when, the first one first. */
    private static final Map<UUID, Long> WAITING = new LinkedHashMap<>();
    /** Players written less than WAIT ago. */
    private static final Map<UUID, Long> WRITTEN = new HashMap<>();

    private PlayerSaves() {}

    /** Their inventory is on disk when this returns. */
    public static void write(Player player) {
        WAITING.remove(player.getUniqueId());
        WRITTEN.put(player.getUniqueId(), System.currentTimeMillis());
        if (player.isOnline()) player.saveData();
    }

    /** For single valuable things, such as an auction: at once, unless they were written just before. */
    public static void now(Player player) {
        if (WRITTEN.containsKey(player.getUniqueId())) soon(player);
        else write(player);
    }

    /** For trades that players make many of: /sell, /shop, deliveries, spawners. Within about ten seconds. */
    public static void soon(Player player) {
        WAITING.putIfAbsent(player.getUniqueId(), System.currentTimeMillis() + WAIT);
    }

    /** Every second: writes one waiting player at most, however many are trading. */
    static void tick() {
        long now = System.currentTimeMillis();
        WRITTEN.values().removeIf(at -> at <= now - WAIT);
        while (!WAITING.isEmpty()) {
            var next = WAITING.entrySet().iterator().next();
            if (next.getValue() > now) return;
            WAITING.remove(next.getKey());
            Player player = Bukkit.getPlayer(next.getKey());
            if (player == null) continue; // the game wrote them when they left
            write(player);
            return;
        }
    }
}
