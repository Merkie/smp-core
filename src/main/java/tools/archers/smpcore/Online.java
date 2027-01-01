package tools.archers.smpcore;

import java.util.Collection;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import tools.archers.smpcore.settings.Setting;

/**
 * Who is online, as somebody else may know it. Look players up by name here, never with Bukkit.getPlayer: a vanished
 * player must get the same answer as one who isn't there.
 */
public final class Online {
    private static Predicate<Player> vanished = player -> false;

    private Online() {}

    /** For a plugin with a vanish: who is hidden from ordinary players. It also has to hide them with hidePlayer. */
    public static void vanished(Predicate<Player> test) {
        vanished = test;
    }

    public static boolean isVanished(Player player) {
        return vanished.test(player);
    }

    /** Whether viewer may know that player is online. */
    public static boolean knows(CommandSender viewer, Player player) {
        if (!(viewer instanceof Player from) || from.equals(player) || from.canSee(player)) return true;
        // With Player Visibility off they see nobody, and still know who is online
        return !SMPCore.get().settings().on(from, Setting.PLAYER_VISIBILITY) && !isVanished(player);
    }

    /** The online player with this name, or null if there is none or viewer can't know of them. */
    public static Player find(CommandSender viewer, String name) {
        return known(viewer, Bukkit.getPlayerExact(name));
    }

    public static Player find(CommandSender viewer, UUID uuid) {
        return known(viewer, Bukkit.getPlayer(uuid));
    }

    /** How many of these players viewer may know of. */
    public static long count(CommandSender viewer, Collection<Player> players) {
        return players.stream().filter(player -> knows(viewer, player)).count();
    }

    private static Player known(CommandSender viewer, Player player) {
        return player != null && knows(viewer, player) ? player : null;
    }
}
