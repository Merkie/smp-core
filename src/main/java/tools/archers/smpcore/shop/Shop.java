package tools.archers.smpcore.shop;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.spawners.Spawners;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.economy.Shards;

/**
 * /shop's categories from shop.yml. Each product is bought with money, or with shards in a category
 * whose currency is shards. A product is an item, a spawner, or console commands (for crate keys from
 * another plugin).
 */
public final class Shop {
    public enum Currency { MONEY, SHARDS }

    public record Category(String id, String name, String title, Material icon, int slot, TextColor color, Currency currency, List<Product> products) {
        /** The name in the category's color, or the accent. */
        public TextColor nameColor() {
            return color == null ? Text.accent() : color;
        }
    }

    /**
     * One thing for sale. price is per item, in cents or shards. amount is where the buy screen
     * starts (BagelSMP sells End Stone 16 at a time).
     */
    public record Product(int slot, ItemStack item, String name, TextColor color, long price, int amount, List<String> commands, Currency currency) {
        public int max() {
            return item.getMaxStackSize();
        }

        /** The real item for amount of this product, or null for a command product. */
        public ItemStack stack(int amount) {
            if (!commands.isEmpty()) return null;
            ItemStack stack = item.clone();
            stack.setAmount(amount);
            return stack;
        }

        /** "$850" or "750x Shards" for amount. */
        public Component cost(int amount) {
            long total = price * amount;
            if (currency == Currency.MONEY) return Text.of(Money.brief(total), Text.MONEY);
            return Text.of(total + "x ", Text.SHARDS).append(Component.text("Shards", Text.SHARDS).decorate(TextDecoration.BOLD));
        }

        /** "$850" or "★750", for chat. */
        public String costText(int amount) {
            long total = price * amount;
            return currency == Currency.MONEY ? Money.brief(total) : Shards.format(total);
        }
    }

    private final List<Category> categories = new ArrayList<>();

    public Shop(ConfigurationSection config, Logger log) {
        ConfigurationSection section = config.getConfigurationSection("categories");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            ConfigurationSection c = section.getConfigurationSection(id);
            if (c == null) continue;
            String name = c.getString("name", Text.titleCase(id));
            Currency currency = c.getString("currency", "money").equalsIgnoreCase("shards") ? Currency.SHARDS : Currency.MONEY;
            List<Product> products = new ArrayList<>();
            List<Map<?, ?>> items = c.getMapList("items");
            for (int i = 0; i < items.size(); i++) {
                try {
                    products.add(product(items.get(i), 9 + i, currency));
                } catch (RuntimeException e) {
                    log.warning("shop.yml: skipped " + id + " item " + (i + 1) + ": " + e.getMessage());
                }
            }
            Material icon = Material.matchMaterial(c.getString("icon", "chest"));
            int slot = c.getInt("slot", 11 + categories.size());
            if (slot < 0 || slot > 26) {
                log.warning("shop.yml: skipped " + id + ": slot must be 0-26");
                continue;
            }
            categories.add(new Category(id, name, c.getString("title", name), icon == null ? Material.CHEST : icon,
                slot, color(c.getString("color")), currency, List.copyOf(products)));
        }
    }

    public List<Category> categories() {
        return categories;
    }

    public Optional<Category> category(String id) {
        return categories.stream().filter(c -> c.id().equalsIgnoreCase(id)).findFirst();
    }

    private static Product product(Map<?, ?> map, int defaultSlot, Currency currency) {
        String spawner = string(map, "spawner");
        String itemId = string(map, "item");
        TextColor color = color(string(map, "color"));
        ItemStack item;
        String name = string(map, "name");
        if (spawner != null) {
            EntityType type = Registry.ENTITY_TYPE.get(NamespacedKey.minecraft(spawner.toLowerCase(Locale.ROOT)));
            if (type == null) throw new IllegalArgumentException("no mob " + spawner);
            if (name == null) name = Text.titleCase(spawner.toLowerCase(Locale.ROOT)) + " Spawner";
            item = spawnerItem(type, name, color == null ? Text.accent() : color);
        } else {
            Material material = itemId == null ? null : Material.matchMaterial(itemId);
            if (material == null || !material.isItem()) throw new IllegalArgumentException("no item " + itemId);
            item = new ItemStack(material);
            if (name == null) name = Catalog.name(item);
        }
        Object rawPrice = map.get("price");
        if (rawPrice == null) throw new IllegalArgumentException("no price");
        BigDecimal price = new BigDecimal(String.valueOf(rawPrice));
        long cost = currency == Currency.MONEY ? price.movePointRight(2).longValueExact() : price.longValueExact();
        if (cost <= 0) throw new IllegalArgumentException("price must be above 0");
        Math.multiplyExact(cost, item.getMaxStackSize());
        int amount = map.get("amount") instanceof Number n ? n.intValue() : 1;
        int slot = map.get("slot") instanceof Number n ? n.intValue() : defaultSlot;
        if (slot < 0 || slot > 44) throw new IllegalArgumentException("slot must be 0-44");
        List<String> commands = new ArrayList<>();
        if (map.get("commands") instanceof List<?> list) for (Object command : list) commands.add(String.valueOf(command));
        return new Product(slot, item, name, color, cost, Math.max(1, Math.min(amount, item.getMaxStackSize())), List.copyOf(commands), currency);
    }

    /** The shop's spawner item for a mob, so mined and bought spawners stack. A plainly named one if the shop doesn't sell it. */
    public ItemStack spawner(EntityType type) {
        return spawner(type, 1.0);
    }

    /** A shop spawner item with an optional custom rate multiplier (1.0 matches the normal shop item exactly). */
    public ItemStack spawner(EntityType type, double rate) {
        double cleanRate = Spawners.cleanRate(rate);
        ItemStack base = null;
        for (Category category : categories) {
            for (Product product : category.products()) {
                if (product.item().getItemMeta() instanceof BlockStateMeta meta && meta.hasBlockState()
                    && meta.getBlockState() instanceof CreatureSpawner spawner && spawner.getSpawnedType() == type) {
                    base = product.item().clone();
                    break;
                }
            }
            if (base != null) break;
        }
        if (base == null) base = spawnerItem(type, Text.titleCase(type.getKey().getKey()) + " Spawner", Text.accent());
        if (Math.abs(cleanRate - 1.0) < 1e-6) return base;
        base.editMeta(meta -> {
            Spawners.mark(meta, type, cleanRate);
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Text.of("Rate: ", Text.GRAY, Spawners.formatRate(cleanRate), Text.accent()));
            meta.lore(lore);
        });
        return base;
    }

    /** A shop spawner of a mob, named like BagelSMP's: "ᴘɪɢ ꜱᴘᴀᴡɴᴇʀ" in the mob's color. It makes loot instead of mobs (see Spawners). */
    private static ItemStack spawnerItem(EntityType type, String name, TextColor color) {
        ItemStack item = new ItemStack(Material.SPAWNER);
        item.editMeta(BlockStateMeta.class, meta -> {
            CreatureSpawner state = (CreatureSpawner) meta.getBlockState();
            state.setSpawnedType(type);
            meta.setBlockState(state);
            Spawners.mark(meta, type);
            meta.customName(Text.of(Text.smallCaps(name), color));
        });
        return item;
    }

    private static String string(Map<?, ?> map, String key) {
        Object value = map.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static TextColor color(String hex) {
        return hex == null ? null : TextColor.fromHexString(hex.trim());
    }
}
