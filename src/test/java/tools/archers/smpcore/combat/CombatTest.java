package tools.archers.smpcore.combat;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.economy.Accounts;

class CombatTest {
    @TempDir Path temporary;

    @Test
    void neverShowsZeroWhileItStillCounts() {
        assertEquals(15, Combat.seconds(15_000));
        assertEquals(15, Combat.seconds(14_001));
        assertEquals(1, Combat.seconds(1));
        assertEquals(0, Combat.seconds(0));
        assertEquals(0, Combat.seconds(-5000));
    }

    @Test
    void aPrefixIsNoWayAroundABlockedCommand() {
        assertEquals("ec", Combat.bare("essentials:EC"));
        assertEquals("spawn", Combat.bare("Spawn"));
    }

    @Test
    void theHighestBountyComesFirst() throws Exception {
        try (Database db = new Database(temporary.resolve("test.db").toFile())) {
            Accounts accounts = new Accounts(db, () -> 0);
            Bounties bounties = new Bounties(db, accounts);
            UUID low = UUID.randomUUID(), high = UUID.randomUUID();
            accounts.create(low, "Low");
            accounts.create(high, "High");
            db.update("INSERT INTO bounties (uuid, amount) VALUES (?, 5), (?, 7)", low, high);
            assertEquals(List.of("High", "Low"), bounties.all().stream().map(Bounties.Bounty::name).toList());
            assertEquals(7, bounties.amount(high));
            assertEquals(0, bounties.amount(UUID.randomUUID()));
        }
    }
}
