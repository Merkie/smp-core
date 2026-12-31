package tools.archers.smpcore.admin;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.archers.smpcore.Database;

class PlusTest {
    private static final long DAY = 86_400_000;

    @Test
    void aTimedGrantNeverShortensALongerOne(@TempDir Path folder) throws Exception {
        try (var db = new Database(folder.resolve("plus.db").toFile())) {
            var plus = new Plus(null, db);
            UUID player = UUID.randomUUID();
            long now = System.currentTimeMillis();
            assertFalse(plus.granted(player));
            assertFalse(plus.grantUntil(player, now - 1));
            assertTrue(plus.grantUntil(player, now + 30 * DAY));
            assertFalse(plus.grantUntil(player, now + DAY));
            assertEquals(now + 30 * DAY, plus.until(player));
            assertTrue(plus.grant(player));
            assertFalse(plus.grant(player));
            assertFalse(plus.grantUntil(player, now + 60 * DAY));
            assertEquals(Plus.FOREVER, plus.until(player));
            assertTrue(plus.revoke(player));
            assertFalse(plus.granted(player));
        }
    }

    @Test
    void boughtDaysAddUpAndAVotesDayDoesNot(@TempDir Path folder) throws Exception {
        try (var db = new Database(folder.resolve("days.db").toFile())) {
            var plus = new Plus(null, db);
            UUID player = UUID.randomUUID();
            long now = System.currentTimeMillis();
            assertTrue(plus.extend(player, Duration.ofDays(10)));
            assertTrue(plus.extend(player, Duration.ofDays(30)));
            assertTrue(plus.extend(player, Duration.ofDays(7)));
            assertEquals(now + 47 * DAY, plus.until(player), 5_000);
            assertFalse(plus.grantUntil(player, now + DAY));
            assertEquals(now + 47 * DAY, plus.until(player), 5_000);
            assertTrue(plus.grant(player));
            assertFalse(plus.extend(player, Duration.ofDays(30)));
            assertEquals(Plus.FOREVER, plus.until(player));
        }
    }

    @Test
    void ranksFromBeforeTheyCouldEndStayForGood(@TempDir Path folder) throws Exception {
        var file = folder.resolve("old.db").toFile();
        UUID player = UUID.randomUUID();
        try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite:" + file); var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE plus (uuid TEXT PRIMARY KEY, granted INTEGER NOT NULL)");
            statement.execute("INSERT INTO plus VALUES ('" + player + "', 5)");
        }
        try (var db = new Database(file)) {
            assertEquals(Plus.FOREVER, new Plus(null, db).until(player));
        }
    }
}
