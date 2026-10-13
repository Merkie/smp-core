package tools.archers.smpcore.world;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Hopper;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;
import tools.archers.smpcore.SMPCore;

/**
 * Hoppers move up to hoppers.items-per-transfer items each cycle instead of one (12 by default, like
 * the faster-hoppers mod: 30 items a second instead of 2.5). The 8-tick cooldown stays vanilla.
 * <p>
 * When a hopper block pushes or pulls an item, the next tick runs the server's own one-item move
 * again, up to 11 more times or until it moves nothing. So furnace slots, sided containers,
 * partial stacks and other plugins cancelling the move all work as usual. Picking up items from the
 * ground and hopper minecarts stay vanilla. The server's hopper code is reached by reflection, so
 * an unknown server version turns this off with a warning instead of failing.
 */
public final class FastHoppers implements Listener {
    private final Set<Block> pushed = new LinkedHashSet<>();
    private final Set<Block> pulled = new LinkedHashSet<>();
    private final Internals internals;
    private boolean boosting;

    private FastHoppers(Internals internals) {
        this.internals = internals;
    }

    /** The listener, or null (with a warning) if this server's hopper code isn't the expected one. */
    public static FastHoppers create() {
        try {
            return new FastHoppers(Internals.find(Bukkit.getWorlds().getFirst()));
        } catch (ReflectiveOperationException | RuntimeException e) {
            SMPCore.get().getLogger().warning("Fast hoppers are off: this server's hopper code isn't supported (" + e + ").");
            return null;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent event) {
        if (boosting) return;
        Inventory initiator = event.getInitiator();
        if (!(initiator.getHolder(false) instanceof Hopper hopper)) return; // not a hopper minecart
        if (pushed.isEmpty() && pulled.isEmpty()) Bukkit.getScheduler().runTask(SMPCore.get(), this::boost);
        (initiator.equals(event.getSource()) ? pushed : pulled).add(hopper.getBlock());
    }

    private void boost() {
        int extra = SMPCore.get().getConfig().getInt("hoppers.items-per-transfer", 12) - 1;
        boosting = true;
        try {
            if (extra > 0) {
                for (Block block : pushed) repeat(block, true, extra);
                for (Block block : pulled) repeat(block, false, extra);
            }
        } catch (ReflectiveOperationException e) {
            SMPCore.get().getLogger().warning("Fast hopper move failed: " + (e instanceof InvocationTargetException t ? t.getCause() : e));
        } finally {
            boosting = false;
            pushed.clear();
            pulled.clear();
        }
    }

    private void repeat(Block block, boolean push, int times) throws ReflectiveOperationException {
        if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4) || block.getType() != Material.HOPPER) return;
        if (!((org.bukkit.block.data.type.Hopper) block.getBlockData()).isEnabled()) return; // locked by redstone
        Object level = internals.handle.invoke(block.getWorld());
        Object pos = internals.blockPos.newInstance(block.getX(), block.getY(), block.getZ());
        Object hopper = internals.blockEntity.invoke(level, pos);
        if (!internals.hopper.isInstance(hopper)) return;
        if (push) {
            for (int i = 0; i < times; i++) if (!(boolean) internals.eject.invoke(null, level, pos, hopper)) return;
            return;
        }
        // Without a container above, a pull would pick up items from the ground instead
        Object above = internals.blockPos.newInstance(block.getX(), block.getY() + 1, block.getZ());
        if (internals.containerAt.invoke(null, level, above) == null) return;
        for (int i = 0; i < times; i++) if (!(boolean) internals.suck.invoke(null, level, hopper)) return;
    }

    /** The server's hopper methods, by their Mojang names (Paper runs with these). */
    private record Internals(Method handle, Constructor<?> blockPos, Method blockEntity, Class<?> hopper, Method eject, Method suck, Method containerAt) {
        static Internals find(World world) throws ReflectiveOperationException {
            Class<?> level = Class.forName("net.minecraft.world.level.Level");
            Class<?> pos = Class.forName("net.minecraft.core.BlockPos");
            Class<?> hopper = Class.forName("net.minecraft.world.level.block.entity.HopperBlockEntity");
            Method eject = hopper.getDeclaredMethod("ejectItems", level, pos, hopper);
            eject.setAccessible(true);
            return new Internals(world.getClass().getMethod("getHandle"), pos.getConstructor(int.class, int.class, int.class),
                level.getMethod("getBlockEntity", pos), hopper, eject,
                hopper.getMethod("suckInItems", level, Class.forName("net.minecraft.world.level.block.entity.Hopper")),
                hopper.getMethod("getContainerAt", level, pos));
        }
    }
}
