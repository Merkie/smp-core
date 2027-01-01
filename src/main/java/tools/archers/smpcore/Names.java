package tools.archers.smpcore;

import java.util.Locale;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/**
 * What this server calls BagelSMP's Amethyst items and its shards (names.* in config.yml). Only what
 * players see follows these: item ids, crate ids, config keys and the database keep the old words.
 */
public record Names(String amethyst, TextColor amethystColor, String shard, String shards, TextColor shardColor, Material shardIcon) {
    public static final Names DEFAULT = new Names("Amethyst", TextColor.color(0x6E3AAD), "Shard", "Shards", TextColor.color(0xA303F9), Material.AMETHYST_SHARD);

    private static volatile Names current = DEFAULT;

    public static Names get() {
        return current;
    }

    static Names load(ConfigurationSection config) {
        Material icon = Material.matchMaterial(config.getString("names.shard-icon", ""));
        return new Names(
            config.getString("names.amethyst", DEFAULT.amethyst),
            color(config.getString("names.amethyst-color"), DEFAULT.amethystColor),
            config.getString("names.shard", DEFAULT.shard),
            config.getString("names.shards", DEFAULT.shards),
            color(config.getString("names.shard-color"), DEFAULT.shardColor),
            icon == null ? DEFAULT.shardIcon : icon);
    }

    void apply() {
        current = this;
    }

    /** "1 Shard", "25 Shards". */
    public String count(long amount) {
        return Money.number(amount) + " " + of(amount);
    }

    /** The name for this many: "Shard" for 1, "Shards" for the rest. */
    public String of(long amount) {
        return amount == 1 ? shard : shards;
    }

    /** An amount in the middle of a sentence: "one shard" and "3 shards", or "1 Star" and "3 Stars" (see {@link #inText}). */
    public String countInText(long amount) {
        if (!bagelShards()) return count(amount);
        return amount == 1 ? "one shard" : Money.number(amount) + " shards";
    }

    /** The currency in the middle of a sentence. BagelSMP writes its shards small there; another name stays as config.yml has it. */
    public String inText() {
        return bagelShards() ? "shards" : shards;
    }

    /** The currency has BagelSMP's name. */
    public boolean bagelShards() {
        return shard.equals(DEFAULT.shard) && shards.equals(DEFAULT.shards);
    }

    /** The word for the currency in commands: "stars" for /stars. */
    public String command() {
        String word = shards.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        return word.isEmpty() ? "shards" : word;
    }

    /** The word for the Amethyst items in commands: "cloud" for /smp cloud. */
    public String amethystCommand() {
        String word = amethyst.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        return word.isEmpty() ? "amethyst" : word;
    }

    /** The AFK area's block in menus. */
    public Material afkIcon() {
        return shardIcon == DEFAULT.shardIcon ? Material.AMETHYST_BLOCK : shardIcon;
    }

    /** Puts the names into a text from crates.yml, shop.yml or the code: "{amethyst} Key", "{shard} Shop". */
    public String fill(String text) {
        return text.replace("{amethyst}", amethyst).replace("{shards}", shards).replace("{shard}", shard);
    }

    /** A color in crates.yml or shop.yml: a hex one, "amethyst" or "shards". Null if it's none of those. */
    public TextColor color(String text) {
        return switch (text.trim().toLowerCase(Locale.ROOT)) {
            case "amethyst" -> amethystColor;
            case "shards" -> shardColor;
            default -> TextColor.fromHexString(text.trim());
        };
    }

    private static TextColor color(String hex, TextColor otherwise) {
        TextColor color = hex == null ? null : TextColor.fromHexString(hex);
        return color == null ? otherwise : color;
    }
}
