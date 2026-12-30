package tools.archers.smpcore.spawners;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;
import java.util.random.RandomGenerator;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

/**
 * Shop spawner drops for the bagel and donut profiles. The bagel profile loads customizable hourly
 * rates from spawners.yml (falling back to the measured 2026-10-15 BagelSMP baseline). Mobs a
 * profile doesn't cover use their vanilla loot table. Block spawners use the hourly rates in every
 * profile, and make BLOCKS_PER_HOUR of their block when spawners.yml has none.
 */
public final class SpawnerLoot {
    private SpawnerLoot() {}

    /** One item a spawner makes: perHour is one spawner's output in an hour at the default cycle settings. */
    public record Rate(Material item, double perHour) {
        /** Each spawner stack was watched for 5 minutes on BagelSMP; items counted, times 12, per spawner. */
        static Rate measured(Material item, int items, int spawners) {
            return new Rate(item, items * 12.0 / spawners);
        }
    }

    /** One drop line in a benchmark simulation against expected and BagelSMP measured rates. */
    public record DropBench(Material item, long totalSimulated, double simulatedPerHour, double expectedPerHour, double bagelBaselinePerHour) {}

    /** Result of running a rate benchmark simulation for a spawner configuration. */
    public record BenchmarkResult(SpawnerType type, String profile, int stack, double hours, double rate, long cycles, long totalRolls,
                                  boolean measuredOnBagel, List<DropBench> drops) {
        public double totalSimulatedPerHour() {
            return drops.stream().mapToDouble(DropBench::simulatedPerHour).sum();
        }
        public double totalExpectedPerHour() {
            return drops.stream().mapToDouble(DropBench::expectedPerHour).sum();
        }
        public double totalBagelBaselinePerHour() {
            return drops.stream().mapToDouble(DropBench::bagelBaselinePerHour).sum();
        }
    }

    /** Rolls per spawner per hour at the defaults (2 mobs every 25 seconds), which the bagel rates are relative to. */
    public static final double DEFAULT_ROLLS_PER_HOUR = 3600.0 / 25 * 2;

    /** What a block spawner makes without a rate in spawners.yml: as much as a mob with one drop. */
    public static final double BLOCKS_PER_HOUR = 108;

    /** Measured on BagelSMP on 2026-10-15, from one stack of each spawner type. */
    public static final Map<SpawnerType, List<Rate>> BAGEL = Map.of(
        SpawnerType.of(EntityType.BLAZE), List.of(Rate.measured(Material.BLAZE_ROD, 513, 57)),
        SpawnerType.of(EntityType.PIG), List.of(Rate.measured(Material.PORKCHOP, 9, 1)),
        SpawnerType.of(EntityType.COW), List.of(Rate.measured(Material.LEATHER, 98, 47), Rate.measured(Material.BEEF, 325, 47)),
        SpawnerType.of(EntityType.SKELETON), List.of(Rate.measured(Material.BONE, 188, 40), Rate.measured(Material.ARROW, 172, 40)),
        SpawnerType.of(EntityType.IRON_GOLEM), List.of(Rate.measured(Material.IRON_INGOT, 67, 11), Rate.measured(Material.POPPY, 32, 11)),
        SpawnerType.of(EntityType.CREEPER), List.of(Rate.measured(Material.GUNPOWDER, 54, 6)));

    /** Editable overrides loaded from spawners.yml; empty until loaded. */
    private static volatile Map<SpawnerType, List<Rate>> configured = Map.of();

    /** Loads spawners.yml mob drop rates. Invalid entries are skipped with a warning. */
    public static void load(ConfigurationSection yaml, Logger log) {
        if (yaml == null) { configured = Map.of(); return; }
        ConfigurationSection mobs = yaml.getConfigurationSection("mobs");
        if (mobs == null) { configured = Map.of(); return; }
        Map<SpawnerType, List<Rate>> loaded = new LinkedHashMap<>();
        for (String mobKey : mobs.getKeys(false)) {
            SpawnerType type = SpawnerType.parse(mobKey);
            if (type == null) {
                if (log != null) log.warning("spawners.yml: unknown mob or block " + mobKey);
                continue;
            }
            ConfigurationSection section = mobs.getConfigurationSection(mobKey);
            ConfigurationSection drops = section == null ? null : section.getConfigurationSection("drops");
            if (drops == null) continue;
            List<Rate> rates = new ArrayList<>();
            for (String itemKey : drops.getKeys(false)) {
                Material mat = Material.matchMaterial(itemKey);
                double perHour = drops.getDouble(itemKey, -1);
                if (mat == null || mat == Material.AIR || (org.bukkit.Bukkit.getServer() != null && !mat.isItem()) || !Double.isFinite(perHour) || perHour < 0) {
                    if (log != null) log.warning("spawners.yml: invalid drop " + itemKey + " for " + mobKey);
                    continue;
                }
                rates.add(new Rate(mat, perHour));
            }
            if (!rates.isEmpty()) loaded.put(type, List.copyOf(rates));
        }
        configured = Collections.unmodifiableMap(loaded);
    }

    /** Clears loaded overrides (used by tests). */
    public static void resetOverrides() {
        configured = Map.of();
    }

    /** Configured rates, falling back to the built-in measured map, or a block spawner's default. */
    public static List<Rate> bagelRates(SpawnerType type) {
        List<Rate> custom = configured.get(type);
        if (custom != null) return custom;
        return type.isBlock() ? List.of(new Rate(type.block(), BLOCKS_PER_HOUR)) : BAGEL.get(type);
    }

    /** The hourly rates to roll with, or null if the profile uses its own drops for this mob. */
    private static List<Rate> rates(String profile, SpawnerType type) {
        return type.isBlock() || profile.equals("bagel") ? bagelRates(type) : null;
    }

    /** Everything with configured or built-in rates. */
    public static List<SpawnerType> knownTypes() {
        List<SpawnerType> types = new ArrayList<>(configured.keySet());
        for (EntityType mob : List.of(EntityType.PIG, EntityType.COW, EntityType.ZOMBIE, EntityType.SPIDER,
            EntityType.SKELETON, EntityType.CREEPER, EntityType.ZOMBIFIED_PIGLIN, EntityType.BLAZE, EntityType.IRON_GOLEM)) {
            if (!types.contains(SpawnerType.of(mob))) types.add(SpawnerType.of(mob));
        }
        return List.copyOf(types);
    }

    public static boolean supported(String profile, SpawnerType type) {
        if (type.isBlock()) return true;
        return switch (profile) {
            case "bagel" -> bagelRates(type) != null || donut(type);
            case "donut" -> donut(type);
            default -> false;
        };
    }

    /** One roll's drops. Bagel rates are spread over the default rolls, so the defaults reproduce Bagel's hourly output. */
    public static List<ItemStack> roll(String profile, SpawnerType type) {
        return roll(profile, type, ThreadLocalRandom.current());
    }

    static List<ItemStack> roll(String profile, SpawnerType type, RandomGenerator random) {
        List<ItemStack> drops = new ArrayList<>(2);
        var rates = rates(profile, type);
        if (rates != null) {
            for (Rate rate : rates) {
                int amount = count(rate.perHour() / DEFAULT_ROLLS_PER_HOUR, random);
                if (amount > 0) drops.add(new ItemStack(rate.item(), amount));
            }
            return drops;
        }
        switch (type.mob()) {
            case PIG -> add(drops, Material.PORKCHOP, 1, 3, random);
            case COW -> add(drops, Material.BEEF, 1, 3, random);
            case SPIDER -> {
                add(drops, Material.STRING, 0, 2, random);
                if (random.nextInt(3) == 0) add(drops, Material.SPIDER_EYE, 1, 1, random);
            }
            case ZOMBIFIED_PIGLIN -> add(drops, Material.GOLD_NUGGET, 0, 1, random);
            case SKELETON -> { add(drops, Material.BONE, 0, 2, random); add(drops, Material.ARROW, 0, 2, random); }
            case BLAZE -> add(drops, Material.BLAZE_POWDER, 0, 1, random);
            case CREEPER -> add(drops, Material.GUNPOWDER, 0, 2, random);
            case IRON_GOLEM -> add(drops, Material.IRON_INGOT, 3, 5, random);
            default -> throw new IllegalArgumentException("No classic drop table for " + type.key());
        }
        return drops;
    }

    /**
     * Rolls `rolls` mob drops as aggregated material counts. Exact per-roll for normal counts, and
     * O(1) variance-preserving binomial approximation for huge boosted test batches (>2048 rolls).
     */
    public static Map<Material, Long> rollBatch(String profile, SpawnerType type, long rolls, RandomGenerator random) {
        Map<Material, Long> totals = new LinkedHashMap<>();
        if (rolls <= 0) return totals;
        List<Rate> rates = rates(profile, type);
        if (rates != null && rolls > 2048) {
            for (Rate rate : rates) {
                long amount = sampleMany(rolls, rate.perHour() / DEFAULT_ROLLS_PER_HOUR, random);
                if (amount > 0) totals.merge(rate.item(), amount, Long::sum);
            }
            return totals;
        }
        if (rates != null) {
            for (Rate rate : rates) {
                double perRoll = rate.perHour() / DEFAULT_ROLLS_PER_HOUR;
                long sum = 0;
                for (long i = 0; i < rolls; i++) sum += count(perRoll, random);
                if (sum > 0) totals.merge(rate.item(), sum, Long::sum);
            }
            return totals;
        }
        // Donut profile
        if (rolls > 2048) {
            for (var entry : donutExpectedPerRoll(type).entrySet()) {
                long amount = sampleMany(rolls, entry.getValue(), random);
                if (amount > 0) totals.merge(entry.getKey(), amount, Long::sum);
            }
            return totals;
        }
        for (long i = 0; i < rolls; i++) {
            for (ItemStack item : roll(profile, type, random)) totals.merge(item.getType(), (long) item.getAmount(), Long::sum);
        }
        return totals;
    }

    /** Expected items per hour for a stack with the given rate multiplier and cycle settings. */
    public static Map<Material, Double> expectedPerHour(String profile, SpawnerType type, int stackCount, double rate, long secondsPerCycle, int mobsPerCycle) {
        Map<Material, Double> out = new LinkedHashMap<>();
        if (stackCount <= 0 || rate <= 0 || secondsPerCycle <= 0 || mobsPerCycle <= 0) return out;
        double rollsPerSpawnerPerHour = (3600.0 / secondsPerCycle) * mobsPerCycle;
        List<Rate> rates = rates(profile, type);
        if (rates != null) {
            double scale = (rollsPerSpawnerPerHour / DEFAULT_ROLLS_PER_HOUR) * stackCount * rate;
            for (Rate r : rates) out.put(r.item(), r.perHour() * scale);
            return out;
        }
        if (donut(type)) {
            double scale = rollsPerSpawnerPerHour * stackCount * rate;
            for (var entry : donutExpectedPerRoll(type).entrySet()) out.put(entry.getKey(), entry.getValue() * scale);
        }
        return out;
    }

    /** BagelSMP measured baseline output per hour for `stackCount` spawners at 1.0x (empty if unmeasured). */
    public static Map<Material, Double> bagelBaselinePerHour(SpawnerType type, int stackCount) {
        Map<Material, Double> out = new LinkedHashMap<>();
        List<Rate> rates = BAGEL.get(type);
        if (rates == null || stackCount <= 0) return out;
        for (Rate r : rates) out.put(r.item(), r.perHour() * stackCount);
        return out;
    }

    /** Simulates `hours` of production using the exact cycle + roll math and compares against BagelSMP baseline. */
    public static BenchmarkResult benchmark(String profile, SpawnerType type, int stackCount, double hours, double rate,
                                            long secondsPerCycle, int mobsPerCycle, RandomGenerator random) {
        if (!supported(profile, type)) throw new IllegalArgumentException("Profile '" + profile + "' has no analytical drop table for " + type.key() + ".");
        if (stackCount < 1) throw new IllegalArgumentException("Stack size must be at least 1.");
        if (!Double.isFinite(hours) || hours <= 0 || hours > 10_000) throw new IllegalArgumentException("Hours must be between 0 and 10,000.");
        if (!Double.isFinite(rate) || rate <= 0) throw new IllegalArgumentException("Rate must be above 0.");
        long cycles = Math.max(1L, Math.round(hours * 3600.0 / Math.max(1L, secondsPerCycle)));
        double rollsPerCycle = mobsPerCycle * (double) stackCount * rate;
        long totalRolls = 0;
        Map<Material, Long> simulated = new LinkedHashMap<>();
        // If cycle count is huge, aggregate across cycles cleanly; otherwise roll cycle by cycle
        if (cycles <= 5000) {
            for (long c = 0; c < cycles; c++) {
                long r = rolls(rollsPerCycle, random);
                totalRolls += r;
                for (var e : rollBatch(profile, type, r, random).entrySet()) simulated.merge(e.getKey(), e.getValue(), Long::sum);
            }
        } else {
            totalRolls = rolls(rollsPerCycle * cycles, random);
            simulated.putAll(rollBatch(profile, type, totalRolls, random));
        }
        double simulatedHours = cycles * (double) Math.max(1L, secondsPerCycle) / 3600.0;
        Map<Material, Double> expected = expectedPerHour(profile, type, stackCount, rate, secondsPerCycle, mobsPerCycle);
        Map<Material, Double> baseline = bagelBaselinePerHour(type, stackCount);
        List<Material> materials = new ArrayList<>();
        expected.keySet().forEach(m -> { if (!materials.contains(m)) materials.add(m); });
        baseline.keySet().forEach(m -> { if (!materials.contains(m)) materials.add(m); });
        simulated.keySet().forEach(m -> { if (!materials.contains(m)) materials.add(m); });
        List<DropBench> rows = new ArrayList<>();
        for (Material m : materials) {
            long total = simulated.getOrDefault(m, 0L);
            rows.add(new DropBench(m, total, total / simulatedHours, expected.getOrDefault(m, 0.0), baseline.getOrDefault(m, 0.0)));
        }
        return new BenchmarkResult(type, profile, stackCount, simulatedHours, rate, cycles, totalRolls, BAGEL.containsKey(type), List.copyOf(rows));
    }

    /** A whole number averaging `expected`: its whole part, plus one more with the chance of its fraction. */
    static int count(double expected, RandomGenerator random) {
        int whole = (int) expected;
        return whole + (random.nextDouble() < expected - whole ? 1 : 0);
    }

    /** Unbiased long roll count for fractional expected rolls per cycle (e.g. 0.5x or 1.5x rate). */
    public static long rolls(double expected, RandomGenerator random) {
        if (expected <= 0 || !Double.isFinite(expected)) return 0;
        long whole = (long) Math.floor(expected);
        double frac = expected - whole;
        return whole + (random.nextDouble() < frac ? 1L : 0L);
    }

    /** Fast binomial-like sample for `trials` independent rolls each averaging `perRoll`. */
    static long sampleMany(long trials, double perRoll, RandomGenerator random) {
        if (trials <= 0 || perRoll <= 0) return 0;
        long whole = (long) Math.floor(perRoll);
        double p = perRoll - whole;
        long base = whole * trials;
        if (p <= 0) return base;
        double mean = trials * p;
        double std = Math.sqrt(trials * p * (1.0 - p));
        long extra = Math.round(mean + random.nextGaussian() * std);
        return base + Math.max(0L, Math.min(trials, extra));
    }

    private static Map<Material, Double> donutExpectedPerRoll(SpawnerType type) {
        return switch (type.mob()) {
            case PIG -> Map.of(Material.PORKCHOP, 2.0);
            case COW -> Map.of(Material.BEEF, 2.0);
            case SPIDER -> {
                Map<Material, Double> m = new LinkedHashMap<>();
                m.put(Material.STRING, 1.0);
                m.put(Material.SPIDER_EYE, 1.0 / 3.0);
                yield m;
            }
            case ZOMBIFIED_PIGLIN -> Map.of(Material.GOLD_NUGGET, 0.5);
            case SKELETON -> {
                Map<Material, Double> m = new LinkedHashMap<>();
                m.put(Material.BONE, 1.0);
                m.put(Material.ARROW, 1.0);
                yield m;
            }
            case BLAZE -> Map.of(Material.BLAZE_POWDER, 0.5);
            case CREEPER -> Map.of(Material.GUNPOWDER, 1.0);
            case IRON_GOLEM -> Map.of(Material.IRON_INGOT, 4.0);
            default -> Map.of();
        };
    }

    private static boolean donut(SpawnerType type) {
        return !type.isBlock() && switch (type.mob()) {
            case PIG, COW, SPIDER, ZOMBIFIED_PIGLIN, SKELETON, BLAZE, CREEPER, IRON_GOLEM -> true;
            default -> false;
        };
    }

    private static void add(List<ItemStack> drops, Material item, int min, int max, RandomGenerator random) {
        int amount = random.nextInt(min, max + 1);
        if (amount > 0) drops.add(new ItemStack(item, amount));
    }
}
