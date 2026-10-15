package tools.archers.smpcore.spawners;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

/** Shop spawner drops for the bagel and donut profiles. Mobs a profile doesn't cover use their vanilla loot table. */
final class SpawnerLoot {
    private SpawnerLoot() {}

    /** One item a spawner makes: perHour is one spawner's output in an hour at the default cycle settings. */
    record Rate(Material item, double perHour) {
        /** Each spawner stack was watched for 5 minutes on BagelSMP; items counted, times 12, per spawner. */
        static Rate measured(Material item, int items, int spawners) {
            return new Rate(item, items * 12.0 / spawners);
        }
    }

    /** Rolls per spawner per hour at the defaults (2 mobs every 25 seconds), which the bagel rates are relative to. */
    static final double DEFAULT_ROLLS_PER_HOUR = 3600.0 / 25 * 2;

    /** Measured on BagelSMP on 2026-10-15, from one stack of each spawner type. */
    static final Map<EntityType, List<Rate>> BAGEL = Map.of(
        EntityType.BLAZE, List.of(Rate.measured(Material.BLAZE_ROD, 513, 57)),
        EntityType.PIG, List.of(Rate.measured(Material.PORKCHOP, 9, 1)),
        EntityType.COW, List.of(Rate.measured(Material.LEATHER, 98, 47), Rate.measured(Material.BEEF, 325, 47)),
        EntityType.SKELETON, List.of(Rate.measured(Material.BONE, 188, 40), Rate.measured(Material.ARROW, 172, 40)),
        EntityType.IRON_GOLEM, List.of(Rate.measured(Material.IRON_INGOT, 67, 11), Rate.measured(Material.POPPY, 32, 11)),
        EntityType.CREEPER, List.of(Rate.measured(Material.GUNPOWDER, 54, 6)));

    static boolean supported(String profile, EntityType mob) {
        return switch (profile) {
            case "bagel" -> BAGEL.containsKey(mob) || donut(mob);
            case "donut" -> donut(mob);
            default -> false;
        };
    }

    /** One mob's drops. Bagel rates are spread over the default rolls, so the defaults reproduce Bagel's hourly output. */
    static List<ItemStack> roll(String profile, EntityType mob) {
        List<ItemStack> drops = new ArrayList<>(2);
        var rates = profile.equals("bagel") ? BAGEL.get(mob) : null;
        if (rates != null) {
            for (Rate rate : rates) {
                int amount = count(rate.perHour() / DEFAULT_ROLLS_PER_HOUR, ThreadLocalRandom.current());
                if (amount > 0) drops.add(new ItemStack(rate.item(), amount));
            }
            return drops;
        }
        switch (mob) {
            case PIG -> add(drops, Material.PORKCHOP, 1, 3);
            case COW -> add(drops, Material.BEEF, 1, 3);
            case SPIDER -> {
                add(drops, Material.STRING, 0, 2);
                if (ThreadLocalRandom.current().nextInt(3) == 0) add(drops, Material.SPIDER_EYE, 1, 1);
            }
            case ZOMBIFIED_PIGLIN -> add(drops, Material.GOLD_NUGGET, 0, 1);
            case SKELETON -> { add(drops, Material.BONE, 0, 2); add(drops, Material.ARROW, 0, 2); }
            case BLAZE -> add(drops, Material.BLAZE_POWDER, 0, 1);
            case CREEPER -> add(drops, Material.GUNPOWDER, 0, 2);
            case IRON_GOLEM -> add(drops, Material.IRON_INGOT, 3, 5);
            default -> throw new IllegalArgumentException("No classic drop table for " + mob);
        }
        return drops;
    }

    /** A whole number averaging `expected`: its whole part, plus one more with the chance of its fraction. */
    static int count(double expected, RandomGenerator random) {
        int whole = (int) expected;
        return whole + (random.nextDouble() < expected - whole ? 1 : 0);
    }

    private static boolean donut(EntityType mob) {
        return switch (mob) {
            case PIG, COW, SPIDER, ZOMBIFIED_PIGLIN, SKELETON, BLAZE, CREEPER, IRON_GOLEM -> true;
            default -> false;
        };
    }

    private static void add(List<ItemStack> drops, Material item, int min, int max) {
        int amount = ThreadLocalRandom.current().nextInt(min, max + 1);
        if (amount > 0) drops.add(new ItemStack(item, amount));
    }
}
