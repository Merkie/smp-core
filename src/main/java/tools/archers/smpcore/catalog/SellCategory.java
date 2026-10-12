package tools.archers.smpcore.catalog;

import java.util.Locale;
import java.util.Optional;
import org.bukkit.Material;

/** The nine /sellmulti categories. Each item in prices.yml belongs to one. */
public enum SellCategory {
    CROPS("Crops", Material.WHEAT, "crops and farming materials"),
    ORES("Ores", Material.DIAMOND, "ores and mining materials"),
    MOB_DROPS("Mob Drops", Material.BONE, "mob drops and loot materials"),
    NATURAL("Natural Items", Material.OAK_LEAVES, "natural and tree materials"),
    FISH("Fish", Material.TROPICAL_FISH, "fish and other fishing loot"),
    ARMOR_TOOLS("Armor and Tools", Material.NETHERITE_HELMET, "armor and tools"),
    ENCHANTED_BOOKS("Enchanted Books", Material.BOOK, "books and enchanted books"),
    POTIONS("Potions", Material.BREWING_STAND, "potions and brewing materials"),
    BLOCKS("Blocks", Material.BRICK, "blocks and placeable items");

    public final String label;
    public final Material icon;
    public final String what;

    SellCategory(String label, Material icon, String what) {
        this.label = label;
        this.icon = icon;
        this.what = what;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The first word of the id, for /sellmulti tab completion: "mob", "armor", "enchanted". */
    public String shortName() {
        return id().split("_")[0];
    }

    public static Optional<SellCategory> parse(String text) {
        String id = text.toLowerCase(Locale.ROOT);
        for (SellCategory category : values()) if (category.id().equals(id) || category.shortName().equals(id)) return Optional.of(category);
        return Optional.empty();
    }
}
