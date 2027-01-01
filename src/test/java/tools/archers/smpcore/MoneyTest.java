package tools.archers.smpcore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class MoneyTest {
    @Test
    void briefShowsThreeDigitsRoundedDown() {
        assertEquals("$0.5", Money.brief(50));
        assertEquals("$1.5", Money.brief(150));
        assertEquals("$120", Money.brief(12_000));
        assertEquals("$1.1K", Money.brief(110_000));
        assertEquals("$10.5K", Money.brief(1_050_000));
        assertEquals("$98K", Money.brief(9_800_000));
        assertEquals("$302K", Money.brief(30_200_000));
        assertEquals("$999K", Money.brief(99_999_900));
        assertEquals("$2.14B", Money.brief(214_748_364_700L));
        assertEquals("$1.68M", Money.brief(168_999_900));
        assertEquals("$16.8M", Money.brief(1_689_999_900));
        assertEquals("$1.99M", Money.brief(199_999_999));
        assertEquals("$0", Money.brief(0));
    }

    @Test
    void numberHasNoSign() {
        assertEquals("1.64B", Money.number(1_640_000_000));
        assertEquals("159K", Money.number(159_968));
        assertEquals("500K", Money.number(500_000));
        assertEquals("878M", Money.number(878_400_000));
        assertEquals("99.8M", Money.number(99_870_000));
        assertEquals("19", Money.number(19));
    }

    @Test
    void fullShowsCents() {
        assertEquals("$32,242.50", Money.full(3_224_250));
        assertEquals("$0.00", Money.full(0));
    }

    @Test
    void parseAcceptsSuffixes() {
        assertEquals(150_000, Money.parse("1.5k"));
        assertEquals(150, Money.parse("1.5"));
        assertEquals(200_000_000, Money.parse("$2,000,000"));
        assertEquals(100_000_000_000L, Money.parse("1b"));
        assertEquals(-1, Money.parse("abc"));
        assertEquals(-1, Money.parse("-5"));
        assertEquals(-1, Money.parse("0.001"));
        assertEquals(-1, Money.parse(""));
        assertEquals(50, Money.parse(".5"));
        assertEquals(-1, Money.parse("."));
        assertEquals(-1, Money.parse("k"));
    }

    @Test
    void numbersThatWouldTakeMinutesToWriteOutAreRefused() {
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
            for (String typed : List.of("1e2000000000", "1e20000000", "1e-20000000", "1e3", "9".repeat(5000), "0." + "0".repeat(5000) + "1")) {
                assertEquals(-1, Money.parse(typed));
                assertEquals(-1, Money.count(typed));
            }
        });
    }

    @Test
    void countsUseTheWholeLongRangeWithoutConvertingThroughCents() {
        assertEquals(Long.MAX_VALUE, Money.count("9223372036854775807"));
        assertEquals(-1, Money.count("9223372036854775808"));
        assertEquals(33_000_000L, Money.count("33m"));
        assertEquals(-1, Money.count("1.1"));
        assertEquals("-9223Q", Money.number(Long.MIN_VALUE));
        assertEquals("-$92.2Q", Money.brief(Long.MIN_VALUE));
    }
}
