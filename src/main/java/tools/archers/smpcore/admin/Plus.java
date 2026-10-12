package tools.archers.smpcore.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import tools.archers.smpcore.settings.Settings;

/**
 * The + rank given with /smp plus. Granted players get the smpcore.plus permission while online, so
 * the perks (and other plugins) check one permission whether it came from here or a permissions plugin.
 */
public final class Plus implements Listener {
    private final Plugin plugin;
    private final Database db;
    private final Map<UUID, PermissionAttachment> attached = new HashMap<>();

    public Plus(Plugin plugin, Database db) {
        this.plugin = plugin;
        this.db = db;
    }

    public boolean granted(UUID uuid) {
        return db.number("SELECT COUNT(*) FROM plus WHERE uuid = ?", uuid) > 0;
    }

    /** Returns false if they already had it. */
    public boolean grant(UUID uuid) {
        boolean added = db.update("INSERT OR IGNORE INTO plus (uuid, granted) VALUES (?, ?)", uuid, System.currentTimeMillis()) == 1;
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) attach(player);
        return added;
    }

    /** Returns false if they didn't have it from here. */
    public boolean revoke(UUID uuid) {
        boolean removed = db.update("DELETE FROM plus WHERE uuid = ?", uuid) == 1;
        PermissionAttachment attachment = attached.remove(uuid);
        if (attachment != null) attachment.remove();
        return removed;
    }

    /** Names of everyone granted + here, by name. */
    public List<String> names() {
        return db.query("SELECT p.name FROM plus JOIN players p ON p.uuid = plus.uuid ORDER BY p.name COLLATE NOCASE", r -> r.getString(1));
    }

    private void attach(Player player) {
        if (!attached.containsKey(player.getUniqueId())) {
            attached.put(player.getUniqueId(), player.addAttachment(plugin, Settings.PLUS_PERMISSION, true));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        if (granted(event.getPlayer().getUniqueId())) attach(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        attached.remove(event.getPlayer().getUniqueId());
    }

    /** After /reload, for players already online. */
    public void attachOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) if (granted(player.getUniqueId())) attach(player);
    }
}
