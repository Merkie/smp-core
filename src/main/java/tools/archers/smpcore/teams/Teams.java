package tools.archers.smpcore.teams;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Online;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.settings.Setting;

/** Teams, their members and pending invites. Every change is answered with a chat message. */
public final class Teams implements Listener {
    /** Sums of members' totals, for team leaderboards and info pages. */
    public record Totals(long money, long kills, long deaths, long mobs, long placed, long broken, long playtime) {
        public long get(int stat) {
            return new long[] {kills, money, deaths, mobs, placed, broken, playtime}[stat];
        }
    }

    private record Invite(long team, long expires) {}

    private static final long INVITE_MILLIS = Duration.ofMinutes(5).toMillis();

    private final Database db;
    private final Accounts accounts;
    private final TeamHomes homes;
    private final Map<Long, Team> teams = new ConcurrentHashMap<>();
    private final Map<UUID, Team> byMember = new ConcurrentHashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();

    public Teams(Database db, Accounts accounts) {
        this.db = db;
        this.accounts = accounts;
        homes = new TeamHomes(db);
        for (Team team : db.load("team", "SELECT id, name, owner, created FROM teams",
            r -> new Team(r.getLong(1), r.getString(2), UUID.fromString(r.getString(3)), r.getLong(4)))) {
            teams.put(team.id, team);
        }
        db.load("team member", "SELECT uuid, team, joined FROM team_members", r -> {
            Team team = teams.get(r.getLong(2));
            UUID uuid = UUID.fromString(r.getString(1));
            if (team != null) {
                team.members.put(uuid, r.getLong(3));
                byMember.put(uuid, team);
            }
            return null;
        });
    }

    public Team teamOf(UUID uuid) {
        return byMember.get(uuid);
    }

    public TeamHomes homes() { return homes; }

    public Optional<Team> named(String name) {
        return teams.values().stream().filter(t -> t.name.equalsIgnoreCase(name)).findFirst();
    }

    public Collection<Team> all() {
        return teams.values();
    }

    public int maxMembers() {
        return SMPCore.get().getConfig().getInt("teams.max-members");
    }

    public Map<Long, Totals> totals() {
        Map<Long, Totals> totals = new HashMap<>();
        db.query("SELECT m.team, SUM(p.balance), SUM(p.kills), SUM(p.deaths), SUM(p.mobs_killed), SUM(p.blocks_placed), SUM(p.blocks_broken), SUM(p.playtime) "
            + "FROM team_members m JOIN players p ON p.uuid = m.uuid GROUP BY m.team", r -> {
            totals.put(r.getLong(1), new Totals(r.getLong(2), r.getLong(3), r.getLong(4), r.getLong(5), r.getLong(6), r.getLong(7), r.getLong(8)));
            return null;
        });
        for (Team team : teams.values()) totals.putIfAbsent(team.id, new Totals(0, 0, 0, 0, 0, 0, 0));
        return totals;
    }

    public void create(Player player, String name) {
        if (teamOf(player.getUniqueId()) != null) {
            player.sendMessage(Text.error("You are already in a team."));
        } else {
            checkName(null, name);
            long now = System.currentTimeMillis();
            long id = db.insert("INSERT INTO teams (name, owner, created) VALUES (?, ?, ?)", name, player.getUniqueId(), now);
            Team team = new Team(id, name, player.getUniqueId(), now);
            teams.put(id, team);
            add(team, player.getUniqueId());
            player.sendMessage(Text.of("You created the team ", Text.GRAY, name, Text.NAME, ". Invite players with ", Text.GRAY, "/team invite (player)", Text.accent(), ".", Text.GRAY));
        }
    }

    /** Throws if a team can't be called this. team is the one that gets a new name, or null for a new team. */
    public void checkName(Team team, String name) {
        if (!name.matches("[A-Za-z0-9_]{3,16}")) throw new IllegalArgumentException("Team names are 3-16 letters, numbers or underscores.");
        // The same letters in another case are fine for the team that has them
        if (named(name).filter(other -> other != team).isPresent() || team != null && team.name.equals(name)) throw new IllegalArgumentException("A team with that name already exists.");
    }

    public void rename(Team team, String name) {
        checkName(team, name);
        String before = team.name;
        db.update("UPDATE teams SET name = ? WHERE id = ?", name, team.id);
        team.name = name;
        tell(team, Text.of("Your team ", Text.GRAY, before, Text.NAME, " is now called ", Text.GRAY, name, Text.NAME, ".", Text.GRAY));
    }

    public void invite(Player leader, String targetName) {
        Team team = leading(leader);
        if (team == null) return;
        Player target = Online.find(leader, targetName);
        if (target == null) {
            leader.sendMessage(Text.error("That player isn't online."));
        } else if (SMPCore.get().ignores().refuses(target, leader)) {
            return;
        } else if (teamOf(target.getUniqueId()) != null) {
            leader.sendMessage(Text.error(target.getName() + " is already in a team."));
        } else if (!SMPCore.get().settings().on(target, Setting.TEAM_INVITES)) {
            leader.sendMessage(Text.error(target.getName() + " has team invites turned off."));
        } else if (team.size() >= maxMembers()) {
            leader.sendMessage(Text.error("Your team is full."));
        } else {
            invites.put(target.getUniqueId(), new Invite(team.id, System.currentTimeMillis() + INVITE_MILLIS));
            leader.sendMessage(Text.of("You invited ", Text.GRAY, target.getName(), Text.NAME, " to your team.", Text.GRAY));
            target.sendMessage(Text.of(leader.getName(), Text.NAME, " invited you to join ", Text.GRAY, team.name, Text.NAME, ". ", Text.GRAY)
                .append(Component.text("[Click to join]", Text.MONEY).clickEvent(ClickEvent.runCommand("/team join " + team.name))));
        }
    }

    public void join(Player player, String name) {
        Optional<Team> found = named(name);
        Invite invite = invites.get(player.getUniqueId());
        if (teamOf(player.getUniqueId()) != null) {
            player.sendMessage(Text.error("You are already in a team."));
        } else if (found.isEmpty()) {
            player.sendMessage(Text.error("That team doesn't exist."));
        } else if (invite == null || invite.team != found.get().id || invite.expires < System.currentTimeMillis()) {
            player.sendMessage(Text.error("You need an invite to join " + found.get().name + "."));
        } else if (found.get().size() >= maxMembers()) {
            player.sendMessage(Text.error("That team is full."));
        } else {
            invites.remove(player.getUniqueId());
            add(found.get(), player.getUniqueId());
            tell(found.get(), Text.of(player.getName(), Text.NAME, " joined the team.", Text.GRAY));
        }
    }

    public void leave(Player player) {
        Team team = teamOf(player.getUniqueId());
        if (team == null) {
            player.sendMessage(Text.error("You are not in a team."));
        } else if (team.owner.equals(player.getUniqueId())) {
            player.sendMessage(Text.error("Leaders can't leave. Use /team transfer (player) or /team disband."));
        } else {
            remove(team, player.getUniqueId());
            player.sendMessage(Text.of("You left ", Text.GRAY, team.name, Text.NAME, ".", Text.GRAY));
            tell(team, Text.of(player.getName(), Text.NAME, " left the team.", Text.GRAY));
        }
    }

    public void kick(Player leader, String name) {
        Team team = leading(leader);
        if (team == null) return;
        UUID target = member(team, name);
        if (target == null) {
            leader.sendMessage(Text.error("That player isn't in your team."));
        } else if (target.equals(leader.getUniqueId())) {
            leader.sendMessage(Text.error("You can't kick yourself."));
        } else {
            kick(team, target);
        }
    }

    public void kick(Team team, UUID target) {
        if (!team.has(target)) throw new IllegalArgumentException("That player isn't in the team.");
        if (team.owner.equals(target)) throw new IllegalArgumentException("Transfer leadership before removing the leader.");
        remove(team, target);
        tell(team, Text.of(accounts.name(target), Text.NAME, " was kicked from the team.", Text.GRAY));
        Player kicked = Bukkit.getPlayer(target);
        if (kicked != null) kicked.sendMessage(Text.of("You were kicked from ", Text.GRAY, team.name, Text.NAME, ".", Text.GRAY));
    }

    public void transfer(Player leader, String name) {
        Team team = leading(leader);
        if (team == null) return;
        UUID target = member(team, name);
        if (target == null || target.equals(leader.getUniqueId())) {
            leader.sendMessage(Text.error("That player isn't in your team."));
            return;
        }
        transfer(team, target);
    }

    public void transfer(Team team, UUID target) {
        if (!team.has(target)) throw new IllegalArgumentException("That player isn't in the team.");
        db.update("UPDATE teams SET owner = ? WHERE id = ?", target, team.id);
        team.owner = target;
        tell(team, Text.of(accounts.name(target), Text.NAME, " now leads the team.", Text.GRAY));
    }

    public void disband(Player leader) {
        Team team = leading(leader);
        if (team == null) return;
        disband(team);
    }

    public void disband(Team team) {
        tell(team, Text.of(team.name, Text.NAME, " was disbanded.", Text.GRAY));
        db.update("DELETE FROM teams WHERE id = ?", team.id);
        team.members.keySet().forEach(uuid -> {
            byMember.remove(uuid);
            SMPCore.get().settings().set(uuid, Setting.TEAM_CHAT, false);
        });
        teams.remove(team.id);
        invites.values().removeIf(invite -> invite.team == team.id);
    }

    /** Sends a message to the sender's team. */
    public void chat(Player player, String message) {
        Team team = teamOf(player.getUniqueId());
        if (team == null) {
            player.sendMessage(Text.error("You are not in a team."));
            return;
        }
        Component line = Text.of("[Team] ", Text.NAME, player.getName(), Text.WHITE, ": ", Text.GRAY, message, Text.WHITE);
        for (UUID uuid : team.members.keySet()) {
            Player member = Bukkit.getPlayer(uuid);
            if (member != null && !SMPCore.get().ignores().isIgnoring(member, player)) member.sendMessage(line);
        }
    }

    /** Team members can't hurt each other unless friendly fire is on. */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (SMPCore.get().getConfig().getBoolean("teams.friendly-fire") || !(event.getEntity() instanceof Player victim)) return;
        Player attacker = event.getDamager() instanceof Player p ? p
            : event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player p ? p : null;
        if (attacker == null || attacker == victim) return;
        Team team = teamOf(attacker.getUniqueId());
        if (team != null && team.has(victim.getUniqueId())) event.setCancelled(true);
    }

    private Team leading(Player player) {
        Team team = teamOf(player.getUniqueId());
        if (team == null) player.sendMessage(Text.error("You are not in a team."));
        else if (!team.owner.equals(player.getUniqueId())) player.sendMessage(Text.error("Only the team leader can do that."));
        else return team;
        return null;
    }

    private UUID member(Team team, String name) {
        for (UUID uuid : team.members.keySet()) if (accounts.name(uuid).equalsIgnoreCase(name)) return uuid;
        return null;
    }

    private void add(Team team, UUID uuid) {
        long now = System.currentTimeMillis();
        db.update("INSERT INTO team_members (uuid, team, joined) VALUES (?, ?, ?)", uuid, team.id, now);
        team.members.put(uuid, now);
        byMember.put(uuid, team);
    }

    private void remove(Team team, UUID uuid) {
        db.update("DELETE FROM team_members WHERE uuid = ?", uuid);
        team.members.remove(uuid);
        byMember.remove(uuid);
        SMPCore.get().settings().set(uuid, Setting.TEAM_CHAT, false);
    }

    private static void tell(Team team, Component message) {
        for (UUID uuid : team.members.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) player.sendMessage(message);
        }
    }

    public List<String> memberNames(Team team) {
        List<String> names = new ArrayList<>();
        for (UUID uuid : team.members.keySet()) names.add(accounts.name(uuid));
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public static String display(Team team) {
        return team.name.toUpperCase(Locale.ROOT);
    }
}
