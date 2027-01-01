package tools.archers.smpcore.stats;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Online;
import tools.archers.smpcore.SMPCore;

/**
 * Leaderboard numbers come from vanilla statistics (so history from before the plugin counts), copied
 * into the players table on join, quit and death, every few minutes and before leaderboards are shown.
 */
public final class Stats implements Listener {
    public record PlayerStats(UUID uuid, String name, long balance, long kills, long deaths, long mobs, long placed, long broken,
                              long playtime, long sold, long spent, long firstJoin, long lastSeen) {}

    private static final long REFRESH_MILLIS = 30_000;

    private final Database db;
    private List<Material> mined;
    private List<Material> placed;
    private long lastRefresh;

    public Stats(Database db) {
        this.db = db;
    }

    /** Copies one player's statistics into the database. Not while they are vanished: a growing playtime would show that they're here. */
    public void save(Player player) {
        if (Online.isVanished(player)) return;
        if (mined == null) probe(player);
        long broken = 0, built = 0;
        for (Material material : mined) broken += player.getStatistic(Statistic.MINE_BLOCK, material);
        for (Material material : placed) built += player.getStatistic(Statistic.USE_ITEM, material);
        db.update("UPDATE players SET kills = ?, deaths = ?, mobs_killed = ?, playtime = ?, blocks_broken = ?, blocks_placed = ?, last_seen = ? WHERE uuid = ?",
            player.getStatistic(Statistic.PLAYER_KILLS), player.getStatistic(Statistic.DEATHS), player.getStatistic(Statistic.MOB_KILLS),
            player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20, broken, built, System.currentTimeMillis(), player.getUniqueId());
    }

    /** Saves every online player, at most every 30 seconds unless forced. */
    public void saveAll(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastRefresh < REFRESH_MILLIS) return;
        lastRefresh = now;
        db.transaction(() -> Bukkit.getOnlinePlayers().forEach(this::save));
    }

    // Finds the block types that have mining and placing statistics on this server version
    private void probe(Player player) {
        mined = new ArrayList<>();
        placed = new ArrayList<>();
        for (Material material : Material.values()) {
            if (material.name().startsWith("LEGACY_") || !material.isBlock() || material.isAir()) continue;
            try {
                player.getStatistic(Statistic.MINE_BLOCK, material);
                mined.add(material);
            } catch (IllegalArgumentException ignored) {
                // No statistic for this block
            }
            if (!material.isItem()) continue;
            try {
                player.getStatistic(Statistic.USE_ITEM, material);
                placed.add(material);
            } catch (IllegalArgumentException ignored) {
                // No statistic for this item
            }
        }
    }

    public Optional<PlayerStats> of(UUID uuid) {
        return db.first("SELECT uuid, name, balance, kills, deaths, mobs_killed, blocks_placed, blocks_broken, playtime, money_sold, money_spent, first_join, last_seen "
            + "FROM players WHERE uuid = ?", r -> new PlayerStats(UUID.fromString(r.getString(1)), r.getString(2), r.getLong(3), r.getLong(4), r.getLong(5),
            r.getLong(6), r.getLong(7), r.getLong(8), r.getLong(9), r.getLong(10), r.getLong(11), r.getLong(12), r.getLong(13)), uuid);
    }

    public record Rank(UUID uuid, String name, long value) {}

    /** One page of a leaderboard, highest first, equal ones by name. {@link #rank} counts in the same order. */
    public List<Rank> page(Board board, int page, int size) {
        return db.query("SELECT uuid, name, " + board.column + " FROM players ORDER BY " + board.column + " DESC, name, uuid LIMIT ? OFFSET ?",
            r -> new Rank(UUID.fromString(r.getString(1)), r.getString(2), r.getLong(3)), size, page * size);
    }

    public long count() {
        return db.number("SELECT COUNT(*) FROM players");
    }

    /** A player's place on a board, 1 being the top. */
    public long rank(Board board, UUID uuid) {
        return db.number("SELECT COUNT(*) FROM players p JOIN players me ON me.uuid = ? WHERE p." + board.column + " > me." + board.column
            + " OR (p." + board.column + " = me." + board.column + " AND (p.name, p.uuid) < (me.name, me.uuid))", uuid) + 1;
    }

    public long value(Board board, UUID uuid) {
        return db.number("SELECT " + board.column + " FROM players WHERE uuid = ?", uuid);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        save(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        save(event.getPlayer());
    }

    /** So that the kill and the death show in both sidebars now. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player dead = event.getPlayer(), killer = dead.getKiller();
        // The game counts them after this event
        SMPCore.later(() -> {
            save(dead);
            if (killer != null && killer != dead) save(killer);
        });
    }
}
