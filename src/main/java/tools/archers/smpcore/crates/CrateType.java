package tools.archers.smpcore.crates;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.amethyst.AmethystItems;
import tools.archers.smpcore.spawners.SpawnerType;

/** BagelSMP's four Choice Crates: players pick the exact item they want instead of rolling randomly. */
public enum CrateType {
    COMMON("common", "Common", TextColor.color(0x3CA720), Color.fromRGB(0x3C, 0xA7, 0x20), Material.CHEST),
    PRIME("prime", "Prime", TextColor.color(0x2386D3), Color.fromRGB(0x23, 0x86, 0xD3), Material.CHEST),
    GOLD("gold", "Gold", TextColor.color(0xE3B900), Color.fromRGB(0xE3, 0xB9, 0x00), Material.CHEST),
    AMETHYST("amethyst", "Amethyst", TextColor.color(0x6E3AAD), Color.fromRGB(0x6E, 0x3A, 0xAD), Material.ENDER_CHEST);

    public record Choice(int slot, String label, ItemStack preview, Supplier<ItemStack> create) {}

    public final String id;
    public final String label;
    public final TextColor color;
    public final Color particleColor;
    public final Material displayBlock;

    CrateType(String id, String label, TextColor color, Color particleColor, Material displayBlock) {
        this.id = id;
        this.label = label;
        this.color = color;
        this.particleColor = particleColor;
        this.displayBlock = displayBlock;
    }

    public String keyName() {
        return label + " Key";
    }

    public String crateName() {
        return label + " Crate";
    }

    public static Optional<CrateType> parse(String raw) {
        if (raw == null) return Optional.empty();
        String s = raw.trim().toLowerCase(Locale.ROOT);
        for (CrateType c : values()) {
            if (c.id.equals(s) || c.label.equalsIgnoreCase(s)) return Optional.of(c);
        }
        return Optional.empty();
    }

    /** Choices shown in the 3-row "Choose 1 Item" crate menu. */
    public List<Choice> choices() {
        return switch (this) {
            case COMMON -> List.of(
                gear(10, Material.DIAMOND_HELMET, "Common Helmet", false),
                gear(11, Material.DIAMOND_CHESTPLATE, "Common Chestplate", false),
                gear(12, Material.DIAMOND_LEGGINGS, "Common Leggings", false),
                gear(13, Material.DIAMOND_BOOTS, "Common Boots", false),
                gear(14, Material.DIAMOND_SWORD, "Common Sword", false),
                gear(15, Material.DIAMOND_PICKAXE, "Common Pickaxe", false),
                gear(16, Material.DIAMOND_SHOVEL, "Common Shovel", false)
            );
            case PRIME -> List.of(
                gear(10, Material.NETHERITE_HELMET, "Prime Helmet", true),
                gear(11, Material.NETHERITE_CHESTPLATE, "Prime Chestplate", true),
                gear(12, Material.NETHERITE_LEGGINGS, "Prime Leggings", true),
                gear(13, Material.NETHERITE_BOOTS, "Prime Boots", true),
                gear(14, Material.NETHERITE_SWORD, "Prime Sword", true),
                gear(15, Material.NETHERITE_AXE, "Prime Axe", true),
                gear(16, Material.NETHERITE_PICKAXE, "Prime Pickaxe", true)
            );
            case GOLD -> {
                EntityType[] mobs = {
                    EntityType.PIG, EntityType.COW, EntityType.ZOMBIE, EntityType.SPIDER,
                    EntityType.SKELETON, EntityType.CREEPER, EntityType.ZOMBIFIED_PIGLIN,
                    EntityType.BLAZE, EntityType.IRON_GOLEM
                };
                List<Choice> list = new ArrayList<>(mobs.length);
                for (int i = 0; i < mobs.length; i++) {
                    EntityType mob = mobs[i];
                    String name = Text.titleCase(mob.getKey().getKey()) + " Spawner";
                    ItemStack preview = SMPCore.get().shop().spawner(SpawnerType.of(mob));
                    list.add(new Choice(9 + i, name, preview, () -> SMPCore.get().shop().spawner(SpawnerType.of(mob))));
                }
                yield list;
            }
            case AMETHYST -> {
                AmethystItems.Type[] types = AmethystItems.Type.values();
                List<Choice> list = new ArrayList<>(types.length);
                for (int i = 0; i < types.length; i++) {
                    AmethystItems.Type type = types[i];
                    list.add(new Choice(9 + i, type.label, AmethystItems.preview(type), () -> AmethystItems.create(type)));
                }
                yield list;
            }
        };
    }

    private Choice gear(int slot, Material material, String name, boolean prime) {
        Supplier<ItemStack> make = () -> {
            ItemStack item = new ItemStack(material);
            item.editMeta(meta -> {
                meta.customName(Text.of(Text.smallCaps(name), color));
                String mat = material.name();
                if (mat.endsWith("_HELMET") || mat.endsWith("_CHESTPLATE") || mat.endsWith("_LEGGINGS") || mat.endsWith("_BOOTS")) {
                    meta.addEnchant(Enchantment.PROTECTION, prime ? 4 : 2, true);
                    meta.addEnchant(Enchantment.UNBREAKING, prime ? 3 : 2, true);
                    if (prime) meta.addEnchant(Enchantment.MENDING, 1, true);
                } else if (mat.endsWith("_SWORD")) {
                    meta.addEnchant(Enchantment.SHARPNESS, prime ? 5 : 2, true);
                    meta.addEnchant(Enchantment.UNBREAKING, prime ? 3 : 2, true);
                    if (prime) meta.addEnchant(Enchantment.MENDING, 1, true);
                } else {
                    meta.addEnchant(Enchantment.EFFICIENCY, prime ? 5 : 3, true);
                    meta.addEnchant(Enchantment.UNBREAKING, prime ? 3 : 2, true);
                    if (prime) meta.addEnchant(Enchantment.MENDING, 1, true);
                }
            });
            return item;
        };
        return new Choice(slot, name, make.get(), make);
    }
}
