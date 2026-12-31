package tools.archers.smpcore.amethyst;

import static org.junit.jupiter.api.Assertions.*;
import java.io.File;
import java.nio.file.Path;
import java.util.SplittableRandom;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.crates.CrateFileTest;
import tools.archers.smpcore.crates.CrateType;
import tools.archers.smpcore.crates.Crates;

class AmethystAndCratesTest {
    @Test
    void giftBoxRollsBetweenOneAndThreeAmethystItemsAtExpectedOdds() {
        var rng = new SplittableRandom(7);
        int one = 0, two = 0, three = 0;
        int trials = 10_000;
        for (int i = 0; i < trials; i++) {
            int n = AmethystItems.rollGiftBox(rng).size();
            assertTrue(n >= 1 && n <= 3);
            if (n == 1) one++;
            else if (n == 2) two++;
            else three++;
        }
        // Expected: P(1)=0.375, P(2)=0.50, P(3)=0.125 (50% 2nd, 25% 3rd independent)
        assertEquals(0.375, one / (double) trials, 0.025);
        assertEquals(0.500, two / (double) trials, 0.025);
        assertEquals(0.125, three / (double) trials, 0.025);
    }

    @Test
    void selfDestructTimerFormatsCleanly() {
        assertEquals("3d 0h 0m", AmethystItems.formatTimer(3L * 86400_000));
        assertEquals("2d 5h 1m", AmethystItems.formatTimer((2L * 86400 + 5 * 3600 + 60) * 1000));
        assertEquals("12m 30s", AmethystItems.formatTimer((12L * 60 + 30) * 1000));
        assertEquals("0m 0s", AmethystItems.formatTimer(-5000));
    }

    @Test
    void bucketUsesLabelCountsDownFromOneHundred() {
        assertEquals(100, AmethystItems.BUCKET_USES);
        assertEquals("100/100", AmethystItems.usesLabel(100));
        assertEquals("1/100", AmethystItems.usesLabel(1));
        assertEquals("0/100", AmethystItems.usesLabel(-3));
        assertTrue(AmethystItems.Type.parse("water_bucket").orElseThrow().bucket());
        assertTrue(AmethystItems.Type.parse("lava-bucket").orElseThrow().bucket());
        assertFalse(AmethystItems.Type.DRILL.bucket());
    }

    @Test
    void shardBoosterPersistsAndExtendsDuration(@TempDir Path tempDir) throws Exception {
        File dbFile = tempDir.resolve("boosters.db").toFile();
        UUID id = UUID.randomUUID();
        try (var db = new Database(dbFile)) {
            var boosters = new ShardBoosters(db);
            assertEquals(1L, boosters.multiplier(id));
            boosters.activate(id, 3_600_000L);
            assertEquals(4L, boosters.multiplier(id));
            long firstRem = boosters.remaining(id).toMillis();
            assertTrue(firstRem > 3_500_000L && firstRem <= 3_600_000L);
            boosters.activate(id, 3_600_000L);
            assertTrue(boosters.remaining(id).toMillis() > 7_000_000L);
        }
        try (var db = new Database(dbFile)) {
            var reloaded = new ShardBoosters(db);
            assertEquals(4L, reloaded.multiplier(id));
        }
    }

    @Test
    void crateKeyBalancesPersistAndRejectOverdraft(@TempDir Path tempDir) throws Exception {
        File dbFile = tempDir.resolve("crates.db").toFile();
        UUID id = UUID.randomUUID();
        CrateType.use(CrateFileTest.shipped());
        CrateType AMETHYST = CrateType.named("amethyst");
        try (var db = new Database(dbFile)) {
            var crates = new Crates(db);
            assertEquals(0L, crates.keys(id, AMETHYST));
            assertFalse(crates.takeKeys(id, AMETHYST, 1));
            crates.addKeys(id, AMETHYST, 3);
            assertEquals(3L, crates.keys(id, AMETHYST));
            assertTrue(crates.takeKeys(id, AMETHYST, 2));
            assertEquals(1L, crates.keys(id, AMETHYST));
            assertFalse(crates.takeKeys(id, AMETHYST, 2));
            assertEquals(1L, crates.keys(id, AMETHYST));
        }
        try (var db = new Database(dbFile)) {
            var reloaded = new Crates(db);
            assertEquals(1L, reloaded.keys(id, AMETHYST));
            assertEquals(0L, reloaded.keys(id, CrateType.named("gold")));
        }
    }
}
