package tools.archers.smpcore.catalog;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;
import tools.archers.smpcore.Text;

/**
 * The sell prices from prices.yml. A key is a material ("diamond"), an enchanted book with one
 * enchantment ("enchanted_book[sharpness=5]") or a potion-type item ("splash_potion[strong_healing]").
 * Items without an entry can't be sold.
 */
public final class Catalog {
    public record Entry(String key, ItemStack icon, long price, SellCategory category, Group group, String name) {
        public ItemStack icon() {
            return icon.clone();
        }
    }

    private static final Pattern KEY = Pattern.compile("([a-z0-9_]+)(?:\\[([a-z0-9_]+)(?:=(\\d+))?])?");

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, Entry> byName = new HashMap<>();

    /** Loads every entry this server version knows, logging the ones it doesn't. */
    public Catalog(ConfigurationSection prices, Logger log) {
        List<String> skipped = new ArrayList<>();
        for (String key : prices.getKeys(false)) {
            ConfigurationSection section = prices.getConfigurationSection(key);
            ItemStack icon = section == null ? null : item(key);
            if (icon == null) {
                skipped.add(key);
                continue;
            }
            long price;
            SellCategory category;
            try {
                price = new BigDecimal(section.getString("price", "0")).movePointRight(2).longValueExact();
                if (price < 0) throw new IllegalArgumentException("price cannot be negative");
                category = SellCategory.valueOf(section.getString("category", "blocks").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException | ArithmeticException e) {
                log.warning("prices.yml: skipped " + key + ": " + e.getMessage());
                continue;
            }
            Group group = Group.parse(section.getString("group", "utilities"));
            Entry entry = new Entry(key, icon, price, category, group, name(key));
            entries.put(key, entry);
            if (key.equals(icon.getType().getKey().getKey())) {
                byName.put(entry.name().toLowerCase(Locale.ROOT), entry);
                byName.put(key, entry);
            }
        }
        if (!skipped.isEmpty()) log.warning("prices.yml: this server version has no item for " + skipped.size() + " entries: " + skipped);
    }

    public Collection<Entry> entries() {
        return Collections.unmodifiableCollection(entries.values());
    }

    public Optional<Entry> entry(String key) {
        return Optional.ofNullable(entries.get(key));
    }

    public Optional<Entry> entry(ItemStack item) {
        return entry(key(item));
    }

    /** A plain item by English name or id, as /worth takes it: "Diamond", "diamond", "minecraft:diamond". */
    public Optional<Entry> find(String query) {
        String text = query.trim().toLowerCase(Locale.ROOT).replace("minecraft:", "");
        Entry entry = byName.get(text);
        return Optional.ofNullable(entry != null ? entry : entries.get(text.replace(' ', '_')));
    }

    /** English names of the plain items, for tab completion. */
    public List<String> names() {
        return entries.values().stream().filter(e -> byName.containsKey(e.key())).map(Entry::name).sorted().toList();
    }

    /** Sell price in cents for one of this item, or 0 if it can't be sold. Books with several enchantments add up. */
    public long price(ItemStack item) {
        Entry entry = entries.get(key(item));
        if (entry != null) return entry.price();
        if (item.getItemMeta() instanceof EnchantmentStorageMeta book && book.getStoredEnchants().size() > 1) {
            long total = 0;
            for (var stored : book.getStoredEnchants().entrySet()) {
                Entry part = entries.get("enchanted_book[" + stored.getKey().getKey().getKey() + "=" + stored.getValue() + "]");
                if (part == null) return 0;
                total += part.price();
            }
            return total;
        }
        return 0;
    }

    public Group group(ItemStack item) {
        return group(key(item));
    }

    /** The filter group for a {@link #key}. */
    public Group group(String key) {
        Entry entry = entries.get(key);
        if (entry != null) return entry.group();
        Material type = Material.matchMaterial(key.contains("[") ? key.substring(0, key.indexOf('[')) : key);
        if (type == null) return Group.UTILITIES;
        if (type == Material.ENCHANTED_BOOK) return Group.BOOKS;
        if (type.isEdible()) return Group.FOOD;
        return type.isBlock() ? Group.BLOCKS : Group.UTILITIES;
    }

    public static String key(ItemStack item) {
        String material = item.getType().getKey().getKey();
        if (item.getItemMeta() instanceof EnchantmentStorageMeta book && book.getStoredEnchants().size() == 1) {
            var stored = book.getStoredEnchants().entrySet().iterator().next();
            return material + "[" + stored.getKey().getKey().getKey() + "=" + stored.getValue() + "]";
        }
        if (item.getItemMeta() instanceof PotionMeta potion && potion.getBasePotionType() != null) {
            return material + "[" + potion.getBasePotionType().getKey().getKey() + "]";
        }
        return material;
    }

    /** English name for an item: "Stone Sword", "Sharpness V Book", "Splash Potion of Healing". */
    public static String name(ItemStack item) {
        return name(key(item));
    }

    static String name(String key) {
        Matcher m = KEY.matcher(key);
        if (!m.matches() || m.group(2) == null) return Text.titleCase(key);
        String variant = Text.titleCase(m.group(2));
        if (m.group(3) != null) return variant + " " + Text.roman(Integer.parseInt(m.group(3))) + " Book";
        String base = Text.titleCase(m.group(1));
        return (base.equals("Tipped Arrow") ? "Arrow" : base) + " of " + variant.replaceFirst("^(Long|Strong) (.*)", "$2 ($1)");
    }

    /** The item a key describes, or null if this server doesn't have it. */
    private static ItemStack item(String key) {
        Matcher m = KEY.matcher(key);
        if (!m.matches()) return null;
        Material material = Material.matchMaterial(m.group(1));
        if (material == null || !material.isItem() || material.isAir()) return null;
        ItemStack item = new ItemStack(material);
        if (m.group(2) == null) return item;
        NamespacedKey variant = NamespacedKey.minecraft(m.group(2));
        if (m.group(3) != null) {
            Enchantment enchantment = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(variant);
            if (enchantment == null || !(item.getItemMeta() instanceof EnchantmentStorageMeta)) return null;
            item.editMeta(EnchantmentStorageMeta.class, meta -> meta.addStoredEnchant(enchantment, Integer.parseInt(m.group(3)), true));
            return item;
        }
        PotionType potion = RegistryAccess.registryAccess().getRegistry(RegistryKey.POTION).get(variant);
        if (potion == null || !(item.getItemMeta() instanceof PotionMeta)) return null;
        item.editMeta(PotionMeta.class, meta -> meta.setBasePotionType(potion));
        return item;
    }
}
