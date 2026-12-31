package tools.archers.smpcore.admin;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.settings.Settings;

/**
 * The + rank given with /smp plus or by another plugin, for good or until a time. Players who have it
 * get the smpcore.plus permission while online, so the perks (and other plugins) check one permission
 * whether it came from here or a permissions plugin.
 */
public final class Plus implements Listener {
    /** What {@link #until} says for a rank without an end. */
    public static final long FOREVER = Long.MAX_VALUE;

    private final Plugin plugin;
    private final Database db;
    private final Map<UUID, PermissionAttachment> attached = new HashMap<>();
    /** When each online player's rank ends, for those that do. */
    private final Map<UUID, Long> ending = new HashMap<>();

    public Plus(Plugin plugin, Database db) {
        this.plugin = plugin;
        this.db = db;
    }

    public boolean granted(UUID uuid) {
        return until(uuid) > System.currentTimeMillis();
    }

    /** When their rank from here ends or ended, in milliseconds since 1970: FOREVER if it doesn't, 0 if they have none. */
    public long until(UUID uuid) {
        return db.first("SELECT expires FROM plus WHERE uuid = ?", r -> r.getLong(1), uuid).map(at -> at == 0 ? FOREVER : at).orElse(0L);
    }

    /** Gives it for good. Returns false if they already had it for good. */
    public boolean grant(UUID uuid) {
        return grantUntil(uuid, FOREVER);
    }

    /** Gives it until a time. Never shortens one that lasts longer: returns false then, or if the time is over. */
    public boolean grantUntil(UUID uuid, long millis) {
        if (millis <= Math.max(until(uuid), System.currentTimeMillis())) return false;
        db.update("INSERT INTO plus (uuid, granted, expires) VALUES (?, ?, ?) ON CONFLICT (uuid) DO UPDATE SET expires = excluded.expires",
            uuid, System.currentTimeMillis(), millis == FOREVER ? 0 : millis);
        Player player = Bukkit.getServer() == null ? null : Bukkit.getPlayer(uuid);
        if (player != null) attach(player);
        return true;
    }

    /**
     * Adds bought time, to what they still have or from now. Returns false if they have it for good.
     * For time that doesn't add up, such as a vote's day, use grantUntil.
     */
    public boolean extend(UUID uuid, Duration time) {
        long from = Math.max(until(uuid), System.currentTimeMillis());
        return from != FOREVER && grantUntil(uuid, Math.addExact(from, time.toMillis()));
    }

    /** Returns false if they didn't have it from here. */
    public boolean revoke(UUID uuid) {
        boolean removed = db.update("DELETE FROM plus WHERE uuid = ?", uuid) == 1;
        ending.remove(uuid);
        PermissionAttachment attachment = attached.remove(uuid);
        if (attachment != null) attachment.remove();
        return removed;
    }

    /** "Archer", or "Archer (3d 4h)" for one that ends: everyone granted + here, by name. */
    public List<String> names() {
        long now = System.currentTimeMillis();
        return db.query("SELECT p.name, plus.expires FROM plus JOIN players p ON p.uuid = plus.uuid WHERE plus.expires = 0 OR plus.expires > ? ORDER BY p.name COLLATE NOCASE",
            r -> r.getString(1) + (r.getLong(2) == 0 ? "" : " (" + Text.duration(Duration.ofMillis(r.getLong(2) - now)) + ")"), now);
    }

    /** How long an online player's rank still lasts, or empty if they have none from here or it has no end. */
    public Optional<Duration> left(Player player) {
        return Optional.ofNullable(ending.get(player.getUniqueId())).map(at -> Duration.ofMillis(Math.max(0, at - System.currentTimeMillis())));
    }

    private void attach(Player player) {
        UUID uuid = player.getUniqueId();
        long until = until(uuid);
        if (until == FOREVER) ending.remove(uuid);
        else ending.put(uuid, until);
        if (!attached.containsKey(uuid)) attached.put(uuid, player.addAttachment(plugin, Settings.PLUS_PERMISSION, true));
    }

    /** Every second: takes it from online players whose time is over. */
    public void expire() {
        long now = System.currentTimeMillis();
        for (UUID uuid : List.copyOf(ending.keySet())) if (ending.get(uuid) <= now) end(uuid);
    }

    private void end(UUID uuid) {
        revoke(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) player.sendMessage(Text.of("Your ", Text.GRAY).append(SMPCore.get().brand().plus()).append(Text.of(" has ended.", Text.GRAY)));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        long until = until(player.getUniqueId());
        if (until > System.currentTimeMillis()) attach(player);
        else if (until > 0) SMPCore.later(() -> { // under the join message
            if (player.isOnline() && !granted(player.getUniqueId())) end(player.getUniqueId());
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        attached.remove(event.getPlayer().getUniqueId());
        ending.remove(event.getPlayer().getUniqueId());
    }

    /** After /reload, for players already online. */
    public void attachOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) if (granted(player.getUniqueId())) attach(player);
    }
}
