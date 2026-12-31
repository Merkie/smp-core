package tools.archers.smpcore.crates;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * A crate from crates.yml. Look it up when you need it (all, parse) rather than keeping it: a reload
 * makes new ones. Two with the same id are equal.
 */
public final class CrateType {
    /** Players pick the reward (BagelSMP's Choice Crates), or get a random one. */
    public enum Mode { CHOOSE, RANDOM }

    private static final Map<String, Supplier<ItemStack>> CUSTOM = new ConcurrentHashMap<>();
    private static volatile List<CrateType> all = List.of();

    public final String id;
    public final String label;
    public final TextColor color;
    public final Color particleColor;
    public final Material displayBlock;
    public final Mode mode;
    private final List<Reward> rewards;

    CrateType(String id, String label, TextColor color, Material displayBlock, Mode mode, List<Reward> rewards) {
        this.id = id;
        this.label = label;
        this.color = color;
        this.particleColor = Color.fromRGB(color.value());
        this.displayBlock = displayBlock;
        this.mode = mode;
        this.rewards = List.copyOf(rewards);
    }

    /** Every crate, in the file's order. */
    public static List<CrateType> all() {
        return all;
    }

    public static void use(List<CrateType> crates) {
        all = List.copyOf(crates);
    }

    /** The crate with this id or name. */
    public static Optional<CrateType> parse(String text) {
        if (text == null) return Optional.empty();
        String typed = text.trim();
        return all.stream().filter(c -> c.id.equalsIgnoreCase(typed) || c.label.equalsIgnoreCase(typed)).findFirst();
    }

    /** As parse, for commands. */
    public static CrateType named(String text) {
        return parse(text).orElseThrow(() -> new IllegalArgumentException("There is no crate called " + text + ". Use " + String.join(", ", ids()) + "."));
    }

    public static List<String> ids() {
        return all.stream().map(c -> c.id).toList();
    }

    /**
     * Lets another plugin provide the items that crates.yml calls "custom: eternity:2027_helmet". Call
     * it when that plugin starts; until then the crate leaves the reward out.
     */
    public static void custom(String id, Supplier<ItemStack> item) {
        CUSTOM.put(id.toLowerCase(Locale.ROOT), item);
    }

    static Supplier<ItemStack> custom(String id) {
        return CUSTOM.get(id.toLowerCase(Locale.ROOT));
    }

    public String keyName() {
        return label + " Key";
    }

    public String crateName() {
        return label + " Crate";
    }

    /** What the crate can give right now. */
    public List<Reward> rewards() {
        return rewards.stream().filter(Reward::available).toList();
    }

    /** A random reward, by weight. */
    public Reward roll() {
        return roll(ThreadLocalRandom.current());
    }

    Reward roll(RandomGenerator random) {
        List<Reward> pool = rewards();
        if (pool.isEmpty()) throw new IllegalStateException("The " + crateName() + " is empty.");
        long at = random.nextLong(totalWeight());
        for (Reward reward : pool) if ((at -= reward.weight()) < 0) return reward;
        throw new IllegalStateException();
    }

    /** Items that crates.yml takes from another plugin, which no plugin has offered. */
    List<String> missing() {
        return rewards.stream().filter(r -> !r.available()).map(r -> r.custom).toList();
    }

    long totalWeight() {
        return rewards().stream().mapToLong(Reward::weight).sum();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CrateType crate && crate.id.equals(id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return id;
    }
}
