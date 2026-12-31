package tools.archers.smpcore.crates;

import java.util.List;
import java.util.function.Supplier;
import org.bukkit.inventory.ItemStack;

/** One thing a crate can give, from crates.yml: items, money, shards or experience. */
public final class Reward {
    private final Supplier<String> label;
    private final int weight;
    private final Supplier<List<ItemStack>> preview;
    private final Supplier<List<ItemStack>> items;
    private final long money;
    private final long shards;
    private final int experience;
    /** The id of another plugin's item, or null. */
    final String custom;

    Reward(Supplier<String> label, int weight, Supplier<List<ItemStack>> preview, Supplier<List<ItemStack>> items,
           long money, long shards, int experience, String custom) {
        this.label = label;
        this.weight = weight;
        this.preview = preview;
        this.items = items;
        this.money = money;
        this.shards = shards;
        this.experience = experience;
        this.custom = custom;
    }

    /** What chat and menus call it: "Common Sword", "16 Golden Carrot", "Creeper and Pig Spawners", "$5K". */
    public String label() {
        return label.get();
    }

    /** What to show for it. Never empty: money, shards and experience have an icon. */
    public List<ItemStack> preview() {
        return preview.get();
    }

    /** The items, made anew each time. Empty for money, shards and experience, which {@link Opening#finish} hands over. */
    public List<ItemStack> create() {
        return items.get();
    }

    /** How often a random crate gives it, compared with the crate's other rewards. */
    public int weight() {
        return weight;
    }

    /** In cents. */
    public long money() {
        return money;
    }

    public long shards() {
        return shards;
    }

    /** In experience points. */
    public int experience() {
        return experience;
    }

    /** False for an item of another plugin that isn't there. */
    boolean available() {
        return custom == null || CrateType.custom(custom) != null;
    }
}
