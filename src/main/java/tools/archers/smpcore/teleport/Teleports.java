package tools.archers.smpcore.teleport;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;

/**
 * BagelSMP's teleport countdown for /tpa, /home, /rtp and /afk: "Teleporting in 5s" above the hotbar,
 * counting down each second. Moving cancels it ("Teleport cancelled because you moved.").
 */
public final class Teleports {
    /** How far the player can drift (pushed, turning in place) before it counts as moving. */
    private static final double MOVE_LIMIT_SQUARED = 0.5 * 0.5;

    private static final Map<UUID, BukkitTask> counting = new ConcurrentHashMap<>();

    private Teleports() {}

    /**
     * Counts down teleport-delay-seconds, then runs go. Starting another countdown replaces this
     * one; quitting, dying or being hit ends it without running go. Nobody gets one in a fight.
     */
    public static void countdown(Player player, Runnable go) {
        if (SMPCore.get().combat().stops(player)) return;
        int seconds = (int) Math.max(0, SMPCore.get().getConfig().getLong("teleport-delay-seconds", 5));
        stop(player);
        if (seconds == 0) {
            go.run();
            return;
        }
        Location start = player.getLocation();
        UUID uuid = player.getUniqueId();
        int[] ticks = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(SMPCore.get(), () -> {
            if (!player.isOnline() || player.isDead()) {
                end(uuid, task[0]);
                return;
            }
            Location now = player.getLocation();
            if (now.getWorld() != start.getWorld() || now.distanceSquared(start) > MOVE_LIMIT_SQUARED) {
                end(uuid, task[0]);
                SMPCore.get().effects().tell(player, Text.of("Teleport cancelled because you moved.", Text.RED));
                return;
            }
            if (ticks[0] == seconds * 20) {
                end(uuid, task[0]);
                go.run();
                return;
            }
            if (ticks[0] % 20 == 0) {
                player.sendActionBar(Text.of("Teleporting in ", Text.GRAY, (seconds - ticks[0] / 20) + "s", Text.NAME));
            }
            ticks[0]++;
        }, 0, 1);
        counting.put(uuid, task[0]);
    }

    /** Ends the player's countdown, if any, without teleporting. */
    public static void stop(Player player) {
        BukkitTask task = counting.remove(player.getUniqueId());
        if (task != null) task.cancel();
    }

    /** Ends the player's countdown and tells them why. Nothing happens if there is none. */
    public static void cancel(Player player, String why) {
        if (!counting.containsKey(player.getUniqueId())) return;
        stop(player);
        SMPCore.get().effects().tell(player, Text.of(why, Text.RED));
    }

    public static void stopAll() {
        counting.values().forEach(BukkitTask::cancel);
        counting.clear();
    }

    private static void end(UUID uuid, BukkitTask task) {
        task.cancel();
        counting.remove(uuid, task);
    }
}
