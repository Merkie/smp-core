package tools.archers.smpcore.worn;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import tools.archers.smpcore.SMPCore;

/**
 * Somebody's game that starts showing a player turns the body the way the head looks, and leaves it there until the
 * player moves. A model sits where everybody else sees the body, so newcomers would see it up to 50 degrees off. This
 * tells them the body's direction as the head's when it adds a player who wears a model, and the head's right after.
 * The head then takes three ticks to turn, which is over before the game has drawn the place. Needs PacketEvents.
 */
public final class FirstLook implements PacketListener, Listener {
    private record Meeting(UUID viewer, int player) {}

    private final WornModels worn;
    /** Written by the server right before it sends the packet, and read on network threads. */
    private final Map<Meeting, Float> bodies = new ConcurrentHashMap<>();

    private FirstLook(WornModels worn) {
        this.worn = worn;
    }

    /** Call after the models' own listeners are registered: they decide first which way the body faces. */
    public static void register(SMPCore plugin) {
        FirstLook look = new FirstLook(plugin.worn());
        PacketEvents.getAPI().getEventManager().registerListener(look, PacketListenerPriority.HIGHEST);
        plugin.getServer().getPluginManager().registerEvents(look, plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSeen(PlayerTrackEntityEvent event) {
        // In a vehicle, the game turns the body by itself
        if (event.getEntity() instanceof Player player && !player.isInsideVehicle() && worn.wearsAny(player)) {
            bodies.put(new Meeting(event.getPlayer().getUniqueId(), player.getEntityId()), worn.body(player));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        bodies.keySet().removeIf(meeting -> meeting.viewer.equals(event.getPlayer().getUniqueId()));
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (bodies.isEmpty() || event.getPacketType() != PacketType.Play.Server.SPAWN_ENTITY) return;
        var packet = new WrapperPlayServerSpawnEntity(event);
        Float body = bodies.remove(new Meeting(event.getUser().getUUID(), packet.getEntityId()));
        if (body == null || Math.abs(ClientBody.wrap(packet.getHeadYaw() - body)) < 2) return;
        // A copy, because cancelling frees this packet's own buffer. Both go in its place, so that they stay in the same bundle
        var add = new WrapperPlayServerSpawnEntity(packet.getEntityId(), packet.getUUID(), packet.getEntityType(), packet.getPosition(),
            packet.getPitch(), packet.getYaw(), body, packet.getData(), packet.getVelocity());
        event.setCancelled(true);
        event.getUser().writePacketSilently(add);
        event.getUser().writePacketSilently(new WrapperPlayServerEntityHeadLook(packet.getEntityId(), packet.getHeadYaw()));
    }
}
