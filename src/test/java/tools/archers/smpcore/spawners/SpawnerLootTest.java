package tools.archers.smpcore.spawners;

import static org.junit.jupiter.api.Assertions.*;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.SplittableRandom;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.archers.smpcore.Database;

class SpawnerLootTest {
    @AfterEach
    void cleanup() {
        SpawnerLoot.resetOverrides();
    }

    @Test
    void bagelRatesAreTheFiveMinuteCountsPerSpawnerPerHour() {
        var cow = SpawnerLoot.BAGEL.get(SpawnerType.of(EntityType.COW));
        assertEquals(Material.LEATHER, cow.get(0).item());
        assertEquals(98 * 12.0 / 47, cow.get(0).perHour(), 1e-9);
        assertEquals(108, SpawnerLoot.BAGEL.get(SpawnerType.of(EntityType.BLAZE)).get(0).perHour(), 1e-9);
        assertTrue(SpawnerLoot.supported("bagel", SpawnerType.of(EntityType.SPIDER)), "unmeasured classic mobs fall back to donut drops");
        assertFalse(SpawnerLoot.supported("bagel", SpawnerType.of(EntityType.ZOMBIE)));
        assertFalse(SpawnerLoot.supported("vanilla", SpawnerType.of(EntityType.COW)));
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

    @Test
    void spawnersYamlLoadsAllNineShopMobsAndMatchesMeasuredBaselines() {
        var yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(getClass().getResourceAsStream("/spawners.yml"), StandardCharsets.UTF_8));
        SpawnerLoot.load(yaml, null);
        assertTrue(SpawnerLoot.supported("bagel", SpawnerType.of(EntityType.ZOMBIE)), "spawners.yml configures zombie rates");
        assertEquals(108.0, SpawnerLoot.bagelRates(SpawnerType.of(EntityType.BLAZE)).get(0).perHour(), 1e-6);
        assertEquals(98 * 12.0 / 47, SpawnerLoot.bagelRates(SpawnerType.of(EntityType.COW)).get(0).perHour(), 1e-4);
        assertEquals(67 * 12.0 / 11, SpawnerLoot.bagelRates(SpawnerType.of(EntityType.IRON_GOLEM)).get(0).perHour(), 1e-4);
    }

    @Test
    void blockSpawnersMakeTheirBlockInEveryProfile() {
        var log = SpawnerType.parse("minecraft:oak_log");
        assertEquals(new SpawnerType(null, Material.OAK_LOG), log);
        assertEquals("oak_log", log.key());
        assertEquals("Oak Log", log.displayName());
        assertEquals(SpawnerType.of(EntityType.PIG), SpawnerType.parse("pig"));
        assertNull(SpawnerType.parse("air"));
        assertNull(SpawnerType.parse("player"));
        assertNull(SpawnerType.parse("nonsense"));
        for (String profile : new String[] {"bagel", "donut", "vanilla"}) {
            assertTrue(SpawnerLoot.supported(profile, log), profile);
            assertEquals(java.util.Map.of(Material.OAK_LOG, 1080.0), SpawnerLoot.expectedPerHour(profile, log, 10, 1.0, 25, 2), profile);
            long made = SpawnerLoot.rollBatch(profile, log, 288_000, new SplittableRandom(7)).get(Material.OAK_LOG);
            assertEquals(108_000, made, 1_500, profile);
        }

        var yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(getClass().getResourceAsStream("/spawners.yml"), StandardCharsets.UTF_8));
        SpawnerLoot.load(yaml, null);
        assertTrue(SpawnerLoot.knownTypes().contains(log));
        assertTrue(SpawnerLoot.knownTypes().contains(SpawnerType.parse("cobblestone")));
    }

    @Test
    void boostedBatchRollsAndBenchmarkScaleLinearlyWithRate() {
        var random = new SplittableRandom(42);
        // 10 blaze spawners at 10x rate = 10,800 rods/hr vs 1,080 rods/hr Bagel 1x baseline
        var res = SpawnerLoot.benchmark("bagel", SpawnerType.of(EntityType.BLAZE), 10, 100.0, 10.0, 25, 2, random);
        assertTrue(res.measuredOnBagel());
        assertEquals(1, res.drops().size());
        var rods = res.drops().get(0);
        assertEquals(Material.BLAZE_ROD, rods.item());
        assertEquals(10_800.0, rods.expectedPerHour(), 1e-6);
        assertEquals(1_080.0, rods.bagelBaselinePerHour(), 1e-6);
        assertEquals(10_800.0, rods.simulatedPerHour(), 10_800.0 * 0.02);

        // Huge boosted batch (>2048 rolls) uses fast analytical sampling and stays accurate
        var huge = SpawnerLoot.rollBatch("bagel", SpawnerType.of(EntityType.COW), 288_000, random); // 1000 spawner-hours
        assertEquals(98 * 12.0 / 47 * 1000, huge.get(Material.LEATHER), 500.0);
        assertEquals(325 * 12.0 / 47 * 1000, huge.get(Material.BEEF), 600.0);
    }

    @Test
    void rateParsingAndFormattingAcceptsMultipliersAndRejectsJunk() {
        assertEquals(1.0, Spawners.parseRate("1"));
        assertEquals(10.0, Spawners.parseRate("10x"));
        assertEquals(2.5, Spawners.parseRate(" 2.5X "));
        assertEquals(0.5, Spawners.parseRate("0.5"));
        assertEquals("10x", Spawners.formatRate(10.0));
        assertEquals("2.5x", Spawners.formatRate(2.5));
        assertThrows(IllegalArgumentException.class, () -> Spawners.parseRate("0"));
        assertThrows(IllegalArgumentException.class, () -> Spawners.parseRate("-2"));
        assertThrows(IllegalArgumentException.class, () -> Spawners.parseRate("99999"));
        assertThrows(IllegalArgumentException.class, () -> Spawners.parseRate("fast"));
    }

    @Test
    void databaseMigratesLegacySpawnersTableWithoutRateColumn(@TempDir Path tempDir) throws Exception {
        File file = tempDir.resolve("legacy.db").toFile();
        try (var conn = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
             var st = conn.createStatement()) {
            st.execute("CREATE TABLE spawners (world TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, mob TEXT NOT NULL, count INTEGER NOT NULL, loot BLOB NOT NULL, PRIMARY KEY (world, x, y, z))");
            st.execute("INSERT INTO spawners VALUES ('world', 1, 64, 2, 'blaze', 5, X'')");
        }
        try (var db = new Database(file)) {
            var rows = db.query("SELECT mob, count, rate FROM spawners", r -> r.getString(1) + ":" + r.getInt(2) + ":" + r.getDouble(3));
            assertEquals(1, rows.size());
            assertEquals("blaze:5:1.0", rows.get(0));
        }
    }
}
