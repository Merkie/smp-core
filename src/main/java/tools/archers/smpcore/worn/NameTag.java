package tools.archers.smpcore.worn;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;

/**
 * The name above somebody who wears a model. The game hides the name of a player whom anything rides, so an empty display
 * rides along and has the name instead: the game draws it as it draws a player's, also behind walls and while sneaking.
 */
final class NameTag {
    /** From further away, the game doesn't show the name of somebody who sneaks. */
    private static final double SNEAKING_RANGE = 32;

    private final Plugin plugin;
    private final Player player;
    private final TextDisplay display;

    NameTag(Plugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        display = player.getWorld().spawn(player.getLocation(), TextDisplay.class, display -> {
            display.setPersistent(false);
            display.setBackgroundColor(Color.fromARGB(0));
            display.customName(Component.text(player.getName()));
            display.setCustomNameVisible(true);
            display.setSneaking(player.isSneaking());
        });
        player.hideEntity(plugin, display);
        player.addPassenger(display);
    }

    void tick() {
        display.setSneaking(player.isSneaking());
    }

    /** Hides it from who shouldn't see a name there, or already does. */
    void syncTo(Player viewer) {
        boolean sees = viewer.canSee(player) && !named(viewer)
            && !(player.isSneaking() && viewer.getLocation().distanceSquared(player.getLocation()) > SNEAKING_RANGE * SNEAKING_RANGE);
        if (sees == viewer.canSee(display)) return;
        if (sees) viewer.showEntity(plugin, display);
        else viewer.hideEntity(plugin, display);
    }

    /** Whether the viewer's game takes care of the name: it does for players in a team, whatever rides them. */
    private boolean named(Player viewer) {
        return viewer.getScoreboard().getEntryTeam(player.getName()) != null;
    }

    boolean intact() {
        return display.isValid() && player.equals(display.getVehicle());
    }

    void remove() {
        display.remove();
    }
}
