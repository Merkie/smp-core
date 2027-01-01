package tools.archers.smpcore;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** Colors and text helpers matching BagelSMP's menus and chat. */
public final class Text {
    public static final TextColor MONEY = TextColor.color(0x00FF00);
    public static final TextColor NAME = TextColor.color(0xFFB347);
    public static final TextColor ON = TextColor.color(0x7AFC00);
    public static final TextColor OFF = TextColor.color(0xFC0000);
    public static final TextColor WORKING = TextColor.color(0xFCE300);
    public static final NamedTextColor GRAY = NamedTextColor.GRAY;
    public static final NamedTextColor WHITE = NamedTextColor.WHITE;
    public static final NamedTextColor DARK_GRAY = NamedTextColor.DARK_GRAY;
    public static final NamedTextColor RED = NamedTextColor.RED;

    private static final String NORMAL = "abcdefghijklmnopqrstuvwxyz";
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

    private static volatile TextColor accent = TextColor.color(0xFFDD00);

    private Text() {}

    /** Button names and highlights: the server's theme color from /smp setup, BagelSMP's yellow by default. */
    public static TextColor accent() {
        return accent;
    }

    static void accent(TextColor color) {
        accent = color;
    }

    /** "Auction" becomes "ᴀᴜᴄᴛɪᴏɴ". */
    public static String smallCaps(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toLowerCase(Locale.ROOT).toCharArray()) {
            int i = NORMAL.indexOf(c);
            out.append(i < 0 ? c : SMALL.charAt(i));
        }
        return out.toString();
    }

    /** Non-italic text, for item names and lore. */
    public static Component of(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    /** Joins colored parts into one non-italic line: of("Price: ", WHITE, "$30", MONEY). */
    public static Component of(Object... parts) {
        Component line = Component.empty().decoration(TextDecoration.ITALIC, false);
        for (int i = 0; i < parts.length; i += 2) line = line.append(Component.text((String) parts[i], (TextColor) parts[i + 1]));
        return line;
    }

    /** Each letter a step further from one color to the other, as in BagelSMP's sidebar title. */
    public static Component gradient(String text, TextColor from, TextColor to) {
        Component line = Component.empty().decoration(TextDecoration.ITALIC, false);
        int[] points = text.codePoints().toArray();
        for (int i = 0; i < points.length; i++) {
            double t = points.length == 1 ? 0 : (double) i / (points.length - 1);
            TextColor color = TextColor.color(mix(from.red(), to.red(), t), mix(from.green(), to.green(), t), mix(from.blue(), to.blue(), t));
            line = line.append(Component.text(Character.toString(points[i]), color));
        }
        return line;
    }

    private static int mix(int from, int to, double t) {
        return (int) Math.round(from + (to - from) * t);
    }

    /** The text without its colors. */
    public static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    public static Component error(String text) {
        return Component.text(text, RED);
    }

    /** "acacia_boat" becomes "Acacia Boat". */
    public static String titleCase(String key) {
        StringBuilder out = new StringBuilder();
        for (String word : key.split("_")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    /** Item names that BagelSMP writes the same for one and for many, and a few more like them. */
    private static final Set<String> UNCOUNTED = Set.of("Bamboo", "Clay", "Cobblestone", "Dirt", "Gravel", "Ice", "Sand", "Stone", "Sugar Cane", "Tnt", "Wheat");

    /** "Nether Wart" becomes "Nether Warts", "Redstone Torch" "Redstone Torches", "Potion of Healing" "Potions of Healing". */
    public static String plural(String name) {
        int of = name.indexOf(" of ");
        if (of > 0) return plural(name.substring(0, of)) + name.substring(of);
        if (name.endsWith("s") || UNCOUNTED.contains(name)) return name;
        if (name.matches(".*(ch|sh|x|ato)")) return name + "es";
        return name.matches(".*[^aeiou]y") ? name.substring(0, name.length() - 1) + "ies" : name + "s";
    }

    /** "89d 23h", "1h 44m", "5m", "0m". */
    public static String duration(Duration duration) {
        long minutes = Math.max(0, duration.toMinutes());
        long days = minutes / 1440, hours = minutes / 60 % 24, mins = minutes % 60;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + mins + "m";
        return mins + "m";
    }

    /** "6d 23h 59m", as order expiry times show. */
    public static String countdown(Duration duration) {
        long minutes = Math.max(0, duration.toMinutes());
        long days = minutes / 1440, hours = minutes / 60 % 24, mins = minutes % 60;
        return (days > 0 ? days + "d " : "") + (days > 0 || hours > 0 ? hours + "h " : "") + mins + "m";
    }

    /** "Aug 27, 2026" in the server's time zone. */
    public static String date(long epochMillis) {
        return DATE.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
    }

    /** I, II, ... X for enchantment levels. */
    public static String roman(int n) {
        String[] numerals = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n > 0 && n < numerals.length ? numerals[n] : String.valueOf(n);
    }
}
