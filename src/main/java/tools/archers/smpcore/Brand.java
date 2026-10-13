package tools.archers.smpcore;

import java.util.Locale;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

/**
 * The server's name and colors, set with /smp setup. A name of "Archer" shows as ArcherSMP, with
 * Archer in the theme color and SMP in the second color; the + rank is Archer+. The theme color is
 * also the menus' accent. With no name set, the title is just "SMP" and the rank just "+", as on BagelSMP.
 */
public record Brand(String name, Color theme, Color second) {
    /** The glass pane colors the setup menu offers, in its order, with the text color each stands for. */
    public enum Color {
        RED(Material.RED_STAINED_GLASS_PANE, 0xFF3B3B),
        ORANGE(Material.ORANGE_STAINED_GLASS_PANE, 0xFF9A1F),
        YELLOW(Material.YELLOW_STAINED_GLASS_PANE, 0xFFDD00),
        LIME(Material.LIME_STAINED_GLASS_PANE, 0x7AFC00),
        GREEN(Material.GREEN_STAINED_GLASS_PANE, 0x3CA720),
        CYAN(Material.CYAN_STAINED_GLASS_PANE, 0x1FC8C8),
        LIGHT_BLUE(Material.LIGHT_BLUE_STAINED_GLASS_PANE, 0x55C8FF),
        BLUE(Material.BLUE_STAINED_GLASS_PANE, 0x3C6CFF),
        PURPLE(Material.PURPLE_STAINED_GLASS_PANE, 0xA303F9),
        MAGENTA(Material.MAGENTA_STAINED_GLASS_PANE, 0xFF00A6),
        PINK(Material.PINK_STAINED_GLASS_PANE, 0xFF8FC8),
        BROWN(Material.BROWN_STAINED_GLASS_PANE, 0xA0703C),
        WHITE(Material.WHITE_STAINED_GLASS_PANE, 0xFFFFFF),
        LIGHT_GRAY(Material.LIGHT_GRAY_STAINED_GLASS_PANE, 0xC6C6C6),
        GRAY(Material.GRAY_STAINED_GLASS_PANE, 0x8B8B8B),
        BLACK(Material.BLACK_STAINED_GLASS_PANE, 0x3B3B3B);

        public final Material pane;
        public final TextColor text;

        Color(Material pane, int rgb) {
            this.pane = pane;
            this.text = TextColor.color(rgb);
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String label() {
            return Text.titleCase(id());
        }

        public static Optional<Color> parse(String text) {
            for (Color color : values()) if (color.id().equalsIgnoreCase(text == null ? "" : text.trim())) return Optional.of(color);
            return Optional.empty();
        }
    }

    public static Brand load(ConfigurationSection config) {
        return new Brand(config.getString("server.name", "").trim(),
            Color.parse(config.getString("server.theme")).orElse(Color.YELLOW),
            Color.parse(config.getString("server.second")).orElse(Color.WHITE));
    }

    public void save(ConfigurationSection config) {
        config.set("server.name", name);
        config.set("server.theme", theme.id());
        config.set("server.second", second.id());
    }

    public boolean named() {
        return !name.isEmpty();
    }

    public Brand withName(String name) {
        return new Brand(name, theme, second);
    }

    public Brand withTheme(Color theme) {
        return new Brand(name, theme, second);
    }

    public Brand withSecond(Color second) {
        return new Brand(name, theme, second);
    }

    /** "ArcherSMP" in the brand colors. */
    public Component title() {
        return named() ? Text.of(name, theme.text, "SMP", second.text) : Text.of("SMP", theme.text);
    }

    /** The sidebar title: "ArcherSMP" in bold, fading from the theme color to the second color, like BagelSMP's. */
    public Component sidebarTitle() {
        return Text.gradient(named() ? plainTitle() : "SMP", theme.text, second.text).decorate(TextDecoration.BOLD);
    }

    public String plainTitle() {
        return name + "SMP";
    }

    /** The + rank: "Archer+" in the brand colors, or BagelSMP's plain "+". */
    public Component plus() {
        return named() ? Text.of(name, theme.text, "+", second.text) : Text.of("+", Text.NAME);
    }

    public String plainPlus() {
        return name + "+";
    }

    /** "Archer+ access only.", under perks only + players have. */
    public Component plusOnly() {
        return plus().append(Text.of(" access only.", Text.GRAY));
    }

    /** BagelSMP's "NA East (41ms)" line: server.region (or "Ping" without one) and the viewer's ping. */
    public static Component region(Player viewer) {
        String region = SMPCore.get().getConfig().getString("server.region", "");
        return Text.of((region.isBlank() ? "Ping" : region) + " (", Text.GRAY, viewer.getPing() + "ms", Text.NAME, ")", Text.GRAY);
    }

    /** Makes the theme color the menus' accent. */
    void apply() {
        Text.accent(theme.text);
    }

    /**
     * A name typed on the setup sign, or null if it won't do: letters, digits and underscores, up to
     * 16 characters. A trailing "SMP" is dropped, since it's added back.
     */
    public static String cleanName(String typed) {
        String name = typed.trim();
        if (name.length() > 3 && name.toUpperCase(Locale.ROOT).endsWith("SMP")) name = name.substring(0, name.length() - 3);
        return name.matches("[A-Za-z0-9_]{1,16}") ? name : null;
    }
}
