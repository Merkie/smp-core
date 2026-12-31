package tools.archers.smpcore.crates;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.amethyst.AmethystItems;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.spawners.SpawnerType;

/**
 * Reads crates.yml. Everything wrong with it goes into problems, in words that say where; the crate
 * or reward it's about is left out.
 */
public final class CrateFile {
    /** As many as a menu has room for. */
    static final int MAX_CRATES = 28, MAX_REWARDS = 36;

    private static final Set<String> CRATE_KEYS = Set.of("name", "color", "block", "mode", "rewards");
    /** What a reward can be, and what else can be said about each. Any reward can have a weight. */
    private static final Map<String, Set<String>> KINDS = Map.of(
        "item", Set.of("name", "amount", "enchants"),
        "amethyst", Set.of("hours", "amount"),
        "spawners", Set.of(),
        "custom", Set.of("amount"),
        "money", Set.of(),
        "shards", Set.of(),
        "experience", Set.of());

    private final List<String> problems;

    private CrateFile(List<String> problems) {
        this.problems = problems;
    }

    public static List<CrateType> read(ConfigurationSection yaml, List<String> problems) {
        CrateFile file = new CrateFile(problems);
        List<CrateType> crates = new ArrayList<>();
        ConfigurationSection section = yaml.getConfigurationSection("crates");
        if (section == null) {
            problems.add("crates.yml has no list of crates (crates:).");
            return crates;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection crate = section.getConfigurationSection(id);
            if (!id.matches("[a-z0-9_-]+")) problems.add(id + ": use lowercase letters, numbers, - and _ in a crate's id.");
            else if (crate == null) problems.add(id + ": it has no rewards.");
            else if (crates.size() == MAX_CRATES) problems.add(id + ": there is room for " + MAX_CRATES + " crates.");
            else crates.add(file.crate(id, crate));
        }
        return crates;
    }

    private CrateType crate(String id, ConfigurationSection yaml) {
        for (String key : yaml.getKeys(false)) if (!CRATE_KEYS.contains(key)) problems.add(id + ": a crate has no \"" + key + "\". It can have name, color, block, mode and rewards.");
        Names names = Names.get();
        String label = names.fill(yaml.getString("name", Text.titleCase(id)));
        TextColor color = names.color(yaml.getString("color", ""));
        if (color == null) {
            problems.add(id + ": it needs a color like \"#FFC53D\", in quotes" + (yaml.contains("color") ? ", not " + yaml.getString("color") : "") + ".");
            color = Text.WHITE;
        }
        Material block = Material.matchMaterial(yaml.getString("block", "chest"));
        if (block == null || Bukkit.getServer() != null && !(block.isBlock() && block.isItem())) {
            problems.add(id + ": there is no block called " + yaml.getString("block") + ".");
            block = Material.CHEST;
        }
        CrateType.Mode mode = switch (yaml.getString("mode", "choose").toLowerCase(Locale.ROOT)) {
            case "choose" -> CrateType.Mode.CHOOSE;
            case "random" -> CrateType.Mode.RANDOM;
            default -> {
                problems.add(id + ": mode is choose (the player picks) or random, not " + yaml.getString("mode") + ".");
                yield CrateType.Mode.CHOOSE;
            }
        };
        List<Reward> rewards = new ArrayList<>();
        List<?> list = yaml.getList("rewards", List.of());
        for (int i = 0; i < list.size(); i++) {
            String where = id + ", reward " + (i + 1) + ": ";
            if (rewards.size() == MAX_REWARDS) {
                problems.add(id + ": a crate has room for " + MAX_REWARDS + " rewards.");
                break;
            }
            if (!(list.get(i) instanceof Map<?, ?> map)) {
                problems.add(where + "write it as {item: diamond}, {money: 5000} and so on.");
                continue;
            }
            try {
                rewards.add(reward(map, color));
            } catch (IllegalArgumentException e) {
                problems.add(where + e.getMessage());
            }
        }
        if (rewards.isEmpty()) problems.add(id + ": it has no rewards.");
        return new CrateType(id, label, color, block, mode, rewards);
    }

    private static Reward reward(Map<?, ?> map, TextColor color) {
        List<String> kinds = map.keySet().stream().map(String::valueOf).filter(KINDS::containsKey).toList();
        if (kinds.size() != 1) {
            throw new IllegalArgumentException((kinds.isEmpty() ? "it doesn't say what it gives" : "it gives " + String.join(" and ", kinds) + " at once")
                + ". Use one of item, amethyst, spawners, custom, money, shards or experience.");
        }
        String kind = kinds.getFirst();
        for (Object key : map.keySet()) {
            String name = String.valueOf(key);
            if (name.equals(kind) || name.equals("weight") || KINDS.get(kind).contains(name)) continue;
            throw new IllegalArgumentException("\"" + name + "\" doesn't go with " + kind + ".");
        }
        int weight = (int) number(map, "weight", 1, 1, 1_000_000);
        int amount = (int) number(map, "amount", 1, 1, 6400);
        String name = map.get("name") == null ? null : Names.get().fill(String.valueOf(map.get("name")));
        String value = String.valueOf(map.get(kind));
        return switch (kind) {
            case "item" -> {
                Material material = Material.matchMaterial(value);
                if (material == null || Bukkit.getServer() != null && (!material.isItem() || material.isAir())) throw new IllegalArgumentException("there is no item called " + value + ".");
                Map<String, Integer> enchants = enchants(map.get("enchants"));
                String called = name != null ? name : Text.titleCase(material.getKey().getKey());
                yield items(called, weight, amount, () -> item(material, name, color, enchants));
            }
            case "amethyst" -> {
                AmethystItems.Type type = AmethystItems.Type.parse(value).orElseThrow(() -> new IllegalArgumentException("there is no Amethyst item called " + value
                    + ". Use " + String.join(", ", java.util.Arrays.stream(AmethystItems.Type.values()).map(t -> t.id).toList()) + "."));
                Long hours = map.get("hours") == null ? null : number(map, "hours", 0, 0, 87_600);
                yield new Reward(() -> counted(amount, type.label()), weight, () -> stacks(AmethystItems.preview(type, hours), amount),
                    () -> stacks(AmethystItems.create(type, hours), amount), 0, 0, 0, null);
            }
            case "spawners" -> {
                if (!(map.get(kind) instanceof List<?> ids) || ids.isEmpty()) throw new IllegalArgumentException("spawners is a list, like [creeper, pig].");
                List<SpawnerType> types = new ArrayList<>();
                for (Object id : ids) {
                    SpawnerType type = SpawnerType.parse(String.valueOf(id));
                    if (type == null) throw new IllegalArgumentException("there is no mob or block called " + id + ".");
                    types.add(type);
                }
                Supplier<List<ItemStack>> make = () -> types.stream().map(type -> SMPCore.get().shop().spawner(type)).toList();
                yield new Reward(() -> spawners(types), weight, make, make, 0, 0, 0, null);
            }
            case "custom" -> {
                if (!value.matches("[A-Za-z0-9_-]+:[A-Za-z0-9_/-]+")) throw new IllegalArgumentException("write a custom item like plugin:item, not " + value + ".");
                Supplier<List<ItemStack>> make = () -> stacks(CrateType.custom(value).get(), amount);
                yield new Reward(() -> counted(amount, Text.plain(CrateType.custom(value).get().effectiveName())), weight, make, make, 0, 0, 0, value);
            }
            case "money" -> {
                long cents = Money.parse(value);
                if (cents <= 0) throw new IllegalArgumentException("money is an amount above 0, like 5000 or 5k.");
                yield currency(Money.brief(cents), Material.EMERALD, Text.MONEY, weight, cents, 0, 0);
            }
            case "shards" -> {
                long shards = number(map, kind, 0, 1, Integer.MAX_VALUE);
                yield currency(shards + " " + (shards == 1 ? Names.get().shard() : Names.get().shards()), Names.get().shardIcon(), Names.get().shardColor(), weight, 0, shards, 0);
            }
            default -> {
                int points = (int) number(map, kind, 0, 1, 10_000_000);
                yield currency(points + " Experience", Material.EXPERIENCE_BOTTLE, Text.ON, weight, 0, 0, points);
            }
        };
    }

    private static Reward items(String label, int weight, int amount, Supplier<ItemStack> one) {
        Supplier<List<ItemStack>> make = () -> stacks(one.get(), amount);
        return new Reward(() -> counted(amount, label), weight, make, make, 0, 0, 0, null);
    }

    private static Reward currency(String label, Material icon, TextColor color, int weight, long money, long shards, int experience) {
        return new Reward(() -> label, weight, () -> List.of(Icon.of(icon).name(Text.of(label, color)).build()), List::of, money, shards, experience, null);
    }

    private static String counted(int amount, String name) {
        return amount == 1 ? name : amount + " " + name;
    }

    /** "Pig Spawner", "Creeper and Pig Spawners", "2 Zombie Spawners". */
    static String spawners(List<SpawnerType> types) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (SpawnerType type : types) counts.merge(type.displayName(), 1, Integer::sum);
        List<String> parts = new ArrayList<>();
        counts.forEach((name, count) -> parts.add(counted(count, name)));
        String last = parts.removeLast();
        return (parts.isEmpty() ? last : String.join(", ", parts) + " and " + last) + (types.size() == 1 ? " Spawner" : " Spawners");
    }

    /** amount of an item, in stacks of the size the game allows. */
    private static List<ItemStack> stacks(ItemStack item, int amount) {
        List<ItemStack> stacks = new ArrayList<>();
        for (int left = amount; left > 0; left -= item.getMaxStackSize()) stacks.add(item.asQuantity(Math.min(left, item.getMaxStackSize())));
        return stacks;
    }

    private static ItemStack item(Material material, String name, TextColor color, Map<String, Integer> enchants) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            if (name != null) meta.customName(Text.of(Text.smallCaps(name), color));
            enchants.forEach((id, level) -> {
                Enchantment enchantment = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(id));
                if (meta instanceof EnchantmentStorageMeta book) book.addStoredEnchant(enchantment, level, true);
                else meta.addEnchant(enchantment, level, true);
            });
        });
        return item;
    }

    private static Map<String, Integer> enchants(Object yaml) {
        if (yaml == null) return Map.of();
        if (!(yaml instanceof Map<?, ?> map)) throw new IllegalArgumentException("write enchants like {sharpness: 5, mending: 1}.");
        Map<String, Integer> enchants = new LinkedHashMap<>();
        for (Object key : map.keySet()) {
            String id = String.valueOf(key).toLowerCase(Locale.ROOT).replace("minecraft:", "");
            // Unit tests have no registries
            if (Bukkit.getServer() != null && (!id.matches("[a-z0-9_/.-]+") || Registry.ENCHANTMENT.get(NamespacedKey.minecraft(id)) == null)) {
                throw new IllegalArgumentException("there is no enchantment called " + id + ".");
            }
            enchants.put(id, (int) number(map, String.valueOf(key), 1, 1, 255));
        }
        return enchants;
    }

    private static long number(Map<?, ?> map, String key, long otherwise, long min, long max) {
        Object value = map.get(key);
        if (value == null) return otherwise;
        long number = Money.count(String.valueOf(value));
        if (number < min || number > max) throw new IllegalArgumentException(key + " is a whole number from " + min + " to " + max + ", not " + value + ".");
        return number;
    }

}
