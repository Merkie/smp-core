package tools.archers.smpcore.teams;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.stats.LeaderboardsMenu;
import tools.archers.smpcore.stats.StatsMenu;

/** A team's banner, its totals with their ranks, and its members. */
public final class TeamMenu extends Menu {
    private static final int FIRST_MEMBER = 18, LAST_MEMBER = 44;

    public TeamMenu(Player player, Team team) {
        this(player, team, p -> new TeamManageMenu(p).open(p));
    }

    public TeamMenu(Player player, Team team, Consumer<Player> back) {
        this(player, team, 0, back);
    }

    private TeamMenu(Player player, Team team, int requestedPage, Consumer<Player> back) {
        super(6, Text.smallCaps(team.name()));
        Teams teams = SMPCore.get().teams();
        set(4, Icon.of(Material.WHITE_BANNER).name(Text.of(Teams.display(team), Text.accent())).lore(
            "Owner: " + SMPCore.get().accounts().name(team.owner()),
            "Created: " + Text.date(team.created()),
            "Members: " + team.size() + "/" + teams.maxMembers()).build());
        SMPCore.get().stats().saveAll(false);
        Map<Long, Teams.Totals> totals = teams.totals();
        for (int stat = 0; stat < TeamLeaderboardMenu.STATS.size(); stat++) {
            List<Map.Entry<Team, Teams.Totals>> ranked = TeamLeaderboardMenu.ranked(stat, totals);
            int place = 1;
            while (place <= ranked.size() && ranked.get(place - 1).getKey().id() != team.id()) place++;
            long value = totals.getOrDefault(team.id(), new Teams.Totals(0, 0, 0, 0, 0, 0, 0)).get(stat);
            String label = TeamLeaderboardMenu.STATS.get(stat);
            set(9 + stat, Icon.of(TeamLeaderboardMenu.ICONS.get(stat)).name(label)
                .lore(label + ": " + TeamLeaderboardMenu.format(stat, value) + " (#" + place + ")").build());
        }
        int perPage = LAST_MEMBER - FIRST_MEMBER + 1;
        List<Map.Entry<UUID, Long>> roster = team.roster();
        int page = Math.max(0, Math.min(requestedPage, Math.max(0, (roster.size() - 1) / perPage)));
        int slot = FIRST_MEMBER;
        for (Map.Entry<UUID, Long> member : roster.subList(Math.min(page * perPage, roster.size()), Math.min((page + 1) * perPage, roster.size()))) {
            UUID uuid = member.getKey();
            String name = SMPCore.get().accounts().name(uuid);
            button(slot++, Icon.of(LeaderboardsMenu.head(uuid, name)).name(Text.of((uuid.equals(team.owner()) ? "[Leader] " : "") + name, Text.WHITE))
                .lore("Joined: " + Text.date(member.getValue())).build(), e -> new StatsMenu(player, uuid, p -> new TeamMenu(p, team, page, back).open(p)).open(player));
        }
        for (; slot <= LAST_MEMBER && slot - FIRST_MEMBER < teams.maxMembers(); slot++) {
            set(slot, Icon.of(Material.GRAY_STAINED_GLASS_PANE).name(Text.of(Text.smallCaps("Open Slot"), Text.WHITE)).build());
        }
        button(45, Buttons.back(), e -> back.accept(player));
        if (page > 0) button(46, Buttons.previous(), e -> new TeamMenu(player, team, page - 1, back).open(player));
        if ((page + 1) * perPage < roster.size()) button(53, Buttons.next(), e -> new TeamMenu(player, team, page + 1, back).open(player));
        if (team.has(player.getUniqueId())) button(49, Icon.of(Material.COMPARATOR).name("Team Settings").lore("Click to manage your team").build(), e -> new TeamManageMenu(player).open(player));
    }
}
