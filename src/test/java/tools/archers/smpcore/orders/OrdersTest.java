package tools.archers.smpcore.orders;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.economy.Accounts;

class OrdersTest {
    @TempDir Path temporary;

    @Test
    void failedRefundKeepsEscrowOpenInBothCacheAndDatabase() throws Exception {
        try (Database db = new Database(temporary.resolve("test.db").toFile())) {
            var accounts = new Accounts(db, () -> 0);
            UUID owner = UUID.randomUUID();
            accounts.create(owner, "Owner");
            accounts.set(owner, Long.MAX_VALUE);
            long id = db.insert("INSERT INTO orders (owner, owner_name, item, amount, delivered, price, created, expires, open, stored) VALUES (?, 'Owner', 'stone', 10, 0, 100, 0, ?, 1, ?)", owner, Long.MAX_VALUE, Order.pack(List.of()));
            var orders = new Orders(db, accounts);
            var order = orders.get(id).orElseThrow();
            assertThrows(ArithmeticException.class, () -> orders.cancel(order));
            assertTrue(order.open());
            assertEquals(1, db.number("SELECT open FROM orders WHERE id = ?", id));
            assertEquals(Long.MAX_VALUE, accounts.balance(owner));
            accounts.set(owner, 0);
            orders.cancel(order);
            assertEquals(1000, accounts.balance(owner));
            assertFalse(order.open());
            assertTrue(orders.get(id).isEmpty());
            orders.cancel(order);
            assertEquals(1000, accounts.balance(owner), "refund can only happen once");
        }
    }
}
