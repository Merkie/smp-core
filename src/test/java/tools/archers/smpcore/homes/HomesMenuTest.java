package tools.archers.smpcore.homes;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class HomesMenuTest {
    @Test
    void homesFitInARowBesideATeamHome() {
        assertEquals(List.of(2, 3, 4, 5, 6), columns(5, false));
        assertEquals(List.of(3, 4, 5, 6, 7), columns(5, true));
        assertEquals(List.of(1, 2, 3, 5, 6, 7), columns(6, false));
        assertEquals(List.of(3, 4, 5, 6, 7, 8), columns(6, true));
        assertEquals(List.of(0, 1, 2, 3, 5, 6, 7, 8), columns(8, false));
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8), columns(8, true));
    }

    private static List<Integer> columns(int slots, boolean shared) {
        return IntStream.rangeClosed(1, slots).map(slot -> HomesMenu.column(slot, slots, shared)).boxed().toList();
    }
}
