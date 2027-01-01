package tools.archers.smpcore.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.admin.Access;
import tools.archers.smpcore.teleport.Teleports;

/**
 * /rtp. Picks a random spot within rtp.radius of rtp.center, loads its chunk without blocking the
 * server, and looks for safe ground there: solid, dry and not dangerous, with room to walk around, not
 * down in a ravine and not in an ocean. If that chunk has none it tries another, until it finds one.
 */
public final class RandomTeleport {
    public enum Dimension {
        OVERWORLD(World.Environment.NORMAL, Material.GRASS_BLOCK),
        NETHER(World.Environment.NETHER, Material.NETHERRACK),
        END(World.Environment.THE_END, Material.END_STONE);

        public final World.Environment environment;
        public final Material icon;

        Dimension(World.Environment environment, Material icon) {
            this.environment = environment;
            this.icon = icon;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String label() {
            return Text.titleCase(id());
        }

        public static Optional<Dimension> parse(String text) {
            for (Dimension dimension : values()) if (dimension.id().equalsIgnoreCase(text.trim())) return Optional.of(dimension);
            return Optional.empty();
        }
    }

    /** Chunks tried before giving up, so a world with no safe ground can't search forever. */
    private static final int MAX_TRIES = 100;
    /** Columns checked in each loaded chunk: a 4×4 grid, away from the edges to see something of what's around. */
    private static final int[] OFFSETS = {3, 6, 9, 12};
    /** How many blocks a spot may be lower than the ground around it. */
    private static final int MAX_DEPTH = 4;
    /** How many places somebody must be able to walk to from a spot, within its chunk. */
    private static final int MIN_ROOM = 60;
    /** How many free blocks a spot in the Nether has above it. */
    private static final int MIN_CEILING = 6;
    private static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);
    private static final Set<Material> BAD_GROUND = Set.of(Material.MAGMA_BLOCK, Material.CACTUS, Material.CAMPFIRE,
        Material.SOUL_CAMPFIRE, Material.POINTED_DRIPSTONE, Material.BEDROCK, Material.CHORUS_PLANT, Material.CHORUS_FLOWER,
        Material.POWDER_SNOW, Material.SCAFFOLDING, Material.BROWN_MUSHROOM_BLOCK, Material.RED_MUSHROOM_BLOCK);
    private static final Set<Material> BAD_SPACE = Set.of(Material.FIRE, Material.SOUL_FIRE, Material.SWEET_BERRY_BUSH,
        Material.WITHER_ROSE, Material.POWDER_SNOW, Material.COBWEB, Material.LAVA, Material.WATER, Material.BUBBLE_COLUMN);

    private final Map<UUID, Long> lastUsed = new HashMap<>();
    private final Set<UUID> searching = new HashSet<>();

    /** The world for a dimension, if the server has it and rtp lets players go there. */
    public Optional<World> world(Dimension dimension) {
        if (dimension != Dimension.OVERWORLD && !config().getBoolean(dimension.id(), true)) return Optional.empty();
        String chosen = config().getString("world", "");
        if (dimension == Dimension.OVERWORLD && !chosen.isBlank()) return Optional.ofNullable(Bukkit.getWorld(chosen));
        return Bukkit.getWorlds().stream().filter(w -> w.getEnvironment() == dimension.environment).findFirst();
    }

    public void teleport(Player player, Dimension dimension) {
        World world = ready(player, dimension);
        // The search starts when the countdown ends, so a spot can't go bad while the player waits
        if (world != null) Teleports.countdown(player, () -> start(player, world, at -> {}));
    }

    /** Teleports without the countdown, for portals. landed gets the spot once the player is there. */
    public void now(Player player, Dimension dimension, Consumer<Location> landed) {
        World world = ready(player, dimension);
        if (world != null) start(player, world, landed);
    }

    /** The world to search, or null after telling the player why they can't go. */
    private World ready(Player player, Dimension dimension) {
        if (SMPCore.get().combat().stops(player)) return null;
        World world = world(dimension).orElse(null);
        if (world == null) {
            player.sendMessage(Text.error("Random teleport to the " + dimension.label() + " is turned off."));
            return null;
        }
        UUID uuid = player.getUniqueId();
        if (searching.contains(uuid)) {
            player.sendMessage(Text.error("You are already being teleported."));
            return null;
        }
        long wait = lastUsed.getOrDefault(uuid, 0L) + Math.min(config().getLong("cooldown-seconds", 10), Long.MAX_VALUE / 4000) * 1000 - System.currentTimeMillis();
        if (wait > 0 && !player.hasPermission(Access.ALL)) {
            long seconds = (wait + 999) / 1000;
            player.sendMessage(Text.error("You need to wait another " + seconds + (seconds == 1 ? " second." : " seconds.")));
            return null;
        }
        return world;
    }

    private void start(Player player, World world, Consumer<Location> landed) {
        if (searching.add(player.getUniqueId())) search(player, world, MAX_TRIES, landed);
    }

    private void search(Player player, World world, int triesLeft, Consumer<Location> landed) {
        int radius = Math.max(1, config().getInt("radius", 10000));
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int x = config().getInt("center-x") + random.nextInt(-radius, radius + 1);
        int z = config().getInt("center-z") + random.nextInt(-radius, radius + 1);
        if (!world.getWorldBorder().isInside(new Location(world, x, 0, z))) {
            next(player, world, triesLeft, landed);
            return;
        }
        world.getChunkAtAsync(x >> 4, z >> 4).thenAccept(chunk -> {
            if (!player.isOnline() || SMPCore.get().combat().stops(player)) { // somebody can hit them during the search
                searching.remove(player.getUniqueId());
                return;
            }
            Location spot = safeSpot(chunk);
            if (spot == null) {
                next(player, world, triesLeft, landed);
                return;
            }
            Location from = player.getLocation();
            spot.setYaw(from.getYaw());
            spot.setPitch(from.getPitch());
            SMPCore.get().cupid().teleport(player, spot).thenAccept(done -> {
                searching.remove(player.getUniqueId());
                if (!done) return;
                lastUsed.put(player.getUniqueId(), System.currentTimeMillis());
                SMPCore.get().effects().tell(player, Text.of("You teleported to a random location.", Text.GRAY));
                landed.accept(spot);
            });
        }).exceptionally(e -> {
            searching.remove(player.getUniqueId());
            SMPCore.get().getLogger().warning("Random teleport failed: " + e);
            return null;
        });
    }

    private void next(Player player, World world, int triesLeft, Consumer<Location> landed) {
        if (triesLeft > 1) {
            search(player, world, triesLeft - 1, landed);
            return;
        }
        searching.remove(player.getUniqueId());
        player.sendMessage(Text.error("Couldn't find a safe spot. Try again."));
    }

    /**
     * Somewhere good to stand in a loaded chunk, checking its columns in random order, or null: safe, not
     * down in a ravine, and with room to walk around. It only looks at this chunk, which is loaded anyway.
     */
    static Location safeSpot(Chunk chunk) {
        World world = chunk.getWorld();
        int lowest = world.getEnvironment() == World.Environment.NETHER ? 32 : rim(chunk) - MAX_DEPTH; // 32: above the lava sea
        List<int[]> columns = new ArrayList<>();
        for (int dx : OFFSETS) for (int dz : OFFSETS) columns.add(new int[] {dx, dz});
        Collections.shuffle(columns);
        for (int[] column : columns) {
            Block ground = ground(world, (chunk.getX() << 4) + column[0], (chunk.getZ() << 4) + column[1], lowest);
            if (ground != null) return ground.getLocation().add(0.5, 1, 0.5);
        }
        return null;
    }

    /** The height that a quarter of the chunk's ground reaches: beside a ravine that's its rim, on a slope the upper part. */
    private static int rim(Chunk chunk) {
        int[] heights = new int[256];
        for (int i = 0; i < 256; i++) {
            heights[i] = chunk.getWorld().getHighestBlockYAt((chunk.getX() << 4) + i / 16, (chunk.getZ() << 4) + i % 16, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        }
        Arrays.sort(heights);
        return heights[192];
    }

    /** The block to stand on in this column, or null if none from lowest up is good. */
    private static Block ground(World world, int x, int z, int lowest) {
        if (world.getEnvironment() == World.Environment.NETHER) {
            // Under the bedrock roof: the lowest good floor
            int top = Math.min(world.getLogicalHeight(), world.getMaxHeight()) - 4;
            for (int y = lowest; y < top; y++) {
                Block block = world.getBlockAt(x, y, z);
                if (standable(block) && high(block) && roomy(block)) return block;
            }
            return null;
        }
        Block block = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (block.getY() <= world.getMinHeight() || block.getY() < lowest || !standable(block) || !roomy(block)) return null;
        if (world.getEnvironment() == World.Environment.NORMAL && isOcean(block)) return null;
        return block;
    }

    /** Whether the ceiling is well above the head, so not a low cave between the big ones. */
    private static boolean high(Block ground) {
        for (int up = 3; up <= MIN_CEILING; up++) if (ground.getRelative(0, up, 0).getType().isSolid()) return false;
        return true;
    }

    /** Whether somebody can walk around from here: not on a ledge, a treetop or in a closed pocket. Stays in the chunk. */
    private static boolean roomy(Block ground) {
        Set<Block> reached = new HashSet<>(Set.of(ground));
        Deque<Block> next = new ArrayDeque<>(reached);
        while (!next.isEmpty() && reached.size() < MIN_ROOM) {
            Block from = next.poll();
            for (BlockFace side : SIDES) {
                // One block up, or down as far as it doesn't hurt
                for (int dy = 1; dy >= -3; dy--) {
                    Block to = from.getRelative(side.getModX(), dy, side.getModZ());
                    if (to.getX() >> 4 != ground.getX() >> 4 || to.getZ() >> 4 != ground.getZ() >> 4) break;
                    if (standable(to)) {
                        if (reached.add(to)) next.add(to);
                        break;
                    }
                    if (to.getType().isSolid()) break; // a wall
                }
            }
        }
        return reached.size() >= MIN_ROOM;
    }

    /** Solid, dry, harmless ground with two free blocks above it. */
    private static boolean standable(Block ground) {
        Material type = ground.getType();
        if (!type.isSolid() || BAD_GROUND.contains(type) || Tag.LEAVES.isTagged(type) || Tag.WART_BLOCKS.isTagged(type) || wet(ground)) return false;
        return free(ground.getRelative(0, 1, 0)) && free(ground.getRelative(0, 2, 0));
    }

    private static boolean free(Block block) {
        return !block.getType().isSolid() && !block.isLiquid() && !BAD_SPACE.contains(block.getType()) && !wet(block);
    }

    private static boolean wet(Block block) {
        return block.getBlockData() instanceof Waterlogged waterlogged && waterlogged.isWaterlogged();
    }

    /** Ice over a frozen ocean is solid, but still the ocean. */
    private static boolean isOcean(Block block) {
        return block.getWorld().getBiome(block.getLocation()).getKey().getKey().contains("ocean");
    }

    /** The rtp section, falling back to the defaults in the jar's config.yml. */
    private static ConfigurationSection config() {
        return SMPCore.get().getConfig().getConfigurationSection("rtp");
    }
}
