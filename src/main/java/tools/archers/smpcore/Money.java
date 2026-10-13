package tools.archers.smpcore;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Money is a long count of cents everywhere. These format and parse it the way BagelSMP shows it. */
public final class Money {
    private static final String[] SUFFIXES = {"", "K", "M", "B", "T", "Q"};

    private Money() {}

    /** "$32,242.50", as /bal shows it. */
    public static String full(long cents) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return "$" + format.format(BigDecimal.valueOf(cents, 2));
    }

    /** "$0.5", "$120", "$10.5K", "$999K", "$2.1B": prices, payments and lore. */
    public static String brief(long cents) {
        return (cents < 0 ? "-$" : "$") + number(BigDecimal.valueOf(Math.abs(cents), 2));
    }

    /** "3.3K", "1.6B": counts and leaderboard values, with no currency sign. */
    public static String number(long value) {
        return value < 0 ? "-" + number(BigDecimal.valueOf(-value)) : number(BigDecimal.valueOf(value));
    }

    // Under 1,000: up to one decimal place. From 1,000: a suffix, with one decimal place below 100
    // of that unit ("$10.5K", "1.6B", "878M"). Rounded down so a value never shows as more than it
    // is: $999,999 is "$999K".
    private static String number(BigDecimal value) {
        if (value.compareTo(BigDecimal.valueOf(1000)) < 0) return strip(value.setScale(1, RoundingMode.DOWN));
        int tier = 0;
        while (value.compareTo(BigDecimal.valueOf(1000)) >= 0 && tier < SUFFIXES.length - 1) {
            value = value.movePointLeft(3);
            tier++;
        }
        int decimals = value.compareTo(BigDecimal.valueOf(100)) >= 0 ? 0 : 1;
        return strip(value.setScale(decimals, RoundingMode.DOWN)) + SUFFIXES[tier];
    }

    private static String strip(BigDecimal value) {
        String text = value.stripTrailingZeros().toPlainString();
        return text.equals("-0") ? "0" : text;
    }

    /**
     * Cents from player input such as "1500", "1.5k", "$2,000", "3m" or "1b". Returns -1 for anything
     * that isn't a finite amount with at most two decimal places once the suffix is applied.
     */
    /** A whole number of things, typed like a price: "64", "1.5k", "10k", "33m". -1 if it isn't one. */
    public static long count(String input) {
        long cents = parse(input);
        return cents < 0 || cents % 100 != 0 ? -1 : cents / 100;
    }

    public static long parse(String input) {
        String text = input.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("$", "");
        if (text.isEmpty()) return -1;
        int scale = 0;
        char last = text.charAt(text.length() - 1);
        int suffix = "kmbtq".indexOf(last);
        if (suffix >= 0) {
            scale = (suffix + 1) * 3;
            text = text.substring(0, text.length() - 1);
        }
        try {
            BigDecimal amount = new BigDecimal(text).movePointRight(scale + 2);
            if (amount.signum() < 0 || amount.stripTrailingZeros().scale() > 0) return -1;
            return amount.longValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            return -1;
        }
    }
}
