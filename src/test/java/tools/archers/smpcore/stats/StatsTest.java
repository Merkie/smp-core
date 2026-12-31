package tools.archers.smpcore.stats;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.economy.Accounts;

class StatsTest {
    @Test
    void ownPlaceIsThePlaceInTheListAlsoWhenOthersHaveTheSame(@TempDir Path folder) throws Exception {
        try (var db = new Database(folder.resolve("stats.db").toFile())) {
            var accounts = new Accounts(db, () -> 0);
            var stats = new Stats(db);
            // Two with the same name: one of them left before the other took it
            for (String name : new String[] {"Zoe", "amy", "Ben", "Rich", "Ben", "Cleo"}) {
                UUID uuid = UUID.randomUUID();
                accounts.create(uuid, name);
                if (name.equals("Rich")) accounts.set(uuid, 500);
            }
            var list = stats.page(Board.MONEY, 0, 45);
            assertEquals(6, list.size());
            assertEquals("Rich", list.getFirst().name());
            for (int i = 0; i < list.size(); i++) assertEquals(i + 1, stats.rank(Board.MONEY, list.get(i).uuid()), list.get(i).name());
            assertEquals(list.subList(4, 6), stats.page(Board.MONEY, 2, 2));
        }
    }
}
