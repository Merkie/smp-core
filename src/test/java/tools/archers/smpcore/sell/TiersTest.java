package tools.archers.smpcore.sell;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TiersTest {
    private final Tiers tiers = new Tiers(Tiers.DEFAULT_THRESHOLDS, new BigDecimal("0.1"));

    @Test
    void multiplierFollowsMoneyEarned() {
        assertEquals("1.0x", Tiers.label(tiers.multiplierFor(0)));
        assertEquals("1.0x", Tiers.label(tiers.multiplierFor(2_499_999)));
        assertEquals("1.1x", Tiers.label(tiers.multiplierFor(2_500_000)));
        assertEquals("2.0x", Tiers.label(tiers.multiplierFor(100_000_000_000L)));
        assertEquals("3.0x", Tiers.label(tiers.multiplierFor(64_000_000_000_000L)));
        assertEquals("3.0x", Tiers.label(tiers.multiplierFor(Long.MAX_VALUE)));
    }

    @Test
    void payoutRoundsDownToACent() {
        assertEquals(1_100, Tiers.apply(1_000, new BigDecimal("1.1")));
        assertEquals(36, Tiers.apply(33, new BigDecimal("1.1")));
    }

    @Test
    void percentOfATier() {
        assertEquals("0.0%", tiers.percent(0, 0));
        assertEquals("50.0%", tiers.percent(1_250_000, 0));
        assertEquals("100.0%", tiers.percent(9_000_000, 0));
    }
}
