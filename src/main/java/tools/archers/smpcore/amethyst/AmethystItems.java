package tools.archers.smpcore.amethyst;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.random.RandomGenerator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;

/**
 * BagelSMP's seven Amethyst items (Tree Chopper, Sell Wand, Drill, Shovel, Elytra, Shard Booster,
 * Gift Box) plus our Water and Lava Buckets. Timed items carry a live "Self Destruct:" countdown in
 * lore + PDC and vanish when expired. Buckets carry a "Uses:" count instead and turn into a plain
 * bucket after the last one. None of them can be sold via /sell, but all can be traded on /ah.
 */
public final class AmethystItems {
    public static final TextColor COLOR = TextColor.color(0x6E3AAD);
    public static final TextColor SELF_DESTRUCT_COLOR = TextColor.color(0xFF6B6B);
    public static final Color BUKKIT_COLOR = Color.fromRGB(0x6E, 0x3A, 0xAD);
    public static final NamespacedKey TYPE_KEY = new NamespacedKey("smpcore", "amethyst_type");
    public static final NamespacedKey EXPIRES_KEY = new NamespacedKey("smpcore", "amethyst_expires");
    public static final NamespacedKey USES_KEY = new NamespacedKey("smpcore", "amethyst_uses");
    public static final int BUCKET_USES = 100;

    public enum Type {
        TREE_CHOPPER("tree_chopper", "Amethyst Tree Chopper", Material.NETHERITE_AXE, true, List.of("Breaks Trees Instantly")),
        SELL_WAND("sell_wand", "Amethyst Sell Wand", Material.NETHERITE_AXE, true, List.of("Instantly Sells All Items in A Chest")),
        DRILL("drill", "Amethyst Drill", Material.NETHERITE_PICKAXE, true, List.of("9 Blocks Per Break")),
        SHOVEL("shovel", "Amethyst Shovel", Material.NETHERITE_SHOVEL, true, List.of("9 Blocks Per Break")),
        ELYTRA("elytra", "Amethyst Elytra", Material.ELYTRA, true, List.of()),
        SHARD_BOOSTER("shard_booster", "Amethyst Shard Booster", Material.POTION, false, List.of("4x Shard Production for 24 hours")),
        GIFT_BOX("gift_box", "Amethyst Gift Box", Material.AMETHYST_CLUSTER, false, List.of(
            "Unwrap for Random Amethyst Crate Items",
            "",
            "● 100% Chance of 1 Item",
            "● 50% Chance of 2 Items",
            "● 25% Chance of 3 Items")),
        WATER_BUCKET("water_bucket", "Amethyst Water Bucket", Material.WATER_BUCKET, false, List.of("Places Water " + BUCKET_USES + " Times")),
        LAVA_BUCKET("lava_bucket", "Amethyst Lava Bucket", Material.LAVA_BUCKET, false, List.of("Places Lava " + BUCKET_USES + " Times"));

        public final String id;
        public final String label;
        public final Material material;
        public final boolean timed;
        public final List<String> description;

        Type(String id, String label, Material material, boolean timed, List<String> description) {
            this.id = id;
            this.label = label;
            this.material = material;
            this.timed = timed;
            this.description = description;
        }

        public boolean bucket() {
            return this == WATER_BUCKET || this == LAVA_BUCKET;
        }

        public static Optional<Type> parse(String input) {
            if (input == null) return Optional.empty();
            String clean = input.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
            for (Type t : values()) {
                if (t.id.equals(clean) || t.name().equalsIgnoreCase(clean)) return Optional.of(t);
            }
            return Optional.empty();
        }
    }

    private AmethystItems() {}

    /** Creates an Amethyst item using the configured self-destruct duration (default 72h). */
    public static ItemStack create(Type type) {
        long hours = SMPCore.get() == null ? 72 : SMPCore.get().getConfig().getLong("amethyst.self-destruct-hours", 72);
        return create(type, hours);
    }

    /** Creates an Amethyst item with an explicit self-destruct duration in hours (0 = no expiration). */
    public static ItemStack create(Type type, long selfDestructHours) {
        long expires = (type.timed && selfDestructHours > 0)
            ? System.currentTimeMillis() + Duration.ofHours(selfDestructHours).toMillis()
            : 0L;
        return buildItem(type, expires, null);
    }

    /** Display-only preview for the Amethyst Crate choice menu (shows "3d 0m 0s" without ticking). */
    public static ItemStack preview(Type type) {
        long hours = SMPCore.get() == null ? 72 : SMPCore.get().getConfig().getLong("amethyst.self-destruct-hours", 72);
        String previewTimer = (type.timed && hours > 0) ? formatTimer(Duration.ofHours(hours).toMillis()) : null;
        return buildItem(type, 0L, previewTimer);
    }

    private static ItemStack buildItem(Type type, long expires, String staticTimerLabel) {
        ItemStack stack = new ItemStack(type.material);
        stack.editMeta(meta -> {
            meta.customName(Text.of(Text.smallCaps(type.label), COLOR));
            meta.getPersistentDataContainer().set(TYPE_KEY, PersistentDataType.STRING, type.id);
            if (expires > 0) meta.getPersistentDataContainer().set(EXPIRES_KEY, PersistentDataType.LONG, expires);
            if (type.bucket()) meta.getPersistentDataContainer().set(USES_KEY, PersistentDataType.INTEGER, BUCKET_USES);
            applyEnchantsAndStyle(type, meta);
            meta.lore(buildLore(type, expires, staticTimerLabel, System.currentTimeMillis(), type.bucket() ? BUCKET_USES : 0));
        });
        return stack;
    }

    private static void applyEnchantsAndStyle(Type type, ItemMeta meta) {
        switch (type) {
            case TREE_CHOPPER -> {
                meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
                meta.addEnchant(Enchantment.MENDING, 1, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            }
            case SELL_WAND -> {
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            case DRILL -> {
                meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
                meta.addEnchant(Enchantment.FORTUNE, 3, true);
                meta.addEnchant(Enchantment.MENDING, 1, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            }
            case SHOVEL -> {
                meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
                meta.addEnchant(Enchantment.MENDING, 1, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            }
            case ELYTRA -> {
                meta.addEnchant(Enchantment.MENDING, 1, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            }
            case SHARD_BOOSTER -> {
                if (meta instanceof PotionMeta pm) {
                    pm.setColor(BUKKIT_COLOR);
                    pm.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
                }
            }
            case GIFT_BOX -> {
                meta.addEnchant(Enchantment.LUCK_OF_THE_SEA, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            case WATER_BUCKET, LAVA_BUCKET -> {
                meta.setEnchantmentGlintOverride(true);
            }
        }
    }

    private static List<Component> buildLore(Type type, long expires, String staticTimerLabel, long now, int uses) {
        List<Component> lore = new ArrayList<>();
        for (String line : type.description) {
            if (line.isEmpty()) lore.add(Component.empty());
            else if (line.startsWith("●")) lore.add(Text.of(line, COLOR));
            else lore.add(Text.of(line, Text.GRAY));
        }
        String timer = staticTimerLabel != null ? staticTimerLabel : (expires > 0 ? formatTimer(Math.max(0, expires - now)) : null);
        if (timer != null) {
            if (!lore.isEmpty()) lore.add(Component.empty());
            lore.add(Text.of("Self Destruct:", SELF_DESTRUCT_COLOR));
            lore.add(Text.of(timer, SELF_DESTRUCT_COLOR));
        }
        if (type.bucket()) {
            if (!lore.isEmpty()) lore.add(Component.empty());
            lore.add(Text.of("Uses: ", Text.GRAY, usesLabel(uses), COLOR));
        }
        return lore;
    }

    public static Optional<Type> typeOf(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR || !stack.hasItemMeta()) return Optional.empty();
        String id = stack.getItemMeta().getPersistentDataContainer().get(TYPE_KEY, PersistentDataType.STRING);
        return Type.parse(id);
    }

    public static boolean isAmethyst(ItemStack stack) {
        return typeOf(stack).isPresent();
    }

    public static long expiresAt(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return 0L;
        Long value = stack.getItemMeta().getPersistentDataContainer().get(EXPIRES_KEY, PersistentDataType.LONG);
        return value == null ? 0L : value;
    }

    public static boolean isExpired(ItemStack stack, long now) {
        long exp = expiresAt(stack);
        return exp > 0 && now >= exp;
    }

    /** Updates the visible Self Destruct countdown lore on a timed Amethyst item. */
    public static boolean refreshLore(ItemStack stack, long now) {
        Optional<Type> type = typeOf(stack);
        if (type.isEmpty()) return false;
        long exp = expiresAt(stack);
        if (exp <= 0) return false;
        stack.editMeta(meta -> meta.lore(buildLore(type.get(), exp, null, now, 0)));
        return true;
    }

    /** Uses left on an Amethyst Bucket, or 0 if the stack isn't one. */
    public static int usesLeft(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return 0;
        Integer value = stack.getItemMeta().getPersistentDataContainer().get(USES_KEY, PersistentDataType.INTEGER);
        return value == null ? 0 : value;
    }

    /**
     * The Amethyst Bucket left after one pour: the same bucket with one use fewer, or a plain empty
     * bucket once the last use is gone.
     */
    public static ItemStack afterPour(ItemStack bucket) {
        Type type = typeOf(bucket).filter(Type::bucket).orElseThrow();
        int left = usesLeft(bucket) - 1;
        if (left <= 0) return new ItemStack(Material.BUCKET);
        ItemStack next = bucket.clone();
        next.setAmount(1);
        next.editMeta(meta -> {
            meta.getPersistentDataContainer().set(USES_KEY, PersistentDataType.INTEGER, left);
            meta.lore(buildLore(type, 0L, null, 0L, left));
        });
        return next;
    }

    /** The bucket tooltip's count: "73/100". */
    public static String usesLabel(int uses) {
        return Math.max(0, uses) + "/" + BUCKET_USES;
    }

    /** Formats remaining self-destruct time like BagelSMP: "2d 5h 1m" or "12m 30s". */
    public static String formatTimer(long millis) {
        long totalSec = Math.max(0, millis / 1000);
        long days = totalSec / 86400;
        long hours = (totalSec % 86400) / 3600;
        long mins = (totalSec % 3600) / 60;
        long secs = totalSec % 60;
        if (days > 0) return days + "d " + hours + "h " + mins + "m";
        if (hours > 0) return hours + "h " + mins + "m " + secs + "s";
        return mins + "m " + secs + "s";
    }

    /** Rolls 1-3 random Amethyst items for a Gift Box (100% 1st, 50% 2nd, 25% 3rd). */
    public static List<Type> rollGiftBox(RandomGenerator random) {
        Type[] all = Type.values();
        List<Type> rolled = new ArrayList<>(3);
        rolled.add(all[random.nextInt(all.length)]);
        if (random.nextDouble() < 0.50) rolled.add(all[random.nextInt(all.length)]);
        if (random.nextDouble() < 0.25) rolled.add(all[random.nextInt(all.length)]);
        return rolled;
    }

    /** Darker purple amethyst dust burst + configured amethyst sound. */
    public static void playEffects(Location at, int intensity) {
        World world = at.getWorld();
        if (world == null) return;
        spawnBurst(at, intensity);
        playToolSound(at);
    }

    /** Plays the configured amethyst tool sound (default: clean amethyst resonate ring, no heavy thud). */
    public static void playToolSound(Location at) {
        World world = at.getWorld();
        if (world == null) return;
        String id = SMPCore.get() == null ? "block_amethyst_block_resonate"
            : SMPCore.get().getConfig().getString("amethyst.sound", "block_amethyst_block_resonate");
        Sound sound = switch (id.toLowerCase(Locale.ROOT)) {
            case "none" -> null;
            case "block_amethyst_block_break" -> Sound.BLOCK_AMETHYST_BLOCK_BREAK;
            case "block_amethyst_block_chime" -> Sound.BLOCK_AMETHYST_BLOCK_CHIME;
            case "block_amethyst_block_hit" -> Sound.BLOCK_AMETHYST_BLOCK_HIT;
            case "block_amethyst_cluster_place" -> Sound.BLOCK_AMETHYST_CLUSTER_PLACE;
            default -> Sound.BLOCK_AMETHYST_BLOCK_RESONATE;
        };
        if (sound == null) return;
        float pitch = 0.92f + (float) (Math.random() * 0.16);
        world.playSound(at, sound, 0.75f, pitch);
    }

    /** Darker purple amethyst dust burst without sound. */
    public static void spawnBurst(Location at, int intensity) {
        World world = at.getWorld();
        if (world == null) return;
        double x = at.getX(), y = at.getY(), z = at.getZ();
        world.spawnParticle(Particle.DUST, x, y, z, Math.max(6, intensity), 0.4, 0.4, 0.4, 0.0,
            new Particle.DustOptions(BUKKIT_COLOR, 1.0f));
    }

    /** Darker purple amethyst dust puff on an individual broken block (no extra sound, no pink X particles). */
    public static void spawnSparkle(Location at) {
        World world = at.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.DUST, at.getX(), at.getY(), at.getZ(), 5, 0.4, 0.4, 0.4, 0.0,
            new Particle.DustOptions(BUKKIT_COLOR, 1.0f));
    }
}
