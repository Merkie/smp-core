package tools.archers.smpcore.admin;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.bukkit.configuration.ConfigurationSection;
import tools.archers.smpcore.Brand;
import tools.archers.smpcore.Money;

/** The editable config contract, shared by commands, signs and file validation. */
public final class ConfigOptions {
    public record Option(String path, String label, String group, Function<String, Object> parser, boolean toggle) {
        public Object parse(String text) { return parser.apply(text.trim()); }
        public String value(ConfigurationSection config) {
            Object value = config.get(path);
            return value instanceof List<?> list ? String.join(",", list.stream().map(Object::toString).toList()) : String.valueOf(value == null ? "" : value);
        }
    }

    public static final List<Option> ALL = List.of(
        text("server.name", "Server Name", "Server", typed -> {
            if (typed.isEmpty() || typed.equalsIgnoreCase("none")) return "";
            String name = Brand.cleanName(typed);
            if (name == null) throw invalid("Use up to 16 letters, numbers or underscores.");
            return name;
        }),
        text("server.theme", "Theme Color", "Server", ConfigOptions::color),
        text("server.second", "Second Color", "Server", ConfigOptions::color),
        text("server.region", "Region", "Server"),
        bool("ui.dialogs", "Native Dialog UI", "Server"),
        bool("sidebar.enabled", "Sidebar", "Server"),
        text("sidebar.title", "Sidebar Title", "Server"),
        text("sidebar.footer", "Sidebar Text", "Server"),
        money("starting-balance", "Starting Balance", "Economy", 0),
        money("pay.minimum", "Minimum Payment", "Economy", 1),
        decimal("sell-multiplier.step", "Multiplier Step", "Economy", 0, Double.MAX_VALUE),
        text("sell-multiplier.thresholds", "Multiplier Thresholds", "Economy", ConfigOptions::thresholds),
        count("auction.duration-hours", "Listing Duration (hours)", "Auctions", 1, Long.MAX_VALUE / 3_600_000 - 1_000_000),
        decimal("auction.tax-percent", "Auction Tax (%)", "Auctions", 0, 100),
        money("auction.min-price", "Minimum Listing Price", "Auctions", 1),
        count("auction.listing-limit", "Listing Limit", "Auctions", 1, Integer.MAX_VALUE),
        count("auction.plus-listing-limit", "Plus Listing Limit", "Auctions", 1, Integer.MAX_VALUE),
        count("orders.duration-hours", "Order Duration (hours)", "Orders", 1, Long.MAX_VALUE / 3_600_000 - 1_000_000),
        count("orders.order-limit", "Order Limit", "Orders", 1, Integer.MAX_VALUE),
        count("orders.plus-order-limit", "Plus Order Limit", "Orders", 1, Integer.MAX_VALUE),
        count("teams.max-members", "Team Member Limit", "Teams", 1, Integer.MAX_VALUE),
        bool("teams.friendly-fire", "Friendly Fire", "Teams"),
        count("homes.limit", "Home Slots", "Players", 1, 5),
        count("homes.plus-limit", "Plus Home Slots", "Players", 1, 5),
        bool("settings.show-preference-only", "Show Unavailable Settings", "Players"),
        count("teleport-delay-seconds", "Teleport Countdown", "Teleports", 0, Integer.MAX_VALUE / 20),
        text("rtp.world", "RTP Overworld", "Teleports"),
        count("rtp.radius", "RTP Radius", "Teleports", 100, 29_000_000),
        integer("rtp.center-x", "RTP Center X", "Teleports", -29_000_000, 29_000_000),
        integer("rtp.center-z", "RTP Center Z", "Teleports", -29_000_000, 29_000_000),
        count("rtp.cooldown-seconds", "RTP Cooldown", "Teleports", 0, Long.MAX_VALUE / 1000),
        bool("rtp.nether", "Nether RTP", "Teleports"),
        bool("rtp.end", "End RTP", "Teleports"),
        text("afk.world", "AFK World", "AFK"),
        decimal("afk.x", "AFK X", "AFK", -30_000_000, 30_000_000),
        decimal("afk.y", "AFK Y", "AFK", -30_000_000, 30_000_000),
        decimal("afk.z", "AFK Z", "AFK", -30_000_000, 30_000_000),
        decimal("afk.yaw", "AFK Yaw", "AFK", -360, 360),
        decimal("afk.pitch", "AFK Pitch", "AFK", -90, 90),
        count("afk.radius", "AFK Radius", "AFK", 1, 30_000_000),
        count("afk.shards-per-minute", "Shards Per Minute", "AFK", 0, Long.MAX_VALUE),
        count("spawners.seconds-per-cycle", "Spawner Cycle (seconds)", "Spawners", 1, Long.MAX_VALUE / 20),
        count("spawners.mobs-per-cycle", "Mobs Per Cycle", "Spawners", 0, Integer.MAX_VALUE),
        count("spawners.capacity-per-spawner", "Storage Per Spawner", "Spawners", 1, Long.MAX_VALUE / Integer.MAX_VALUE),
        count("spawners.player-range", "Spawner Player Range", "Spawners", 1, 30_000_000),
        count("spawners.loot-rolls-per-tick", "Loot Rolls Per Tick", "Spawners", 1, Integer.MAX_VALUE),
        text("spawners.loot-profile", "Spawner Drop Profile", "Spawners", typed -> {
            String profile = typed.toLowerCase(java.util.Locale.ROOT);
            if (!List.of("bagel", "donut", "vanilla").contains(profile)) throw invalid("Use bagel, donut or vanilla.");
            return profile;
        }),
        bool("spawners.require-silk-touch", "Require Silk Touch", "Spawners"),
        bool("spawners.sneak-mines-stack", "Sneak Mines Whole Stack", "Spawners"),
        count("hoppers.items-per-transfer", "Hopper Speed", "Hoppers", 1, Integer.MAX_VALUE),
        count("amethyst.self-destruct-hours", "Amethyst Self Destruct (hours)", "Amethyst", 0, 8760),
        count("amethyst.shard-booster-hours", "Shard Booster Duration (hours)", "Amethyst", 1, 720),
        count("amethyst.shard-booster-multiplier", "Shard Booster Multiplier", "Amethyst", 1, 100),
        text("amethyst.sound", "Amethyst Tool Sound", "Amethyst", typed -> {
            String id = typed.toLowerCase(java.util.Locale.ROOT);
            if (!List.of("block_amethyst_block_resonate", "block_amethyst_block_break", "block_amethyst_block_chime",
                "block_amethyst_block_hit", "block_amethyst_cluster_place", "none").contains(id)) {
                throw invalid("Use block_amethyst_block_resonate, block_amethyst_block_break, block_amethyst_block_chime, block_amethyst_block_hit, block_amethyst_cluster_place or none.");
            }
            return id;
        }),
        count("crates.keyall-interval-minutes", "Key-All Interval (minutes)", "Crates", 0, 1440),
        text("crates.keyall-crate", "Key-All Crate Type", "Crates", typed -> {
            String id = typed.toLowerCase(java.util.Locale.ROOT);
            if (!List.of("common", "prime", "gold", "amethyst").contains(id)) throw invalid("Use common, prime, gold or amethyst.");
            return id;
        }),
        count("crates.keyall-amount", "Key-All Amount", "Crates", 1, 100),
        text("crates.warp-world", "Crates Warp World", "Crates"),
        decimal("crates.warp-x", "Crates Warp X", "Crates", -30_000_000, 30_000_000),
        decimal("crates.warp-y", "Crates Warp Y", "Crates", -30_000_000, 30_000_000),
        decimal("crates.warp-z", "Crates Warp Z", "Crates", -30_000_000, 30_000_000),
        decimal("crates.warp-yaw", "Crates Warp Yaw", "Crates", -360, 360),
        decimal("crates.warp-pitch", "Crates Warp Pitch", "Crates", -90, 90)
    );

    private ConfigOptions() {}

    public static Optional<Option> find(String path) {
        return ALL.stream().filter(o -> o.path().equalsIgnoreCase(path)).findFirst();
    }

    public static void validate(ConfigurationSection config) {
        for (Option option : ALL) {
            try { config.set(option.path(), option.parse(option.value(config))); }
            catch (IllegalArgumentException e) { throw invalid(option.path() + ": " + e.getMessage()); }
        }
    }

    private static Option text(String path, String label, String group) {
        return text(path, label, group, typed -> typed.equalsIgnoreCase("none") ? "" : typed);
    }

    private static Option text(String path, String label, String group, Function<String, Object> parse) {
        return new Option(path, label, group, parse, false);
    }

    private static Option bool(String path, String label, String group) {
        return new Option(path, label, group, typed -> switch (typed.toLowerCase(java.util.Locale.ROOT)) {
            case "true", "on" -> true;
            case "false", "off" -> false;
            default -> throw invalid("Use true or false.");
        }, true);
    }

    private static Option money(String path, String label, String group, long minimum) {
        return text(path, label, group, typed -> {
            long value = Money.parse(typed);
            if (value < minimum) throw invalid("Type an amount of at least " + BigDecimal.valueOf(minimum, 2) + ".");
            return BigDecimal.valueOf(value, 2).toPlainString();
        });
    }

    private static Option count(String path, String label, String group, long min, long max) {
        return text(path, label, group, typed -> {
            long value = Money.count(typed);
            if (value < min || value > max) throw invalid("Use a whole number from " + min + " to " + max + ".");
            return value;
        });
    }

    private static Option integer(String path, String label, String group, long min, long max) {
        return text(path, label, group, typed -> {
            long value = Money.count(typed.startsWith("-") ? typed.substring(1) : typed);
            if (value < 0) throw invalid("That number is invalid.");
            if (typed.startsWith("-")) value = -value;
            if (value < min || value > max) throw invalid("Use a whole number from " + min + " to " + max + ".");
            return value;
        });
    }

    private static Option decimal(String path, String label, String group, double min, double max) {
        return text(path, label, group, typed -> {
            BigDecimal value;
            try { value = new BigDecimal(typed); }
            catch (NumberFormatException e) { throw invalid("That number is invalid."); }
            double number = value.doubleValue();
            if (!Double.isFinite(number) || number < min || number > max) throw invalid("Use a number from " + min + " to " + max + ".");
            return number;
        });
    }

    private static Object color(String typed) {
        return Brand.Color.parse(typed).orElseThrow(() -> invalid("Use a color from /smp setup.")).id();
    }

    private static Object thresholds(String typed) {
        List<Long> values = new ArrayList<>();
        for (String part : typed.split("[,\\s]+")) {
            long number = Money.count(part);
            if (number <= 0 || number > Long.MAX_VALUE / 100 || (!values.isEmpty() && number <= values.getLast())) {
                throw invalid("Use increasing positive dollar thresholds, separated by commas.");
            }
            values.add(number);
        }
        if (values.isEmpty() || values.size() > 20) throw invalid("Use 1 to 20 thresholds.");
        return List.copyOf(values);
    }

    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
