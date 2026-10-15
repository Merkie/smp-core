package tools.archers.smpcore.spawners;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

/** Classic Donut drop types. Roll counts use vanilla-style ranges; exact server rates are unpublished. */
final class SpawnerLoot {
    private SpawnerLoot() {}

    static boolean supported(EntityType mob) {
        return switch (mob) {
            case PIG, COW, SPIDER, ZOMBIFIED_PIGLIN, SKELETON, BLAZE, CREEPER, IRON_GOLEM -> true;
            default -> false;
        };
    }

    static List<ItemStack> roll(EntityType mob) {
        List<ItemStack> drops = new ArrayList<>(2);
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

    private static void add(List<ItemStack> drops, Material item, int min, int max) {
        int amount = ThreadLocalRandom.current().nextInt(min, max + 1);
        if (amount > 0) drops.add(new ItemStack(item, amount));
    }
}
