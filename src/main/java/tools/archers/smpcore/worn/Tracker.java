package tools.archers.smpcore.worn;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;

/**
 * Knows in which ticks the server tells others where a player is: every second one, or right away when something about
 * the player changed. That is in the server's own code, reached by reflection. On a server where it looks different,
 * every second tick is close enough.
 */
final class Tracker {
    private static final int EVERY = 2;

    private Method handle, tracked, data, dirty;
    private Field entry, ticks, needsSync;
    private boolean works = true;

    boolean sends(Player player) {
        try {
            if (works) return ask(player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            works = false;
            SMPCore.get().getLogger().warning("Worn models may lag a little behind players who turn: this server's tracker isn't the expected one (" + e + ").");
        }
        return Bukkit.getCurrentTick() % EVERY == 0;
    }

    private boolean ask(Player player) throws ReflectiveOperationException {
        if (handle == null) handle = player.getClass().getMethod("getHandle");
        Object entity = handle.invoke(player);
        if (tracked == null) {
            tracked = entity.getClass().getMethod("moonrise$getTrackedEntity");
            data = entity.getClass().getMethod("getEntityData");
            dirty = data.getReturnType().getMethod("isDirty");
            needsSync = entity.getClass().getField("needsSync");
            entry = open(tracked.getReturnType(), "serverEntity");
            ticks = open(entry.getType(), "tickCount");
        }
        Object tracker = tracked.invoke(entity);
        if (tracker == null) return false;
        return ticks.getInt(entry.get(tracker)) % EVERY == 0 || needsSync.getBoolean(entity) || (boolean) dirty.invoke(data.invoke(entity));
    }

    private static Field open(Class<?> in, String name) throws NoSuchFieldException {
        Field field = in.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
