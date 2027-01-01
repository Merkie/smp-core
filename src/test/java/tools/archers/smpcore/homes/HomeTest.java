package tools.archers.smpcore.homes;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.bukkit.DyeColor;
import org.junit.jupiter.api.Test;

class HomeTest {
    @Test
    void isFoundByNumberOrName() {
        Home named = new Home(UUID.randomUUID(), 2, "Big Base", "world", 0, 0, 0, DyeColor.RED, false);
        assertTrue(named.isCalled("2"));
        assertTrue(named.isCalled("big base"));
        assertFalse(named.isCalled("big"));
        Home unnamed = new Home(UUID.randomUUID(), 1, null, "world", 0, 0, 0, DyeColor.RED, false);
        assertTrue(unnamed.isCalled("1"));
        assertFalse(unnamed.isCalled("null"));
    }
}
