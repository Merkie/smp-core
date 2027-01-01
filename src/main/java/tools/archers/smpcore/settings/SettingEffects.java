package tools.archers.smpcore.settings;

import com.destroystokyo.paper.event.entity.PhantomPreSpawnEvent;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.teams.Team;

/** What the working settings do in game, plus alerts gated by them. */
public final class SettingEffects implements Listener {
    private static final int MOB_SPAWN_RADIUS = 128;
    private static final Set<CreatureSpawnEvent.SpawnReason> WORLD_SPAWNS = Set.of(CreatureSpawnEvent.SpawnReason.NATURAL,
        CreatureSpawnEvent.SpawnReason.PATROL, CreatureSpawnEvent.SpawnReason.JOCKEY, CreatureSpawnEvent.SpawnReason.MOUNT);
    private static final Map<EquipmentSlot, Material> CHAINMAIL = Map.of(EquipmentSlot.HEAD, Material.CHAINMAIL_HELMET,
        EquipmentSlot.CHEST, Material.CHAINMAIL_CHESTPLATE, EquipmentSlot.LEGS, Material.CHAINMAIL_LEGGINGS, EquipmentSlot.FEET, Material.CHAINMAIL_BOOTS);

    private final Plugin plugin;
    private final Settings settings;

    public SettingEffects(Plugin plugin, Settings settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    /** Sends an alert if the player is online and has gate on, with a sound if they want sounds. */
    public void alert(UUID to, Setting gate, Component message) {
        Player player = Bukkit.getPlayer(to);
        if (player == null || !settings.on(player, gate)) return;
        player.sendMessage(message);
        if (settings.on(player, Setting.SOUND_NOTIFICATIONS)) player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 1.2f);
    }

    /** Shows a short notice above the hotbar, if the player has Hotbar Server Messages on. */
    public void hotbar(Player player, Component message) {
        if (settings.on(player, Setting.HOTBAR_SERVER_MESSAGES)) player.sendActionBar(message);
    }

    /** A chat message that BagelSMP also shows above the hotbar (with Hotbar Server Messages on). */
    public void tell(Player player, Component message) {
        if (settings.on(player, Setting.CHAT_SERVER_MESSAGES)) player.sendMessage(message);
        hotbar(player, message);
    }

    /** Applies a setting that has an immediate effect, after it changes or on join. */
    public void apply(Player player, Setting setting) {
        switch (setting) {
            case NIGHT_VISION -> {
                if (settings.on(player, Setting.NIGHT_VISION)) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION, 0, false, false, false));
                } else if (player.getPotionEffect(PotionEffectType.NIGHT_VISION) instanceof PotionEffect effect && effect.isInfinite()) {
                    player.removePotionEffect(PotionEffectType.NIGHT_VISION);
                }
            }
            case PLAYER_VISIBILITY -> {
                boolean visible = settings.on(player, Setting.PLAYER_VISIBILITY);
                for (Player other : Bukkit.getOnlinePlayers()) {
                    if (other == player) continue;
                    if (visible) player.showPlayer(plugin, other);
                    else player.hidePlayer(plugin, other);
                }
            }
            case SCOREBOARD -> SMPCore.get().sidebar().update(player);
            case WORTH_DISPLAY -> SMPCore.later(player::updateInventory);
            default -> {}
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        settings.load(player.getUniqueId());
        apply(player, Setting.NIGHT_VISION);
        apply(player, Setting.PLAYER_VISIBILITY);
        apply(player, Setting.SCOREBOARD); // draw the sidebar now rather than at the next 2-second refresh
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other != player && !settings.on(other, Setting.PLAYER_VISIBILITY)) other.hidePlayer(plugin, player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        tools.archers.smpcore.teleport.Teleports.stop(event.getPlayer());
        settings.unload(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        SMPCore.later(() -> {
            apply(player, Setting.NIGHT_VISION);
            if (settings.on(player, Setting.CHAINMAIL_ON_RESPAWN)) equipChainmail(player.getInventory());
        });
    }

    private static void equipChainmail(PlayerInventory inventory) {
        CHAINMAIL.forEach((slot, material) -> {
            if (!inventory.getItem(slot).isEmpty()) return; // an empty slot holds an empty item, not null
            ItemStack piece = new ItemStack(material);
            // Free armor for every death must not be worth money
            piece.editMeta(meta -> meta.getPersistentDataContainer().set(Items.KEEP, PersistentDataType.BOOLEAN, true));
            inventory.setItem(slot, piece);
        });
    }

    /**
     * Team chat goes to the team only; everyone else's chat skips players with Public Chat off. Nobody gets
     * chat from somebody they ignore.
     * Display Rank (a + setting, so only + players have it) puts BagelSMP's "+" before their name.
     * Clicking a message sends /tpa to its writer; hovering shows their stats.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player sender = event.getPlayer();
        Team team = settings.on(sender, Setting.TEAM_CHAT) ? SMPCore.get().teams().teamOf(sender.getUniqueId()) : null;
        if (settings.on(sender, Setting.TEAM_CHAT) && team == null) {
            event.setCancelled(true);
            SMPCore.later(() -> sender.sendMessage(Text.error("You are not in a team. Turn off team chat in /settings.")));
            return;
        }
        event.viewers().removeIf(viewer -> viewer instanceof Player p && SMPCore.get().ignores().isIgnoring(p, sender));
        if (team != null) {
            event.viewers().removeIf(viewer -> viewer instanceof Player p && !team.has(p.getUniqueId()));
            event.renderer((source, name, message, viewer) ->
                Text.of("[Team] ", Text.NAME).append(name.color(Text.WHITE)).append(Component.text(": ", Text.GRAY)).append(message.color(Text.WHITE)));
            return;
        }
        event.viewers().removeIf(viewer -> viewer instanceof Player p && p != sender && !settings.on(p, Setting.PUBLIC_CHAT));
        // Keep any other plugin's chat format; add the + before the name, and BagelSMP's click-to-/tpa and stats card
        ChatRenderer format = event.renderer();
        boolean rank = settings.on(sender, Setting.DISPLAY_RANK);
        Component card = SMPCore.get().cards().of(sender);
        event.renderer((source, name, message, viewer) -> format.render(source, rank ? Component.text("+", Text.NAME).append(name) : name, message, viewer)
            .clickEvent(ClickEvent.runCommand("/tpa " + source.getName()))
            .hoverEvent(HoverEvent.showText(card)));
    }

    /**
     * Hostile mobs that spawn on their own (in the dark, patrols, jockeys riding them) are skipped where
     * every player within 128 blocks, the range mobs spawn in, has Mob Spawning off. Animals, spawners,
     * spawn eggs, raids and phantoms (their own setting) are left alone.
     */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (!WORLD_SPAWNS.contains(event.getSpawnReason()) || !(event.getEntity() instanceof Enemy) || event.getEntity() instanceof Phantom) return;
        boolean anyone = false;
        for (Player player : event.getLocation().getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(event.getLocation()) > MOB_SPAWN_RADIUS * MOB_SPAWN_RADIUS) continue;
            if (settings.on(player, Setting.MOB_SPAWNING)) return;
            anyone = true;
        }
        if (anyone) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPhantom(PhantomPreSpawnEvent event) {
        if (event.getSpawningEntity() instanceof Player player && !settings.on(player, Setting.PHANTOM_SPAWNING)) event.setCancelled(true);
    }
}
