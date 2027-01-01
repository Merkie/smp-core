package tools.archers.smpcore;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.regex.Pattern;

/** Money is a long count of cents everywhere. These format and parse it the way BagelSMP shows it. */
public final class Money {
    private static final String[] SUFFIXES = {"", "K", "M", "B", "T", "Q"};
    /** Nothing like 1e20000000: writing that number out takes the server a minute. */
    private static final Pattern TYPED = Pattern.compile("(?=.{1,40}$)(\\d+\\.?\\d*|\\.\\d+)");

    private Money() {}

    /** "$32,242.50", as /bal shows it. */
    public static String full(long cents) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return "$" + format.format(BigDecimal.valueOf(cents, 2));
    }

    /** "32242.5" or "100": plain decimal dollars suitable for pre-filling input fields. */
    public static String plainDollars(long cents) {
        return strip(BigDecimal.valueOf(cents, 2));
    }

    /** "$0.5", "$120", "$1.68M", "$10.5K", "$999K": prices, payments and lore. */
    public static String brief(long cents) {
        return (cents < 0 ? "-$" : "$") + number(BigDecimal.valueOf(cents, 2).abs());
    }

    /** "3.35K", "1.64B": counts and leaderboard values, with no currency sign. */
    public static String number(long value) {
        return (value < 0 ? "-" : "") + number(BigDecimal.valueOf(value).abs());
    }

    // Under 1,000: up to one decimal place. From 1,000: a suffix and the first three digits ("$1.68M",
    // "$16.8M", "$168M"; BagelSMP shows one digit less below 10 of a unit). Rounded down so a value
    // never shows as more than it is: $999,999 is "$999K".
    private static String number(BigDecimal value) {
        if (value.compareTo(BigDecimal.valueOf(1000)) < 0) return strip(value.setScale(1, RoundingMode.DOWN));
        int tier = 0;
        while (value.compareTo(BigDecimal.valueOf(1000)) >= 0 && tier < SUFFIXES.length - 1) {
            value = value.movePointLeft(3);
            tier++;
        }
        int decimals = value.compareTo(BigDecimal.valueOf(100)) >= 0 ? 0 : value.compareTo(BigDecimal.TEN) >= 0 ? 1 : 2;
        return strip(value.setScale(decimals, RoundingMode.DOWN)) + SUFFIXES[tier];
    }

    private static String strip(BigDecimal value) {
        String text = value.stripTrailingZeros().toPlainString();
        return text.equals("-0") ? "0" : text;
    }

    /** A whole number of things, typed like a price: "64", "1.5k", "10k", "33m". -1 if it isn't one. */
    public static long count(String input) {
        return parse(input, 0);
    }

    /** Cents from "1500", "1.5k", "$2,000" or "3m"; -1 if invalid or outside the long range. */
    public static long parse(String input) {
        return parse(input, 2);
    }

    private static long parse(String input, int decimals) {
        String text = input.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("$", "");
        if (text.isEmpty()) return -1;
        int scale = 0;
        char last = text.charAt(text.length() - 1);
        int suffix = "kmbtq".indexOf(last);
        if (suffix >= 0) {
            scale = (suffix + 1) * 3;
            text = text.substring(0, text.length() - 1);
        }
        if (!TYPED.matcher(text).matches()) return -1;
        try {
            BigDecimal amount = new BigDecimal(text).movePointRight(scale + decimals);
            if (amount.signum() < 0 || amount.stripTrailingZeros().scale() > 0) return -1;
            return amount.longValueExact();
        } catch (ArithmeticException e) {
            return -1;
        }
    }
}
