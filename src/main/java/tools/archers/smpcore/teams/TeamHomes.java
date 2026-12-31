package tools.archers.smpcore.teams;

import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.homes.Homes;
import tools.archers.smpcore.teleport.Teleports;

/** One persistent shared home per team. Only the leader can move or delete it. */
public final class TeamHomes {
    private final Database db;
    TeamHomes(Database db) { this.db = db; }

    public Optional<Location> get(Team team) {
        return db.first("SELECT world, x, y, z, yaw, pitch FROM team_homes WHERE team = ?", r -> {
            var world = Bukkit.getWorld(r.getString(1));
            return new Location(world, r.getDouble(2), r.getDouble(3), r.getDouble(4), r.getFloat(5), r.getFloat(6));
        }, team.id()).filter(at -> at.getWorld() != null);
    }

    public void set(Player player) {
        Team team = leading(player);
        Location at = player.getLocation();
        if (Homes.isBlocked(at.getWorld())) throw new IllegalArgumentException(Homes.NOT_HERE);
        db.update("INSERT INTO team_homes (team, world, x, y, z, yaw, pitch) VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (team) DO UPDATE SET world = excluded.world, x = excluded.x, y = excluded.y, z = excluded.z, yaw = excluded.yaw, pitch = excluded.pitch",
            team.id(), at.getWorld().getName(), at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
        player.sendMessage(Text.of("Team home set.", Text.GRAY));
    }

    public void delete(Player player) {
        delete(leading(player));
        player.sendMessage(Text.of("Team home removed.", Text.GRAY));
    }

    public void delete(Team team) { db.update("DELETE FROM team_homes WHERE team = ?", team.id()); }

    public void teleport(Player player) {
        Team team = SMPCore.get().teams().teamOf(player.getUniqueId());
        if (team == null || get(team).isEmpty()) {
            player.sendMessage(Text.error("Your team has no available home."));
            return;
        }
        Teleports.countdown(player, () -> {
            if (SMPCore.get().teams().teamOf(player.getUniqueId()) != team) {
                player.sendMessage(Text.error("You are no longer in that team."));
                return;
            }
            get(team).ifPresentOrElse(spot -> SMPCore.get().cupid().teleport(player, spot), () -> player.sendMessage(Text.error("Your team home is no longer available.")));
        });
    }

    private static Team leading(Player player) {
        Team team = SMPCore.get().teams().teamOf(player.getUniqueId());
        if (team == null || !team.owner().equals(player.getUniqueId())) throw new IllegalArgumentException("Only the team leader can do that.");
        return team;
    }
}
