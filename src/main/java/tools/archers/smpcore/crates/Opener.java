package tools.archers.smpcore.crates;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Plays what a player sees between using a key and getting the reward. Set one with {@link Crates#opener}. */
@FunctionalInterface
public interface Opener {
    /**
     * Shows the opening, then calls {@link Opening#finish}. The key is spent and the reward is certain:
     * SMPCore hands it over by itself if the player leaves, the server stops, this throws, or finish
     * isn't called within 30 seconds. Return false to have SMPCore play its own animation instead.
     */
    boolean open(Opening opening);

    /** Asked before the key is spent. To refuse (someone else is opening this crate), tell the player why and return false. */
    default boolean ready(Player player, CrateType crate, Location at) {
        return true;
    }
}
