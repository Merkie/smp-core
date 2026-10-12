package tools.archers.smpcore.stats;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import org.bukkit.Material;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Text;

/** The player leaderboards, in BagelSMP's menu order. */
public enum Board {
    MONEY("Money", Material.EMERALD, "balance"),
    DEATHS("Deaths", Material.SKELETON_SKULL, "deaths"),
    PLAYTIME("Playtime", Material.CLOCK, "playtime"),
    BLOCKS_PLACED("Blocks Placed", Material.STONE, "blocks_placed"),
    BLOCKS_BROKEN("Blocks Broken", Material.COBBLESTONE, "blocks_broken"),
    MOBS_KILLED("Mobs Killed", Material.ZOMBIE_HEAD, "mobs_killed"),
    KILLS("Kills", Material.DIAMOND_SWORD, "kills");

    public final String label;
    public final Material icon;
    final String column;

    Board(String label, Material icon, String column) {
        this.label = label;
        this.icon = icon;
        this.column = column;
    }

    /** "1.6B" for money (stored in cents), "46d 3h" for playtime (seconds), "3.3K" for counts. */
    public String format(long value) {
        return switch (this) {
            case MONEY -> Money.number(value / 100);
            case PLAYTIME -> Text.duration(Duration.ofSeconds(value));
            default -> Money.number(value);
        };
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Board> parse(String text) {
        String id = text.toLowerCase(Locale.ROOT);
        for (Board board : values()) if (board.id().equals(id)) return Optional.of(board);
        return Optional.empty();
    }
}
