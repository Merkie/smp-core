package tools.archers.smpcore.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Bed;
import org.bukkit.command.Command;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import tools.archers.smpcore.Online;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.teams.Team;
import tools.archers.smpcore.teleport.Teleports;

/**
 * The combat tag. Players who hurt each other are in a fight for combat.tag-seconds after the last hit: until it ends they
 * can't teleport or fly, and leaving the server kills them.
 */
public final class Combat implements Listener {
    /** by: who they fought last. */
    private record Tag(UUID by, long until) {}

    /** An anchor or a bed that blows up: the game doesn't say who used it. */
    private record Blast(Player by, Location at, int tick) {}

    /** How far the explosion of an anchor or a bed reaches. */
    private static final double BLAST_RANGE = 10;
    /** Kicks that are somebody's decision. The game's own ones (spam, flying, a lost connection) would be a way out of a fight. */
    private static final Set<PlayerKickEvent.Cause> DECIDED = Set.of(PlayerKickEvent.Cause.KICK_COMMAND, PlayerKickEvent.Cause.BANNED,
        PlayerKickEvent.Cause.IP_BANNED, PlayerKickEvent.Cause.WHITELIST, PlayerKickEvent.Cause.PLUGIN, PlayerKickEvent.Cause.RESTART_COMMAND);

    private final Map<UUID, Tag> tags = new HashMap<>();
    private final Set<UUID> kicked = new HashSet<>();
    private final List<BiPredicate<Player, Player>> elsewhere = new ArrayList<>();
    private Blast blast;

    /** For a plugin with duels: fights between these two are its own, so they tag nobody and pay no bounty. */
    public void except(BiPredicate<Player, Player> fight) {
        elsewhere.add(fight);
    }

    /** Whether this fight is one that another plugin handles. */
    public boolean isExcepted(Player a, Player b) {
        return elsewhere.stream().anyMatch(fight -> fight.test(a, b));
    }

    public boolean isTagged(Player player) {
        return left(player) > 0;
    }

    /** Seconds until they are out of the fight, or 0. */
    public long left(Player player) {
        Tag tag = tags.get(player.getUniqueId());
        return tag == null ? 0 : seconds(tag.until - System.currentTimeMillis());
    }

    /** Rounded up, so that it never shows 0 while it still counts. */
    static long seconds(long millis) {
        return millis <= 0 ? 0 : (millis + 999) / 1000;
    }

    /** Whether they are in a fight; tells them that this has to wait if so. Ask it wherever somebody could get away. */
    public boolean stops(Player player) {
        long left = left(player);
        if (left == 0) return false;
        player.sendMessage(Text.error("You are in combat. Wait " + left + (left == 1 ? " second." : " seconds.")));
        return true;
    }

    /** Ends the tag: they died, or went into a duel. */
    public void end(Player player) {
        tags.remove(player.getUniqueId());
    }

    /** Every second: the time left, above the hotbar. */
    public void tick() {
        for (UUID uuid : List.copyOf(tags.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && isTagged(player)) {
                show(player);
                continue;
            }
            tags.remove(uuid);
            if (player != null) player.sendActionBar(Text.of("You are no longer in combat.", Text.MONEY));
        }
    }

    private void show(Player player) {
        player.sendActionBar(Text.of("Combat: ", Text.GRAY, left(player) + "s", Text.RED));
    }

    // --- Who hurt whom

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim) || event.getDamage() <= 0) return; // a snowball does none
        Player attacker = attacker(event);
        if (attacker == null || attacker.equals(victim) || Online.isVanished(attacker) || Online.isVanished(victim) || isExcepted(attacker, victim)) return;
        Teleports.cancel(victim, "Teleport cancelled because you were hit.");
        long seconds = SMPCore.get().getConfig().getLong("combat.tag-seconds", 15);
        if (seconds <= 0 || areTeammates(attacker, victim)) return;
        tag(victim, attacker, seconds);
        tag(attacker, victim, seconds);
    }

    private void tag(Player player, Player by, long seconds) {
        boolean before = isTagged(player);
        tags.put(player.getUniqueId(), new Tag(by.getUniqueId(), System.currentTimeMillis() + seconds * 1000));
        Teleports.cancel(player, "Teleport cancelled because you are in combat.");
        if (player.isFlying() && isPlaying(player)) player.setFlying(false);
        if (!before) player.sendMessage(Text.of("You are in combat", Text.RED, killsOnQuit() ? " for " + seconds + "s. Leaving now kills you." : " for " + seconds + "s.", Text.GRAY));
        show(player);
    }

    private static boolean areTeammates(Player a, Player b) {
        Team team = SMPCore.get().teams().teamOf(a.getUniqueId());
        return team != null && team.has(b.getUniqueId()) && !SMPCore.get().getConfig().getBoolean("teams.friendly-fire");
    }

    /** The player behind this damage: their hand, arrow, potion, crystal, TNT, pet, lightning or anchor. Null if it was nobody. */
    private Player attacker(EntityDamageEvent event) {
        Entity cause = event.getDamageSource().getCausingEntity();
        if (cause == null && event instanceof EntityDamageByEntityEvent by) cause = by.getDamager();
        if (cause instanceof LightningStrike lightning) cause = lightning.getCausingEntity();
        if (cause instanceof Tameable pet && pet.getOwner() instanceof Player owner) return owner;
        if (cause instanceof Player player) return player;
        boolean blown = event.getCause() == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION && blast != null && blast.tick == Bukkit.getCurrentTick()
            && blast.at.getWorld() == event.getEntity().getWorld() && blast.at.distanceSquared(event.getEntity().getLocation()) <= BLAST_RANGE * BLAST_RANGE;
        return blown ? blast.by : null;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUse(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null) return;
        // It explodes within this tick, if it does
        if (block.getType() == Material.RESPAWN_ANCHOR || block.getBlockData() instanceof Bed) blast = new Blast(event.getPlayer(), block.getLocation(), Bukkit.getCurrentTick());
    }

    // --- What they can't do

    /** Commands of other plugins that would get somebody away. SMPCore's own ones ask {@link #stops}. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!isTagged(event.getPlayer())) return;
        String typed = event.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        Command command = Bukkit.getCommandMap().getCommand(typed);
        List<String> names = command == null ? List.of(bare(typed))
            : Stream.concat(Stream.of(bare(typed), bare(command.getName())), command.getAliases().stream().map(Combat::bare)).toList();
        List<String> blocked = SMPCore.get().getConfig().getStringList("combat.blocked-commands");
        if (blocked.stream().anyMatch(name -> names.contains(name.toLowerCase(Locale.ROOT))) && stops(event.getPlayer())) event.setCancelled(true);
    }

    /** "essentials:ec" is ec. */
    static String bare(String command) {
        return command.substring(command.indexOf(':') + 1).toLowerCase(Locale.ROOT);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFly(PlayerToggleFlightEvent event) {
        if (event.isFlying() && isPlaying(event.getPlayer()) && isTagged(event.getPlayer())) event.setCancelled(true);
    }

    private static boolean isPlaying(Player player) {
        return player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE;
    }

    // --- How it ends

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player dead = event.getPlayer();
        Player killer = dead.getKiller() != null ? dead.getKiller() : opponent(dead); // an anchor or a fall leaves no killer
        end(dead);
        if (killer != null && !killer.equals(dead)) SMPCore.get().bounties().claim(killer, dead);
    }

    /** Who they are fighting, if that player is online. */
    private Player opponent(Player player) {
        return isTagged(player) ? Bukkit.getPlayer(tags.get(player.getUniqueId()).by) : null;
    }

    private static boolean killsOnQuit() {
        return SMPCore.get().getConfig().getBoolean("combat.kill-on-quit", true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        if (DECIDED.contains(event.getCause())) kicked.add(event.getPlayer().getUniqueId());
    }

    /** After whatever gives items back to somebody who leaves, and before their statistics are saved. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        boolean spared = kicked.remove(player.getUniqueId()) || Bukkit.isStopping() || Online.isVanished(player) || !killsOnQuit();
        if (!spared && isTagged(player) && !player.isDead()) {
            Player opponent = opponent(player);
            if (opponent != null) player.setKiller(opponent);
            player.setHealth(0); // not damage: a Totem of Undying would stop that
        }
        end(player);
    }
}
