package tools.archers.smpcore.teleport;

import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;

/** BagelSMP moves you a few seconds after an accepted /tpa or a /home, with no countdown shown. */
public final class Teleports {
    private Teleports() {}

    /** Teleports the player to where (looked up when the time comes; null skips it) after teleport-delay-seconds. */
    public static void later(Player player, Supplier<Location> where) {
        long ticks = Math.max(1, SMPCore.get().getConfig().getLong("teleport-delay-seconds", 5) * 20);
        Bukkit.getScheduler().runTaskLater(SMPCore.get(), () -> {
            Location to = where.get();
            if (player.isOnline() && to != null) player.teleportAsync(to);
        }, ticks);
    }
}
