package tools.archers.smpcore.spawners;

import static org.junit.jupiter.api.Assertions.*;
import java.util.SplittableRandom;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

class SpawnerLootTest {
    @Test
    void bagelRatesAreTheFiveMinuteCountsPerSpawnerPerHour() {
        var cow = SpawnerLoot.BAGEL.get(EntityType.COW);
        assertEquals(Material.LEATHER, cow.get(0).item());
        assertEquals(98 * 12.0 / 47, cow.get(0).perHour(), 1e-9);
        assertEquals(108, SpawnerLoot.BAGEL.get(EntityType.BLAZE).get(0).perHour(), 1e-9);
        assertTrue(SpawnerLoot.supported("bagel", EntityType.SPIDER), "unmeasured classic mobs fall back to donut drops");
        assertFalse(SpawnerLoot.supported("bagel", EntityType.ZOMBIE));
        assertFalse(SpawnerLoot.supported("vanilla", EntityType.COW));
    }

    @Test
    void defaultRollsAddUpToTheMeasuredHourlyRate() {
        var random = new SplittableRandom(1);
        for (var rates : SpawnerLoot.BAGEL.values()) {
            for (var rate : rates) {
                double chance = rate.perHour() / SpawnerLoot.DEFAULT_ROLLS_PER_HOUR;
                long total = 0;
                int hours = 2000;
                for (int i = 0; i < hours * (int) SpawnerLoot.DEFAULT_ROLLS_PER_HOUR; i++) total += SpawnerLoot.count(chance, random);
                assertEquals(rate.perHour(), (double) total / hours, rate.perHour() * 0.02, rate.item().toString());
            }
        }
        assertEquals(3, SpawnerLoot.count(3.0, random));
    }
}
