package tools.archers.smpcore.sell;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Sell-multiplier tiers for one category. Reaching each money threshold (cumulative, in cents)
 * adds one step to the multiplier: with BagelSMP's defaults, $25K sold gives 1.1x and $640B gives 3.0x.
 */
public final class Tiers {
    /** BagelSMP's thresholds, in dollars. */
    public static final List<Long> DEFAULT_THRESHOLDS = List.of(
        25_000L, 150_000L, 500_000L, 1_000_000L, 5_000_000L, 25_000_000L, 250_000_000L, 550_000_000L,
        850_000_000L, 1_000_000_000L, 2_000_000_000L, 4_000_000_000L, 8_000_000_000L, 10_000_000_000L,
        20_000_000_000L, 40_000_000_000L, 80_000_000_000L, 160_000_000_000L, 320_000_000_000L, 640_000_000_000L);

    private final long[] thresholds;
    private final BigDecimal step;

    public Tiers(List<Long> thresholdDollars, BigDecimal step) {
        if (thresholdDollars.isEmpty() || thresholdDollars.size() > 20 || step.signum() < 0) throw new IllegalArgumentException("Use 1 to 20 positive thresholds and a nonnegative step.");
        thresholds = thresholdDollars.stream().mapToLong(d -> Math.multiplyExact(d, 100)).sorted().toArray();
        for (int i = 0; i < thresholds.length; i++) if (thresholds[i] <= 0 || i > 0 && thresholds[i] == thresholds[i - 1]) throw new IllegalArgumentException("Thresholds must be positive and distinct.");
        this.step = step;
    }

    public int count() {
        return thresholds.length;
    }

    /** Threshold for tier index i (0 is the first upgrade), in cents. */
    public long threshold(int i) {
        return thresholds[i];
    }

    /** How many thresholds earned has reached. */
    public int reached(long earned) {
        int n = 0;
        while (n < thresholds.length && earned >= thresholds[n]) n++;
        return n;
    }

    /** The multiplier after reaching tiers upgrades: 1 + step * tiers. */
    public BigDecimal multiplier(int tiers) {
        return BigDecimal.ONE.add(step.multiply(BigDecimal.valueOf(tiers)));
    }

    public BigDecimal multiplierFor(long earned) {
        return multiplier(reached(earned));
    }

    /** cents * multiplier, rounded down to a cent. */
    public static long apply(long cents, BigDecimal multiplier) {
        return BigDecimal.valueOf(cents).multiply(multiplier).setScale(0, RoundingMode.DOWN).longValueExact();
    }

    /** "1.1x". */
    public static String label(BigDecimal multiplier) {
        return multiplier.setScale(1, RoundingMode.DOWN).toPlainString() + "x";
    }

    /** "12.5%" of the way from nothing to threshold i, capped at 100. */
    public String percent(long earned, int i) {
        BigDecimal ratio = BigDecimal.valueOf(Math.min(earned, thresholds[i])).multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(thresholds[i]), 1, RoundingMode.DOWN);
        return ratio.toPlainString() + "%";
    }

    /** Fraction of the way to threshold i, 0..1, for progress bars. */
    public double fraction(long earned, int i) {
        return Math.min(1.0, (double) earned / thresholds[i]);
    }
}
