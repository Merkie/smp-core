package tools.archers.smpcore.admin;

/**
 * smpcore.admin and the parts it is made of, which plugin.yml lists as its children. A role that should only look after money or keys
 * gets that part; everything else in /smp takes the whole.
 */
public final class Access {
    public static final String ALL = "smpcore.admin";
    public static final String MONEY = ALL + ".money", SHARDS = ALL + ".shards", KEYS = ALL + ".keys", PLUS = ALL + ".plus", ITEMS = ALL + ".items",
        HOMES = ALL + ".homes", TEAMS = ALL + ".teams", MARKET = ALL + ".market";

    private Access() {}

    /** What a /smp subcommand takes. */
    static String of(String subcommand) {
        return switch (subcommand) {
            case "shards" -> SHARDS;
            case "keys" -> KEYS;
            case "plus" -> PLUS;
            case "spawner", "amethyst", "cupid" -> ITEMS;
            case "home" -> HOMES;
            case "team" -> TEAMS;
            case "auction", "order" -> MARKET;
            default -> ALL;
        };
    }
}
