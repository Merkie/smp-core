package tools.archers.smpcore.world;

import java.time.Duration;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.teleport.Teleports;

/**
 * The AFK area, set in /smp setup: /afk goes there, and every minute each player within afk.radius
 * of it earns afk.shards-per-minute shards, as in BagelSMP's AFK zones.
 */
public final class AfkArea {
    public Optional<Location> spot() {
        ConfigurationSection afk = SMPCore.get().getConfig().getConfigurationSection("afk");
        World world = afk == null ? null : Bukkit.getWorld(afk.getString("world", ""));
        if (world == null) return Optional.empty();
        return Optional.of(new Location(world, afk.getDouble("x"), afk.getDouble("y"), afk.getDouble("z"),
            (float) afk.getDouble("yaw"), (float) afk.getDouble("pitch")));
    }

    /** Sets the spot, or clears it with null. */
    public void set(Location spot) {
        var config = SMPCore.get().getConfig();
        config.set("afk.world", spot == null ? "" : spot.getWorld().getName());
        if (spot != null) {
            config.set("afk.x", spot.getX());
            config.set("afk.y", spot.getY());
            config.set("afk.z", spot.getZ());
            config.set("afk.yaw", spot.getYaw());
            config.set("afk.pitch", spot.getPitch());
        }
        SMPCore.get().saveConfig();
    }

    /** /afk: there after the same countdown as /home and /rtp, so it's no way out of a fight. */
    public void teleport(Player player) {
        if (spot().isEmpty()) go(player); // says that there is none
        else Teleports.countdown(player, () -> go(player));
    }

    /** There without the countdown, for portals. */
    public void go(Player player) {
        Location spot = spot().orElse(null);
        if (spot == null) {
            player.sendMessage(Text.error("There is no AFK area yet."));
            return;
        }
        if (SMPCore.get().combat().stops(player)) return;
        SMPCore.get().cupid().teleport(player, spot).thenAccept(done -> {
            if (!done) return;
            player.sendMessage(Text.of("You teleported to ", Text.GRAY, Text.smallCaps("AFK"), Names.get().shardColor(), ".", Text.GRAY));
            long perMinute = perMinute();
            player.showTitle(Title.title(Text.of(Text.smallCaps("AFK"), Names.get().shardColor()),
                Text.of("Earn " + Names.get().countInText(perMinute) + " per minute", Text.WHITE),
                Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(3), Duration.ofMillis(500))));
        });
    }

    public boolean contains(Player player) {
        Location spot = spot().orElse(null);
        double radius = SMPCore.get().getConfig().getDouble("afk.radius", 25);
        return spot != null && player.getWorld().equals(spot.getWorld()) && player.getLocation().distanceSquared(spot) <= radius * radius;
    }

    /** Pays everyone in the area. Runs once a minute. */
    public void pay() {
        Location spot = spot().orElse(null);
        long perMinute = perMinute();
        if (spot == null || perMinute <= 0) return;
        double radius = SMPCore.get().getConfig().getDouble("afk.radius", 25);
        for (Player player : spot.getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(spot) <= radius * radius) {
                long mult = SMPCore.get().shardBoosters().multiplier(player.getUniqueId());
                SMPCore.get().shards().add(player.getUniqueId(), Math.multiplyExact(perMinute, mult));
            }
        }
    }

    private static long perMinute() {
        return SMPCore.get().getConfig().getLong("afk.shards-per-minute", 1);
    }

    /** "world 120, 64, -30", for the setup menu. */
    public static Component describe(Location spot) {
        return Text.of(spot.getWorld().getName() + " " + spot.getBlockX() + ", " + spot.getBlockY() + ", " + spot.getBlockZ(), Text.WHITE);
    }
}
