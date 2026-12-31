package tools.archers.smpcore.cupid;

import com.destroystokyo.paper.ParticleBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.worn.Part;
import tools.archers.smpcore.worn.Part.Move;
import tools.archers.smpcore.worn.Worn;
import tools.archers.smpcore.worn.WornModel;
import tools.archers.smpcore.worn.WornModels;

/**
 * The Cupid model on whoever wears the Cupid Chestplate: feathered wings, a big bow with a heart arrow, a heart and a
 * halo. The wings flap, the heart beats and blinks, and heart particles drift off now and then. Its shape is in
 * models/cupid.json. Also the full set's potion effects, and what may not happen to a piece.
 */
public final class CupidModel extends WornModel implements Listener {
    /** Where the left wing meets the back, and the middle of the heart. */
    private static final Vector3f HINGE = new Vector3f(0.09f, 1.24f, -0.215f);
    private static final Vector3f HEART_MIDDLE = new Vector3f(0, 1.12f, -0.48f);
    private static final float WINGS_OPEN = 6;
    private static final float WINGS_BACK = 20;
    private static final int FLAP_TICKS = 16;
    private static final float BEAT = 1.14f;
    private static final int BEAT_CYCLE = 40;
    private static final double PARTICLE_RANGE = 32;

    private final BlockData heart = Material.RED_CONCRETE.createBlockData();
    private final BlockData heartBlink = Material.PINK_WOOL.createBlockData();

    public CupidModel() {
        super(Part.read(CupidModel.class.getResourceAsStream("/models/cupid.json")));
    }

    /** The same as {@link WornModels#teleport}, for callers that know it by this name. */
    public CompletableFuture<Boolean> teleport(Player player, Location to) {
        return SMPCore.get().worn().teleport(player, to);
    }

    @Override
    protected boolean wornBy(Player player) {
        return CupidSet.wearsChestplate(player);
    }

    @Override
    protected void animate(Worn worn) {
        int age = worn.age();
        if (age % FLAP_TICKS == 0) {
            float flap = age / FLAP_TICKS % 2 == 0 ? WINGS_BACK : WINGS_OPEN;
            worn.move("left_wing", FLAP_TICKS, Move.turn(HINGE, 0, flap, 0));
            worn.move("right_wing", FLAP_TICKS, Move.turn(new Vector3f(-HINGE.x, HINGE.y, HINGE.z), 0, -flap, 0));
        }
        // Two quick beats, then a rest, like a heart
        if (beats(age) != beats(age - 1)) {
            Move beat = new Move(HEART_MIDDLE, new Quaternionf(), beats(age) ? BEAT : 1);
            worn.move("heart", 3, beat);
            worn.move("heart_trim", 3, beat);
            worn.block("heart", beats(age) ? heartBlink : heart);
        }
        if (ThreadLocalRandom.current().nextInt(50) == 0) hearts(worn.player());
    }

    private static boolean beats(int age) {
        int beat = age % BEAT_CYCLE;
        return beat >= 0 && beat < 4 || beat >= 8 && beat < 12;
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

    /** Once a second. */
    public static void giveSetBonus(Player player) {
        if (!CupidSet.wearsFullSet(player)) return;
        WornModels.giveEffect(player, PotionEffectType.SPEED, 1);
        WornModels.giveEffect(player, PotionEffectType.STRENGTH, 0);
        WornModels.giveEffect(player, PotionEffectType.REGENERATION, 0);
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
