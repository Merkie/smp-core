package tools.archers.smpcore.economy;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.orders.Orders;

class NpcsTest {
    @TempDir Path temporary;

    private static Npcs.Row row(UUID uuid, String name, long balance) {
        return new Npcs.Row(uuid, name, balance, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
    }

    @Test
    void npcsHaveRowsLikePlayersAndRealPlayersAreNeverTouched() throws Exception {
        try (Database db = new Database(temporary.resolve("test.db").toFile())) {
            Accounts accounts = new Accounts(db, () -> 0);
            Npcs npcs = new Npcs(db);
            UUID real = UUID.randomUUID(), npc = UUID.randomUUID();
            accounts.create(real, "Real");
            accounts.set(real, 500);
            npcs.save(List.of(row(npc, "Npc", 100), row(real, "Impostor", 1)));
            npcs.save(List.of(row(npc, "Npc", 900)));
            assertEquals(900, accounts.balance(npc));
            assertEquals(4, db.number("SELECT kills FROM players WHERE uuid = ?", npc));
            assertEquals(500, accounts.balance(real));
            assertEquals("Real", accounts.name(real));
            assertEquals(List.of("Real"), accounts.names(), "admin commands suggest real players");
            assertEquals(1, npcs.clear());
            assertEquals(0, npcs.count());
            assertTrue(accounts.exists(real));
        }
    }

    @Test
    void aDatabaseFromBeforeNpcsHasOnlyRealPlayers() throws Exception {
        var file = temporary.resolve("old.db");
        try (Database db = new Database(file.toFile())) {
            new Accounts(db, () -> 0).create(UUID.randomUUID(), "Old");
        }
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + file); var statement = connection.createStatement()) {
            statement.execute("ALTER TABLE players DROP COLUMN npc");
        }
        try (Database db = new Database(file.toFile())) {
            assertEquals(0, new Npcs(db).count());
            assertEquals(List.of("Old"), new Accounts(db, () -> 0).names());
        }
    }

    @Test
    void anNpcsOrderIsOnlyInMemoryAndRefundsNobody() throws Exception {
        try (Database db = new Database(temporary.resolve("test.db").toFile())) {
            Accounts accounts = new Accounts(db, () -> 0);
            Npcs npcs = new Npcs(db);
            UUID npc = UUID.randomUUID();
            npcs.save(List.of(row(npc, "Npc", 100)));
            Orders orders = new Orders(db, accounts);
            var order = orders.show(npc, "Npc", "stone", 10, 2, 100, 0, Long.MAX_VALUE);
            assertTrue(order.npc());
            assertEquals(0, db.number("SELECT COUNT(*) FROM orders"));
            orders.progress(order, 6);
            assertEquals(4, order.remaining());
            orders.cancel(order);
            assertFalse(order.open());
            assertTrue(orders.get(order.id()).isEmpty());
            assertEquals(100, accounts.balance(npc));
            var full = orders.show(npc, "Npc", "stone", 10, 2, 100, 0, Long.MAX_VALUE);
            orders.progress(full, 10);
            assertTrue(orders.open().isEmpty());
        }
    }
}
