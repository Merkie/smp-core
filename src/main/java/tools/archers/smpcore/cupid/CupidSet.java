package tools.archers.smpcore.cupid;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Repairable;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.keys.ItemTypeKeys;
import io.papermc.paper.registry.set.RegistrySet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.tag.DamageTypeTags;
import tools.archers.smpcore.Text;

/**
 * The Cupid Set: dyed leather with netherite's armor, toughness, knockback resistance, durability,
 * fireproofing and repair material, plus stronger enchants and extra hearts. Wearing all four adds
 * the set bonus, and the chestplate brings the model ({@link CupidModel}).
 */
public final class CupidSet {
    public static final TextColor COLOR = TextColor.color(0xFF6FA8);
    public static final NamespacedKey KEY = new NamespacedKey("smpcore", "cupid_piece");
    /** Half hearts added by each piece. */
    static final double EXTRA_HEALTH = 2;

    public enum Piece {
        HELMET("Helmet", Material.LEATHER_HELMET, EquipmentSlot.HEAD, 0xFFA3C7, 3, 407),
        CHESTPLATE("Chestplate", Material.LEATHER_CHESTPLATE, EquipmentSlot.CHEST, 0xFF4F8E, 8, 592),
        LEGGINGS("Leggings", Material.LEATHER_LEGGINGS, EquipmentSlot.LEGS, 0xFF8DB9, 6, 555),
        BOOTS("Boots", Material.LEATHER_BOOTS, EquipmentSlot.FEET, 0xC2185B, 3, 481);

        public final String id = name().toLowerCase(Locale.ROOT);
        final String label;
        final Material material;
        final EquipmentSlot slot;
        final int dye;
        final int armor;
        final int durability;

        Piece(String label, Material material, EquipmentSlot slot, int dye, int armor, int durability) {
            this.label = label;
            this.material = material;
            this.slot = slot;
            this.dye = dye;
            this.armor = armor;
            this.durability = durability;
        }

        Map<Enchantment, Integer> enchants() {
            return switch (this) {
                case HELMET -> Map.of(Enchantment.RESPIRATION, 3, Enchantment.AQUA_AFFINITY, 1);
                case CHESTPLATE -> Map.of(Enchantment.THORNS, 3);
                case LEGGINGS -> Map.of(Enchantment.SWIFT_SNEAK, 3);
                case BOOTS -> Map.of(Enchantment.FEATHER_FALLING, 4, Enchantment.DEPTH_STRIDER, 3, Enchantment.SOUL_SPEED, 3);
            };
        }
    }

    private CupidSet() {}

    /** What /smp cupid takes: the whole set or one piece. */
    public static List<String> names() {
        List<String> names = new ArrayList<>(List.of("set"));
        for (Piece piece : Piece.values()) names.add(piece.id);
        return names;
    }

    public static ItemStack create(Piece piece) {
        ItemStack stack = new ItemStack(piece.material);
        stack.editMeta(LeatherArmorMeta.class, meta -> {
            meta.customName(Text.of(Text.smallCaps("Cupid " + piece.label), COLOR));
            meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, piece.id);
            meta.setColor(Color.fromRGB(piece.dye));
            meta.addItemFlags(ItemFlag.HIDE_DYE);
            meta.setDamageResistant(DamageTypeTags.IS_FIRE);
            ((Damageable) meta).setMaxDamage(piece.durability);
            // Setting any modifier drops the leather defaults, so all of netherite's are listed here
            modifier(meta, piece, Attribute.ARMOR, "armor", piece.armor);
            modifier(meta, piece, Attribute.ARMOR_TOUGHNESS, "toughness", 3);
            modifier(meta, piece, Attribute.KNOCKBACK_RESISTANCE, "knockback", 0.1);
            modifier(meta, piece, Attribute.MAX_HEALTH, "health", EXTRA_HEALTH);
            meta.addEnchant(Enchantment.PROTECTION, 5, true);
            meta.addEnchant(Enchantment.UNBREAKING, 4, true);
            meta.addEnchant(Enchantment.MENDING, 1, true);
            piece.enchants().forEach((enchant, level) -> meta.addEnchant(enchant, level, true));
            meta.lore(lore(piece));
        });
        stack.setData(DataComponentTypes.REPAIRABLE, Repairable.repairable(RegistrySet.keySet(RegistryKey.ITEM, ItemTypeKeys.NETHERITE_INGOT)));
        return stack;
    }

    private static void modifier(LeatherArmorMeta meta, Piece piece, Attribute attribute, String name, double amount) {
        meta.addAttributeModifier(attribute, new AttributeModifier(new NamespacedKey("smpcore", "cupid_" + piece.id + "_" + name),
            amount, AttributeModifier.Operation.ADD_NUMBER, piece.slot.getGroup()));
    }

    private static List<Component> lore(Piece piece) {
        List<Component> lore = new ArrayList<>();
        lore.add(Text.of("As Strong as Netherite", Text.GRAY));
        if (piece == Piece.CHESTPLATE) lore.add(Text.of("Grows Cupid's Wings and Bow", Text.GRAY));
        lore.add(Component.empty());
        lore.add(Text.of("Full Set:", COLOR));
        lore.add(Text.of("● Regeneration I", COLOR));
        lore.add(Text.of("● Strength I", COLOR));
        lore.add(Text.of("● Speed II", COLOR));
        return lore;
    }

    public static boolean isCupid(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getPersistentDataContainer().has(KEY, PersistentDataType.STRING);
    }

    static boolean wearsChestplate(Player player) {
        return isCupid(player.getInventory().getChestplate());
    }

    static boolean wearsFullSet(Player player) {
        for (ItemStack piece : player.getInventory().getArmorContents()) if (!isCupid(piece)) return false;
        return true;
    }
}
