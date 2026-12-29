package tools.archers.smpcore.cupid;

import com.destroystokyo.paper.ParticleBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import tools.archers.smpcore.SMPCore;

/**
 * Puts the Cupid model on whoever wears the Cupid Chestplate: block displays riding the player,
 * hidden from the wearer so they never cover the camera. The wings flap, the heart beats and
 * blinks, and heart particles drift off now and then. Also gives the full set's potion effects.
 */
public final class CupidModel implements Listener {
    static final float WINGS_OPEN = 6f;
    static final float WINGS_BACK = 20f;
    static final float BEAT = 1.14f;

    private static final int FLAP_TICKS = 16;
    private static final int BEAT_CYCLE = 40;
    /** Ticks without a model after a teleport, so it isn't built halfway through one. */
    private static final int SETTLE_TICKS = 5;
    private static final double PARTICLE_RANGE = 32;
    private static final BlockData HEART = Material.RED_CONCRETE.createBlockData();
    private static final BlockData HEART_BLINK = Material.PINK_WOOL.createBlockData();
    private static final Display.Brightness FULL_BRIGHT = new Display.Brightness(15, 15);

    private static final class Worn {
        final List<BlockDisplay> displays = new ArrayList<>();
        final Set<UUID> hiddenFrom = new HashSet<>();
        float yaw;
        boolean back;
        boolean beating;
        boolean sneaking;
        int age;

        CupidShape.Pose pose() {
            return new CupidShape.Pose(back ? WINGS_BACK : WINGS_OPEN, beating ? BEAT : 1f, sneaking);
        }
    }

    private final SMPCore plugin;
    private final Map<UUID, Worn> worn = new HashMap<>();
    private final Map<UUID, Integer> heldUntil = new HashMap<>();

    public CupidModel(SMPCore plugin) {
        this.plugin = plugin;
    }

    /**
     * Teleports a player whether or not they wear the model. The server refuses to teleport a
     * player who carries passengers, so every SMPCore teleport must go through here.
     */
    public CompletableFuture<Boolean> teleport(Player player, Location to) {
        UUID id = player.getUniqueId();
        remove(id);
        heldUntil.put(id, Integer.MAX_VALUE);
        return player.teleportAsync(to).whenComplete((done, error) -> {
            if (player.isOnline()) heldUntil.put(id, Bukkit.getCurrentTick() + SETTLE_TICKS);
            else heldUntil.remove(id);
        });
    }

    public void tick() {
        int now = Bukkit.getCurrentTick();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (now % 20 == 0 && CupidSet.wearsFullSet(player)) giveSetBonus(player);
            Worn model = worn.get(id);
            if (!shows(player, now)) {
                if (model != null) remove(id);
                continue;
            }
            // Something else (a portal, another plugin) may have thrown the displays off
            if (model != null && (now % 20 == 0) && !model.displays.stream().allMatch(d -> d.isValid() && player.equals(d.getVehicle()))) {
                remove(id);
                model = null;
            }
            if (model == null) {
                model = spawn(player);
                worn.put(id, model);
            }
            animate(player, model);
        }
    }

    private boolean shows(Player player, int now) {
        Integer held = heldUntil.get(player.getUniqueId());
        if (held != null) {
            if (now < held) return false;
            heldUntil.remove(player.getUniqueId());
        }
        return !player.isDead() && player.getGameMode() != GameMode.SPECTATOR && !player.isInvisible()
            && !player.hasPotionEffect(PotionEffectType.INVISIBILITY)
            && (player.getPose() == Pose.STANDING || player.getPose() == Pose.SNEAKING)
            && CupidSet.wearsChestplate(player);
    }

    private Worn spawn(Player player) {
        Worn model = new Worn();
        model.sneaking = player.getPose() == Pose.SNEAKING;
        model.yaw = player.getBodyYaw();
        Location at = player.getLocation();
        at.setYaw(model.yaw);
        at.setPitch(0);
        for (CupidShape.Part part : CupidShape.parts()) {
            BlockDisplay display = player.getWorld().spawn(at, BlockDisplay.class, d -> {
                d.setPersistent(false);
                d.setBlock(Material.valueOf(part.block().toUpperCase(java.util.Locale.ROOT)).createBlockData());
                d.setTransformation(transformation(part, model.pose()));
                d.setTeleportDuration(2);
                if (part.group() == CupidShape.Group.HEART || part.group() == CupidShape.Group.HEART_TRIM) d.setBrightness(FULL_BRIGHT);
            });
            player.hideEntity(plugin, display);
            player.addPassenger(display);
            model.displays.add(display);
        }
        return model;
    }

    private void animate(Player player, Worn model) {
        float yaw = player.getBodyYaw();
        if (Math.abs(Location.normalizeYaw(yaw - model.yaw)) > 1f) {
            model.yaw = yaw;
            for (BlockDisplay display : model.displays) display.setRotation(yaw, 0);
        }
        boolean sneaking = player.getPose() == Pose.SNEAKING;
        if (sneaking != model.sneaking) {
            model.sneaking = sneaking;
            pose(model, 3, Set.of(CupidShape.Group.values()));
        } else if (model.age % FLAP_TICKS == 0) {
            model.back = !model.back;
            pose(model, FLAP_TICKS, Set.of(CupidShape.Group.LEFT_WING, CupidShape.Group.RIGHT_WING));
        }
        // Two quick beats, then a rest, like a heart
        int beat = model.age % BEAT_CYCLE;
        boolean beating = beat < 4 || beat >= 8 && beat < 12;
        if (beating != model.beating) {
            model.beating = beating;
            pose(model, 3, Set.of(CupidShape.Group.HEART, CupidShape.Group.HEART_TRIM));
            for (int i = 0; i < model.displays.size(); i++) {
                if (CupidShape.parts().get(i).group() == CupidShape.Group.HEART) model.displays.get(i).setBlock(beating ? HEART_BLINK : HEART);
            }
        }
        if (model.age % 10 == 0) syncHidden(player, model);
        if (ThreadLocalRandom.current().nextInt(50) == 0) hearts(player);
        model.age++;
    }

    private static void pose(Worn model, int ticks, Set<CupidShape.Group> groups) {
        for (int i = 0; i < model.displays.size(); i++) {
            CupidShape.Part part = CupidShape.parts().get(i);
            if (!groups.contains(part.group())) continue;
            BlockDisplay display = model.displays.get(i);
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(ticks);
            display.setTransformation(transformation(part, model.pose()));
        }
    }

    private static Transformation transformation(CupidShape.Part part, CupidShape.Pose pose) {
        CupidShape.Placement at = CupidShape.place(part, pose);
        return new Transformation(at.translation(), at.rotation(), at.scale(), new Quaternionf());
    }

    /** Players who have the wearer hidden (the Player Visibility setting) shouldn't see wings floating by themselves. */
    private void syncHidden(Player wearer, Worn model) {
        for (Player viewer : wearer.getWorld().getPlayers()) {
            if (viewer == wearer) continue;
            boolean hide = !viewer.canSee(wearer);
            if (hide == model.hiddenFrom.contains(viewer.getUniqueId())) continue;
            for (BlockDisplay display : model.displays) {
                if (hide) viewer.hideEntity(plugin, display);
                else viewer.showEntity(plugin, display);
            }
            if (hide) model.hiddenFrom.add(viewer.getUniqueId());
            else model.hiddenFrom.remove(viewer.getUniqueId());
        }
    }

    private static void hearts(Player player) {
        Location at = player.getLocation();
        List<Player> viewers = at.getWorld().getPlayers().stream()
            .filter(viewer -> viewer.canSee(player) && viewer.getLocation().distanceSquared(at) < PARTICLE_RANGE * PARTICLE_RANGE).toList();
        double yaw = Math.toRadians(player.getBodyYaw());
        Location behind = at.add(Math.sin(yaw) * 0.6, 1.3, -Math.cos(yaw) * 0.6);
        new ParticleBuilder(Particle.HEART).location(behind).offset(0.5, 0.35, 0.5)
            .count(ThreadLocalRandom.current().nextInt(2, 5)).receivers(viewers).spawn();
    }

    private static void giveSetBonus(Player player) {
        bonus(player, PotionEffectType.SPEED, 1);
        bonus(player, PotionEffectType.STRENGTH, 0);
        bonus(player, PotionEffectType.REGENERATION, 0);
    }

    /** Tops the effect up. Regeneration heals by counting its duration down, so it must not restart every second. */
    private static void bonus(Player player, PotionEffectType type, int amplifier) {
        PotionEffect now = player.getPotionEffect(type);
        if (now != null && (now.getAmplifier() > amplifier || now.getDuration() < 0 || now.getAmplifier() == amplifier && now.getDuration() > 60)) return;
        player.addPotionEffect(new PotionEffect(type, 200, amplifier, true, false, true));
    }

    private void remove(UUID id) {
        Worn model = worn.remove(id);
        if (model != null) for (BlockDisplay display : model.displays) display.remove();
    }

    public void removeAll() {
        for (UUID id : List.copyOf(worn.keySet())) remove(id);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (worn.containsKey(id)) {
            remove(id);
            heldUntil.put(id, Bukkit.getCurrentTick() + SETTLE_TICKS);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        remove(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        remove(event.getPlayer().getUniqueId());
        heldUntil.remove(event.getPlayer().getUniqueId());
    }

    /** A cauldron would wash the pink out. */
    @EventHandler(ignoreCancelled = true)
    public void onWash(CauldronLevelChangeEvent event) {
        if (event.getReason() == CauldronLevelChangeEvent.ChangeReason.ARMOR_WASH && event.getEntity() instanceof Player player
            && (CupidSet.isCupid(player.getInventory().getItemInMainHand()) || CupidSet.isCupid(player.getInventory().getItemInOffHand()))) {
            event.setCancelled(true);
        }
    }

    /** Crafting would re-dye a piece, or merge two into plain leather. */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (CupidSet.isCupid(item)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }
}
