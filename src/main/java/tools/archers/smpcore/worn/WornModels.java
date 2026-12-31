package tools.archers.smpcore.worn;

import io.papermc.paper.event.player.PlayerArmSwingEvent;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Boat;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.MainHand;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Puts {@link WornModel}s on the players who wear them: displays riding the player, hidden from the wearer so that they
 * never cover the camera. The wearer gets a simpler copy that shows only in third person (see {@link Part#panels}).
 * Other plugins can {@link #register} their own.
 */
public final class WornModels implements Listener {
    /** Ticks without a model after a teleport, so it isn't built halfway through one. */
    private static final int SETTLE_TICKS = 5;
    private static final int SWING_TICKS = 6;

    private static final class Wearer {
        /** How others see the body, and how the wearer sees it: their own game knows every step at once. */
        final ClientBody body, ownBody;
        final List<Worn> worn = new ArrayList<>();
        final Set<UUID> hiddenFrom = new HashSet<>();
        /** There while anything is worn. */
        NameTag name;
        int heldUntil;

        Wearer(Player player) {
            body = new ClientBody(ClientBody.GLIDE_TICKS, player.getX(), player.getY(), player.getZ(), player.getYaw());
            ownBody = new ClientBody(1, player.getX(), player.getY(), player.getZ(), player.getYaw());
        }

        void undress() {
            worn.forEach(Worn::remove);
            worn.clear();
            hiddenFrom.clear();
            dropName();
        }

        void dropName() {
            if (name != null) name.remove();
            name = null;
        }
    }

    private final Plugin plugin;
    private final Tracker tracker = new Tracker();
    private final List<WornModel> models = new ArrayList<>();
    /** Everybody online, also without a model: which way their body faces depends on how they got there. */
    private final Map<UUID, Wearer> wearers = new HashMap<>();

    public WornModels(Plugin plugin) {
        this.plugin = plugin;
    }

    public void register(WornModel model) {
        models.add(model);
    }

    /**
     * Teleports a player whether or not they wear a model. The server refuses to teleport a player who carries
     * passengers, so every SMPCore teleport must go through here.
     */
    public CompletableFuture<Boolean> teleport(Player player, Location to) {
        Wearer wearer = wearer(player);
        wearer.undress();
        wearer.heldUntil = Integer.MAX_VALUE;
        return player.teleportAsync(to).whenComplete((done, error) -> wearer.heldUntil = Bukkit.getCurrentTick() + SETTLE_TICKS);
    }

    public void tick() {
        int now = Bukkit.getCurrentTick();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Wearer wearer = wearer(player);
            boolean sends = tracker.sends(player);
            if (sends) wearer.body.hear(player.getX(), player.getY(), player.getZ(), ClientBody.sent(player.getYaw()));
            float body = drawn(player, wearer.body);
            wearer.body.tick();
            wearer.ownBody.hear(player.getX(), player.getY(), player.getZ(), player.getYaw());
            wearer.ownBody.tick();
            boolean shows = now >= wearer.heldUntil && shows(player), dressed = false;
            for (WornModel model : models) {
                Worn worn = wearer.worn.stream().filter(w -> w.model == model).findFirst().orElse(null);
                // Something else (a portal, another plugin) may have thrown the displays off
                if (worn != null && (!shows || !model.wornBy(player) || now % 20 == 0 && !worn.intact())) {
                    worn.remove();
                    wearer.worn.remove(worn);
                    worn = null;
                }
                if (worn == null && shows && model.wornBy(player)) {
                    worn = new Worn(plugin, model, player, body);
                    wearer.worn.add(worn);
                    dressed = true;
                }
                if (worn != null) worn.tick(sends, wearer.body.swinging(), body, player.isInsideVehicle() ? body : wearer.ownBody.yaw());
            }
            if (wearer.worn.isEmpty() || now % 20 == 0 && wearer.name != null && !wearer.name.intact()) wearer.dropName();
            if (wearer.worn.isEmpty()) continue;
            if (wearer.name == null) {
                wearer.name = new NameTag(plugin, player);
                dressed = true;
            }
            wearer.name.tick();
            // Look again at who may see all of it
            if (dressed) showAll(wearer);
            if (dressed || now % 10 == 0) syncHidden(player, wearer);
        }
    }

    private Wearer wearer(Player player) {
        return wearers.computeIfAbsent(player.getUniqueId(), id -> new Wearer(player));
    }

    /** Whether the player has a model on, also while it doesn't show for a moment. */
    boolean wearsAny(Player player) {
        return models.stream().anyMatch(model -> model.wornBy(player));
    }

    /** Which way those who are watching see the player's body. */
    float body(Player player) {
        return wearer(player).body.facing();
    }

    /** Tops up an effect that a full set gives. Regeneration heals by counting its duration down, so it must not restart every second. */
    public static void giveEffect(Player player, PotionEffectType type, int amplifier) {
        PotionEffect now = player.getPotionEffect(type);
        if (now != null && (now.getAmplifier() > amplifier || now.getDuration() < 0 || now.getAmplifier() == amplifier && now.getDuration() > 60)) return;
        player.addPotionEffect(new PotionEffect(type, 200, amplifier, true, false, true));
    }

    /** Which way others will see the body when the news sent now has played out. */
    private static float drawn(Player player, ClientBody body) {
        if (player.getVehicle() instanceof Boat boat) return boat.getYaw();
        if (!(player.getVehicle() instanceof LivingEntity mount)) return body.yawIn(Worn.AHEAD);
        float head = ClientBody.wrap(player.getYaw() - mount.getBodyYaw());
        head = Math.clamp(head, -85, 85);
        return player.getYaw() - head + (Math.abs(head) > 50 ? head * 0.2f : 0);
    }

    private static boolean shows(Player player) {
        return !player.isDead() && player.getGameMode() != GameMode.SPECTATOR && !player.isInvisible()
            && !player.hasPotionEffect(PotionEffectType.INVISIBILITY)
            && (player.getPose() == Pose.STANDING || player.getPose() == Pose.SNEAKING);
    }

    /** Players who have the wearer hidden (the Player Visibility setting) shouldn't see wings floating by themselves. */
    private void syncHidden(Player player, Wearer wearer) {
        for (Player viewer : player.getWorld().getPlayers()) {
            if (viewer == player) continue;
            wearer.name.syncTo(viewer);
            boolean hide = !viewer.canSee(player);
            if (hide == wearer.hiddenFrom.contains(viewer.getUniqueId())) continue;
            wearer.worn.stream().flatMap(Worn::displays).forEach(display -> {
                if (hide) viewer.hideEntity(plugin, display);
                else viewer.showEntity(plugin, display);
            });
            if (hide) wearer.hiddenFrom.add(viewer.getUniqueId());
            else wearer.hiddenFrom.remove(viewer.getUniqueId());
        }
    }

    private void showAll(Wearer wearer) {
        for (UUID id : wearer.hiddenFrom) {
            Player viewer = Bukkit.getPlayer(id);
            if (viewer != null) wearer.worn.stream().flatMap(Worn::displays).forEach(display -> viewer.showEntity(plugin, display));
        }
        wearer.hiddenFrom.clear();
    }

    private void undress(Player player) {
        Wearer wearer = wearers.get(player.getUniqueId());
        if (wearer != null) wearer.undress();
    }

    public void removeAll() {
        wearers.values().forEach(Wearer::undress);
        wearers.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Wearer wearer = wearers.get(event.getPlayer().getUniqueId());
        if (wearer == null || wearer.worn.isEmpty()) return;
        wearer.undress();
        wearer.heldUntil = Bukkit.getCurrentTick() + SETTLE_TICKS;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        undress(event.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        undress(event.getPlayer());
        wearers.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwing(PlayerArmSwingEvent event) {
        Player player = event.getPlayer();
        PotionEffect haste = player.getPotionEffect(PotionEffectType.HASTE), fatigue = player.getPotionEffect(PotionEffectType.MINING_FATIGUE);
        int ticks = haste != null ? Math.max(1, SWING_TICKS - 1 - haste.getAmplifier()) : fatigue != null ? SWING_TICKS + (1 + fatigue.getAmplifier()) * 2 : SWING_TICKS;
        boolean leftArm = (event.getHand() == EquipmentSlot.HAND) == (player.getMainHand() == MainHand.LEFT);
        wearer(player).body.swing(ticks, leftArm);
        wearer(player).ownBody.swing(ticks, leftArm);
    }

    /** Somebody's game shows a player anew with the body facing the way the head does. When others are watching already, theirs counts. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSeen(PlayerTrackEntityEvent event) {
        if (event.getEntity() instanceof Player player && player.getTrackedBy().stream().allMatch(event.getPlayer()::equals)) {
            wearer(player).body.appear(player.getX(), player.getY(), player.getZ(), ClientBody.sent(player.getYaw()));
        }
    }
}
