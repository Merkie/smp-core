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
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;

/**
 * BagelSMP's seven Amethyst items (Tree Chopper, Sell Wand, Drill, Shovel, Elytra, Shard Booster,
 * Gift Box) plus our Water and Lava Buckets. Tools and the Elytra carry a live "Self Destruct:"
 * countdown in lore + PDC and vanish when it ends; the others do too when hours are given for them.
 * Buckets also carry a "Uses:" count and turn into a plain bucket after the last one. None of them
 * can be sold via /sell, but all can be traded on /ah. Their names and color come from {@link Names}.
 */
public final class AmethystItems {
    public static final TextColor SELF_DESTRUCT_COLOR = TextColor.color(0xFF6B6B);
    public static final NamespacedKey TYPE_KEY = new NamespacedKey("smpcore", "amethyst_type");
    public static final NamespacedKey EXPIRES_KEY = new NamespacedKey("smpcore", "amethyst_expires");
    public static final NamespacedKey USES_KEY = new NamespacedKey("smpcore", "amethyst_uses");
    /** On a gift box given with its own hours: its contents get the same. */
    private static final NamespacedKey HOURS_KEY = new NamespacedKey("smpcore", "amethyst_hours");
    public static final int BUCKET_USES = 100;

    public enum Type {
        TREE_CHOPPER("tree_chopper", "Tree Chopper", Material.NETHERITE_AXE, true, List.of("Breaks Trees Instantly")),
        SELL_WAND("sell_wand", "Sell Wand", Material.NETHERITE_AXE, true, List.of("Instantly Sells All Items in A Chest")),
        DRILL("drill", "Drill", Material.NETHERITE_PICKAXE, true, List.of("9 Blocks Per Break")),
        SHOVEL("shovel", "Shovel", Material.NETHERITE_SHOVEL, true, List.of("9 Blocks Per Break")),
        ELYTRA("elytra", "Elytra", Material.ELYTRA, true, List.of()),
        SHARD_BOOSTER("shard_booster", "{shard} Booster", Material.POTION, false, List.of("{multiplier}x {shard} Production for {hours} hours")),
        GIFT_BOX("gift_box", "Gift Box", Material.AMETHYST_CLUSTER, false, List.of(
            "Unwrap for Random {amethyst} Crate Items",
            "",
            "● 100% Chance of 1 Item",
            "● 50% Chance of 2 Items",
            "● 25% Chance of 3 Items")),
        WATER_BUCKET("water_bucket", "Water Bucket", Material.WATER_BUCKET, false, List.of("Places Water " + BUCKET_USES + " Times")),
        LAVA_BUCKET("lava_bucket", "Lava Bucket", Material.LAVA_BUCKET, false, List.of("Places Lava " + BUCKET_USES + " Times"));

        public final String id;
        private final String name;
        private final Material material;
        /** Whether it self-destructs after amethyst.self-destruct-hours when no hours are given for it. */
        public final boolean timed;
        private final List<String> description;

        Type(String id, String name, Material material, boolean timed, List<String> description) {
            this.id = id;
            this.name = name;
            this.material = material;
            this.timed = timed;
            this.description = description;
        }

        /** "Amethyst Drill", with this server's word for Amethyst. */
        public String label() {
            return Names.get().amethyst() + " " + Names.get().fill(name);
        }

        /** The gray lines under the name. */
        public List<String> description() {
            return description.stream().map(line -> Names.get().fill(line)
                .replace("{multiplier}", String.valueOf(setting("amethyst.shard-booster-multiplier", 4)))
                .replace("{hours}", String.valueOf(setting("amethyst.shard-booster-hours", 24)))).toList();
        }

        public Material material() {
            if (this != GIFT_BOX || SMPCore.get() == null) return material;
            Material chosen = Material.matchMaterial(SMPCore.get().getConfig().getString("amethyst.gift-box-item", ""));
            return chosen == null ? material : chosen;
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

    /** The name and lore color. */
    public static TextColor color() {
        return Names.get().amethystColor();
    }

    private static Color dust() {
        return Color.fromRGB(color().value());
    }

    private static long setting(String path, long otherwise) {
        return SMPCore.get() == null ? otherwise : SMPCore.get().getConfig().getLong(path, otherwise);
    }

    /** Hours until a type self-destructs when none are given: the configured ones (72) for the timed ones, never for the rest. */
    private static long defaultHours(Type type) {
        return type.timed ? setting("amethyst.self-destruct-hours", 72) : 0;
    }

    /** Creates an Amethyst item with its usual self-destruct time. */
    public static ItemStack create(Type type) {
        return create(type, null);
    }

    /** Creates an Amethyst item that self-destructs after this many hours, whatever its type (0 = never, null = as usual). */
    public static ItemStack create(Type type, Long hours) {
        long chosen = hours == null ? defaultHours(type) : hours;
        // Rounded up to a minute, so that several given together still stack
        long expires = chosen <= 0 ? 0 : (System.currentTimeMillis() / 60_000 + 1) * 60_000 + Duration.ofHours(chosen).toMillis();
        ItemStack stack = buildItem(type, expires, null);
        if (type == Type.GIFT_BOX && hours != null) {
            stack.editMeta(meta -> meta.getPersistentDataContainer().set(HOURS_KEY, PersistentDataType.LONG, hours));
        }
        return stack;
    }

    /** What a gift box's contents are created with: the hours it was given with, or null for each item's usual ones. */
    public static Long contentHours(ItemStack giftBox) {
        return giftBox.getItemMeta().getPersistentDataContainer().get(HOURS_KEY, PersistentDataType.LONG);
    }

    /** Display-only, for crate menus: the timer shows the whole time ("3d 0h 0m") and doesn't tick. Hours as in create. */
    public static ItemStack preview(Type type, Long hours) {
        long chosen = hours == null ? defaultHours(type) : hours;
        return buildItem(type, 0L, chosen > 0 ? formatTimer(Duration.ofHours(chosen).toMillis()) : null);
    }

    private static ItemStack buildItem(Type type, long expires, String staticTimerLabel) {
        ItemStack stack = new ItemStack(type.material());
        stack.editMeta(meta -> {
            meta.customName(name(type));
            meta.getPersistentDataContainer().set(TYPE_KEY, PersistentDataType.STRING, type.id);
            if (expires > 0) meta.getPersistentDataContainer().set(EXPIRES_KEY, PersistentDataType.LONG, expires);
            if (type.bucket()) meta.getPersistentDataContainer().set(USES_KEY, PersistentDataType.INTEGER, BUCKET_USES);
            applyEnchantsAndStyle(type, meta);
            meta.lore(buildLore(type, expires, staticTimerLabel, System.currentTimeMillis(), type.bucket() ? BUCKET_USES : 0));
        });
        return stack;
    }

    private static Component name(Type type) {
        return Text.of(Text.smallCaps(type.label()), color());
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
                    pm.setColor(dust());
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
        for (String line : type.description()) {
            if (line.isEmpty()) lore.add(Component.empty());
            else if (line.startsWith("●")) lore.add(Text.of(line, color()));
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
            lore.add(Text.of("Uses: ", Text.GRAY, usesLabel(uses), color()));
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

    /**
     * Brings an Amethyst item up to date: its countdown, and its name, lore and color if the server
     * calls them something else now. Returns whether anything changed. Other items stay as they are.
     */
    public static boolean refresh(ItemStack stack, long now) {
        Type type = typeOf(stack).orElse(null);
        if (type == null) return false;
        ItemMeta meta = stack.getItemMeta();
        List<Component> lore = buildLore(type, expiresAt(stack), null, now, usesLeft(stack));
        // A name typed on an anvil has no color of its own; leave that one alone
        boolean rename = meta.customName() != null && meta.customName().color() != null && !meta.customName().equals(name(type));
        if (!rename && lore.equals(meta.hasLore() ? meta.lore() : List.of())) return false;
        if (rename) {
            meta.customName(name(type));
            if (meta instanceof PotionMeta potion) potion.setColor(dust());
        }
        meta.lore(lore);
        stack.setItemMeta(meta);
        return true;
    }

    /** Moves an item's self-destruct time later, for one that waited somewhere before the player got it. */
    public static void postpone(ItemStack stack, long millis) {
        long expires = expiresAt(stack);
        if (expires <= 0 || millis < 60_000) return;
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(EXPIRES_KEY, PersistentDataType.LONG, expires + millis / 60_000 * 60_000));
        refresh(stack, System.currentTimeMillis());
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
            meta.lore(buildLore(type, expiresAt(bucket), null, System.currentTimeMillis(), left));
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

    /** A burst of dust in the Amethyst color, and the configured sound. */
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

    /** A burst of dust in the Amethyst color, without sound. */
    public static void spawnBurst(Location at, int intensity) {
        World world = at.getWorld();
        if (world == null) return;
        double x = at.getX(), y = at.getY(), z = at.getZ();
        world.spawnParticle(Particle.DUST, x, y, z, Math.max(6, intensity), 0.4, 0.4, 0.4, 0.0,
            new Particle.DustOptions(dust(), 1.0f));
    }

    /** A puff of dust in the Amethyst color on one broken block (no extra sound, no pink X particles). */
    public static void spawnSparkle(Location at) {
        World world = at.getWorld();
        if (world == null) return;
        world.spawnParticle(Particle.DUST, at.getX(), at.getY(), at.getZ(), 5, 0.4, 0.4, 0.4, 0.0,
            new Particle.DustOptions(dust(), 1.0f));
    }
}
