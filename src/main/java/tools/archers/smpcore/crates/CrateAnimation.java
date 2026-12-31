package tools.archers.smpcore.crates;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Lidded;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import tools.archers.smpcore.SMPCore;

/**
 * 3D BagelSMP-style crate opening animation using vanilla BlockDisplay & ItemDisplay entities:
 *   Phase 1 (0..32t): Miniature crate chest rises and spins faster and faster with sparkles & rising chimes.
 *   Phase 2 (32..44t): Crate lid opens, display chest jiggles/pops with a particle burst.
 *   Phase 3 (44..62t): The reward's items emerge as ItemDisplays and arc smoothly to the player.
 * This is only what the player sees; {@link Crates} makes sure that they get the reward.
 */
public final class CrateAnimation {
    private static final Set<Active> ACTIVE = ConcurrentHashMap.newKeySet();

    private CrateAnimation() {}

    static void play(Opening opening) {
        Player player = opening.player();
        Location crateBlockLoc = opening.at();
        Location origin;
        Block physicalBlock = null;
        if (crateBlockLoc != null && crateBlockLoc.getWorld() != null) {
            origin = crateBlockLoc.getBlock().getLocation().add(0.5, 0.35, 0.5);
            physicalBlock = crateBlockLoc.getBlock();
        } else {
            Location eye = player.getLocation().add(0, 1.1, 0);
            origin = eye.add(eye.getDirection().setY(0).normalize().multiply(2.1));
        }
        Active active = new Active(opening, origin, physicalBlock);
        ACTIVE.add(active);
        active.start();
    }

    /** Removes every animation's displays. */
    public static void stopAll() {
        for (Active active : Set.copyOf(ACTIVE)) active.clear();
    }

    private static final class Active {
        private final Opening opening;
        private final Player player;
        private final CrateType crate;
        private final Location origin;
        private final Block physicalBlock;

        private BukkitTask task;
        private BlockDisplay chestDisplay;
        private final List<ItemDisplay> itemDisplays = new ArrayList<>();
        private boolean lidOpened;
        private int tick;
        private float angle;

        Active(Opening opening, Location origin, Block physicalBlock) {
            this.opening = opening;
            this.player = opening.player();
            this.crate = opening.crate();
            this.origin = origin;
            this.physicalBlock = physicalBlock;
        }

        void start() {
            World world = origin.getWorld();

            chestDisplay = world.spawn(origin, BlockDisplay.class, d -> {
                d.setBlock(crate.displayBlock.createBlockData());
                d.setPersistent(false);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setInterpolationDuration(2);
                d.setInterpolationDelay(0);
                d.setTransformation(chestTransform(0f, 0f, 0.55f, 0.55f));
            });

            task = SMPCore.get().getServer().getScheduler().runTaskTimer(SMPCore.get(), this::step, 1L, 1L);
        }

        private void step() {
            if (opening.over()) {
                clear();
                return;
            }
            World world = origin.getWorld();

            if (tick < 32) {
                // Phase 1: Rise and accelerate spin
                float t = tick / 32f;
                float speed = 0.08f + t * t * 0.55f;
                angle += speed;
                float yOff = 0.15f + (float) Math.sin(t * Math.PI * 0.5) * 0.95f;
                float scale = 0.55f + t * 0.2f;
                if (chestDisplay != null && chestDisplay.isValid()) {
                    chestDisplay.setInterpolationDelay(0);
                    chestDisplay.setTransformation(chestTransform(angle, 0f, scale, scale));
                    chestDisplay.teleport(origin.clone().add(0, yOff, 0));
                }
                // Swirling sparkle ring
                double ringAngle = tick * 0.55;
                double rx = Math.cos(ringAngle) * 0.65;
                double rz = Math.sin(ringAngle) * 0.65;
                Location pLoc = origin.clone().add(rx, yOff + 0.35, rz);
                world.spawnParticle(Particle.WITCH, pLoc, 2, 0.05, 0.05, 0.05, 0.01);
                world.spawnParticle(Particle.DUST, pLoc, 2, 0.05, 0.05, 0.05, 0.0,
                    new Particle.DustOptions(crate.particleColor, 1.0f));
                if (tick % 4 == 0) {
                    world.playSound(origin, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 0.75f + t * 1.15f);
                }
            } else if (tick < 44) {
                // Phase 2: Open chest lid + jiggle & squash/pop
                if (tick == 32) {
                    openLid();
                    world.playSound(origin, Sound.BLOCK_CHEST_OPEN, 0.9f, 1.1f);
                    world.playSound(origin, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.6f);
                }
                int local = tick - 32;
                float jiggle = (float) Math.sin(local * 1.45) * (0.32f * (1f - local / 12f));
                float popScale = 0.75f + (float) Math.sin(local * 0.85) * 0.14f;
                angle += 0.25f;
                if (chestDisplay != null && chestDisplay.isValid()) {
                    chestDisplay.setInterpolationDelay(0);
                    chestDisplay.setTransformation(chestTransform(angle, jiggle, popScale, popScale));
                    chestDisplay.teleport(origin.clone().add(0, 1.1, 0));
                }
                Location burst = origin.clone().add(0, 1.35, 0);
                world.spawnParticle(Particle.WITCH, burst, 6, 0.35, 0.35, 0.35, 0.04);
                world.spawnParticle(Particle.DUST, burst, 6, 0.35, 0.35, 0.35, 0.0,
                    new Particle.DustOptions(crate.particleColor, 1.15f));
            } else if (tick < 62) {
                // Phase 3: Item pops out and arcs smoothly to the player
                if (tick == 44) {
                    if (chestDisplay != null && chestDisplay.isValid()) chestDisplay.remove();
                    chestDisplay = null;
                    Location popAt = origin.clone().add(0, 1.25, 0);
                    world.spawnParticle(Particle.WITCH, popAt, 22, 0.45, 0.45, 0.45, 0.08);
                    world.spawnParticle(Particle.DUST, popAt, 20, 0.5, 0.5, 0.5, 0.0,
                        new Particle.DustOptions(crate.particleColor, 1.3f));
                    world.playSound(popAt, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.9f);
                    world.playSound(popAt, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f);

                    for (ItemStack item : opening.items()) itemDisplays.add(world.spawn(popAt, ItemDisplay.class, d -> {
                        d.setItemStack(item);
                        d.setPersistent(false);
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setInterpolationDuration(2);
                        d.setInterpolationDelay(0);
                        d.setTransformation(new Transformation(
                            new Vector3f(0f, 0f, 0f),
                            new AxisAngle4f(0f, 0f, 1f, 0f),
                            new Vector3f(0.75f, 0.75f, 0.75f),
                            new AxisAngle4f(0f, 0f, 1f, 0f)
                        ));
                    }));
                }
                float t = (tick - 44) / 18f;
                float ease = t * t * (3f - 2f * t);
                Location start = origin.clone().add(0, 1.25, 0);
                Location target = player.getWorld().equals(world) ? player.getLocation().add(0, 1.15, 0) : start;
                double ix = start.getX() + (target.getX() - start.getX()) * ease;
                double iy = start.getY() + (target.getY() - start.getY()) * ease + Math.sin(t * Math.PI) * 0.55;
                double iz = start.getZ() + (target.getZ() - start.getZ()) * ease;
                Location pos = new Location(world, ix, iy, iz);
                for (int i = 0; i < itemDisplays.size(); i++) {
                    ItemDisplay itemDisplay = itemDisplays.get(i);
                    if (!itemDisplay.isValid()) continue;
                    itemDisplay.setInterpolationDelay(0);
                    itemDisplay.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f((tick - 44) * 0.35f, 0f, 1f, 0f),
                        new Vector3f(0.75f - ease * 0.25f, 0.75f - ease * 0.25f, 0.75f - ease * 0.25f),
                        new AxisAngle4f(0f, 0f, 1f, 0f)
                    ));
                    // Several side by side, seen from the player
                    double aside = (i - (itemDisplays.size() - 1) / 2.0) * 0.6 * (1 - ease);
                    double yaw = Math.toRadians(player.getLocation().getYaw());
                    itemDisplay.teleport(pos.clone().add(-Math.cos(yaw) * aside, 0, -Math.sin(yaw) * aside));
                }
                world.spawnParticle(Particle.WITCH, pos, 2, 0.08, 0.08, 0.08, 0.01);
            } else {
                clear();
                opening.finish();
                return;
            }
            tick++;
        }

        private void openLid() {
            if (physicalBlock != null && physicalBlock.getState() instanceof Lidded lidded) {
                lidded.open();
                lidOpened = true;
            }
        }

        private void closeLid() {
            if (lidOpened && physicalBlock != null && physicalBlock.getState() instanceof Lidded lidded) {
                lidded.close();
                lidOpened = false;
            }
        }

        void clear() {
            ACTIVE.remove(this);
            task.cancel();
            if (chestDisplay != null) chestDisplay.remove();
            itemDisplays.forEach(ItemDisplay::remove);
            closeLid();
        }

        private static Transformation chestTransform(float yaw, float roll, float sx, float sy) {
            Quaternionf rot = new Quaternionf().rotateY(yaw).rotateZ(roll);
            // Center the 1x1x1 block display around its own middle
            Vector3f offset = new Vector3f(-0.5f * sx, -0.5f * sy, -0.5f * sx);
            rot.transform(offset);
            return new Transformation(offset, rot, new Vector3f(sx, sy, sx), new Quaternionf());
        }
    }
}
