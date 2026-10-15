package tools.archers.smpcore.teams;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.stats.LeaderboardsMenu;

/** Teams ranked by the sum of their members' totals. The hopper picks which total. */
public final class TeamLeaderboardMenu extends Menu {
    static final List<String> STATS = List.of("Kills", "Money", "Deaths", "Mobs Killed", "Blocks Placed", "Blocks Broken", "Playtime");
    static final List<Material> ICONS = List.of(Material.GOLDEN_AXE, Material.EMERALD, Material.SKELETON_SKULL, Material.ZOMBIE_HEAD,
        Material.STONE, Material.COBBLESTONE, Material.CLOCK);

    public TeamLeaderboardMenu(Player player, int stat, int page) {
        this(player, stat, page, ranked(stat));
    }

    private TeamLeaderboardMenu(Player player, int stat, int page, List<Map.Entry<Team, Teams.Totals>> ranked) {
        super(6, Text.smallCaps("Team " + STATS.get(stat)) + " (Page " + (page + 1) + "/" + Buttons.pages(ranked.size()) + ")");
        Teams teams = SMPCore.get().teams();
        int start = page * Buttons.PAGE_SIZE;
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < ranked.size(); i++) {
            Team team = ranked.get(start + i).getKey();
            long value = ranked.get(start + i).getValue().get(stat);
            button(i, Icon.of(Material.WHITE_BANNER).name(Text.smallCaps(team.name())).lore(
                Text.of(STATS.get(stat) + ": " + format(stat, value) + " (#" + (start + i + 1) + ")", Text.WHITE),
                Text.of("Owner: " + SMPCore.get().accounts().name(team.owner()), Text.WHITE),
                Text.of("Members: " + team.size() + "/" + teams.maxMembers(), Text.WHITE)).build(),
                e -> new TeamMenu(player, team, p -> new TeamLeaderboardMenu(p, stat, page).open(p)).open(player));
        }
        if (page == 0) button(45, Buttons.back(), e -> new LeaderboardsMenu(player).open(player));
        else button(45, Buttons.previous(), e -> new TeamLeaderboardMenu(player, stat, page - 1, ranked).open(player));
        button(46, Buttons.options(Material.HOPPER, "Sort", STATS, stat), e -> new TeamLeaderboardMenu(player, Buttons.cycle(e, stat, STATS.size()), 0).open(player));
        button(49, Buttons.refresh(Material.EMERALD, "Team " + STATS.get(stat)), e -> new TeamLeaderboardMenu(player, stat, page).open(player));
        button(50, Buttons.search(), e -> {
            SMPCore.get().prompt().ask(player, "Search", text -> teams.named(text).ifPresentOrElse(
                team -> new TeamMenu(player, team, p -> new TeamLeaderboardMenu(p, stat, page).open(p)).open(player), () -> {
                    player.sendMessage(Text.error("That team doesn't exist."));
                    new TeamLeaderboardMenu(player, stat, page).open(player);
                }),
                () -> new TeamLeaderboardMenu(player, stat, page).open(player));
        });
        if (start + Buttons.PAGE_SIZE < ranked.size()) button(53, Buttons.next(), e -> new TeamLeaderboardMenu(player, stat, page + 1, ranked).open(player));
    }

    static List<Map.Entry<Team, Teams.Totals>> ranked(int stat) {
        SMPCore.get().stats().saveAll(false);
        return ranked(stat, SMPCore.get().teams().totals());
    }

    static List<Map.Entry<Team, Teams.Totals>> ranked(int stat, Map<Long, Teams.Totals> totals) {
        return SMPCore.get().teams().all().stream().map(team -> Map.entry(team, totals.get(team.id())))
            .sorted(Comparator.comparingLong((Map.Entry<Team, Teams.Totals> e) -> e.getValue().get(stat)).reversed()
                .thenComparing(e -> e.getKey().name(), String.CASE_INSENSITIVE_ORDER))
            .toList();
    }

    static String format(int stat, long value) {
        return switch (stat) {
            case 1 -> Money.number(value / 100);
            case 6 -> Text.duration(Duration.ofSeconds(value));
            default -> Money.number(value);
        };
    }
}
