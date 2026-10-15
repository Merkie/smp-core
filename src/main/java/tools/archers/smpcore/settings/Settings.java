package tools.archers.smpcore.settings;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Database;

/**
 * Each player's toggles. Online players' choices are cached so chat (which runs off the server
 * thread) can read them; offline players are read from the database.
 */
public final class Settings {
    public static final String PLUS_PERMISSION = "smpcore.plus";

    private final Database db;
    private final Map<UUID, Map<Setting, Boolean>> online = new ConcurrentHashMap<>();

    public Settings(Database db) {
        this.db = db;
    }

    public boolean available(Setting setting) {
        return setting.works && (setting != Setting.WORTH_DISPLAY || Bukkit.getPluginManager().isPluginEnabled("packetevents"));
    }

    public void load(UUID uuid) {
        online.put(uuid, read(uuid));
    }

    public void unload(UUID uuid) {
        online.remove(uuid);
    }

    private Map<Setting, Boolean> read(UUID uuid) {
        Map<Setting, Boolean> choices = new EnumMap<>(Setting.class);
        for (var row : db.query("SELECT setting, enabled FROM settings WHERE uuid = ?", r -> Map.entry(r.getString(1), r.getInt(2) == 1), uuid)) {
            try {
                choices.put(Setting.valueOf(row.getKey().toUpperCase(java.util.Locale.ROOT)), row.getValue());
            } catch (IllegalArgumentException ignored) {
                // A setting from a newer or older version
            }
        }
        return Collections.unmodifiableMap(choices);
    }

    /** The player's choice, or the default. A plus-only setting is off for players without plus. */
    public boolean on(Player player, Setting setting) {
        if (setting.plusOnly && !player.hasPermission(PLUS_PERMISSION)) return false;
        return on(player.getUniqueId(), setting);
    }

    public boolean on(UUID uuid, Setting setting) {
        Map<Setting, Boolean> choices = online.get(uuid);
        if (choices == null) choices = Bukkit.isPrimaryThread() ? read(uuid) : Map.of();
        return choices.getOrDefault(setting, setting.byDefault);
    }

    public void set(UUID uuid, Setting setting, boolean enabled) {
        db.update("INSERT INTO settings (uuid, setting, enabled) VALUES (?, ?, ?) ON CONFLICT (uuid, setting) DO UPDATE SET enabled = excluded.enabled",
            uuid, setting.id(), enabled ? 1 : 0);
        if (online.containsKey(uuid)) {
            Map<Setting, Boolean> choices = new EnumMap<>(Setting.class);
            choices.putAll(online.get(uuid));
            choices.put(setting, enabled);
            online.put(uuid, Collections.unmodifiableMap(choices));
        }
    }
}
