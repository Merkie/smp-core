package tools.archers.smpcore.economy;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.archers.smpcore.Database;

class AccountsTest {
    @TempDir Path temporary;

    @Test
    void overflowCannotConvertBalancesToSqliteFloatsOrLoseATransfer() throws Exception {
        try (Database db = new Database(temporary.resolve("test.db").toFile())) {
            Accounts accounts = new Accounts(db, () -> 0);
            UUID sender = UUID.randomUUID(), receiver = UUID.randomUUID();
            accounts.create(sender, "Sender");
            accounts.create(receiver, "Receiver");
            accounts.set(sender, 500);
            accounts.set(receiver, Long.MAX_VALUE);
            assertThrows(ArithmeticException.class, () -> db.transaction(() -> {
                assertTrue(accounts.withdraw(sender, 100));
                accounts.deposit(receiver, 100);
            }));
            assertEquals(500, accounts.balance(sender));
            assertEquals(Long.MAX_VALUE, accounts.balance(receiver));
            assertEquals("integer", db.first("SELECT typeof(balance) FROM players WHERE uuid = ?", r -> r.getString(1), receiver).orElseThrow());
            assertThrows(IllegalArgumentException.class, () -> accounts.withdraw(sender, -1));
            accounts.addSold(receiver, Long.MAX_VALUE);
            accounts.addSold(receiver, 1);
            assertEquals(Long.MAX_VALUE, db.number("SELECT money_sold FROM players WHERE uuid = ?", receiver));
            Shards shards = new Shards(db);
            shards.set(receiver, Long.MAX_VALUE);
            assertThrows(ArithmeticException.class, () -> shards.add(receiver, 1));
            assertEquals(Long.MAX_VALUE, shards.balance(receiver));
            assertThrows(IllegalArgumentException.class, () -> shards.take(receiver, -1));
        }
    }
}
