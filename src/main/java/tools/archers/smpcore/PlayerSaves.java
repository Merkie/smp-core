package tools.archers.smpcore;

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
    /** How long {@link #soon} waits, so that several trades in a row are one write. */
    private static final long WAIT = 1000;
    /** Players to write and when, the first one first. */
    private static final Map<UUID, Long> WAITING = new LinkedHashMap<>();

    private PlayerSaves() {}

    /** Their inventory is on disk when this returns. It takes about a millisecond. */
    public static void write(Player player) {
        WAITING.remove(player.getUniqueId());
        if (player.isOnline()) player.saveData();
    }

    /** For single valuable things that end up in the database, such as an auction or a spawner: at once, every time. */
    public static void now(Player player) {
        write(player);
    }

    /** For trades that players make many of: /sell, /shop. Within about a second. */
    public static void soon(Player player) {
        WAITING.putIfAbsent(player.getUniqueId(), System.currentTimeMillis() + WAIT);
    }

    /** Every few ticks: writes one waiting player at most, however many are trading. */
    static void tick() {
        long now = System.currentTimeMillis();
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
