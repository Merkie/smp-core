package tools.archers.smpcore.stats;

import java.util.List;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** One player leaderboard: 45 heads a page, your own place at the bottom. Click a head for that player's stats. */
public final class LeaderboardMenu extends Menu {
    public LeaderboardMenu(Player player, Board board, int page) {
        super(6, title(board, page));
        Stats stats = SMPCore.get().stats();
        List<Stats.Rank> ranks = stats.page(board, page, Buttons.PAGE_SIZE);
        for (int i = 0; i < ranks.size(); i++) {
            Stats.Rank rank = ranks.get(i);
            long place = (long) page * Buttons.PAGE_SIZE + i + 1;
            button(i, Icon.of(LeaderboardsMenu.head(rank.uuid(), rank.name()))
                .lore(Text.of(board.label + ": " + board.format(rank.value()) + " (#" + place + ")", Text.WHITE)).build(),
                e -> new StatsMenu(player, rank.uuid(), p -> new LeaderboardMenu(p, board, page).open(p)).open(player));
        }
        if (page == 0) button(45, Buttons.back(), e -> new LeaderboardsMenu(player).open(player));
        else button(45, Buttons.previous(), e -> new LeaderboardMenu(player, board, page - 1).open(player));
        set(48, Icon.of(LeaderboardsMenu.head(player.getUniqueId(), player.getName())).name(Text.smallCaps(player.getName()))
            .lore(Text.of(board.label + ": " + board.format(stats.value(board, player.getUniqueId())) + " (#" + stats.rank(board, player.getUniqueId()) + ")", Text.WHITE)).build());
        button(49, Buttons.refresh(board.icon, "Most " + board.label), e -> new LeaderboardMenu(player, board, page).open(player));
        button(50, Buttons.search(), e -> {
            SMPCore.get().prompt().ask(player, "Search", text -> SMPCore.get().accounts().find(text).ifPresentOrElse(
                account -> new StatsMenu(player, account.uuid(), p -> new LeaderboardMenu(p, board, page).open(p)).open(player),
                () -> {
                    player.sendMessage(Text.error("This user does not exist."));
                    new LeaderboardMenu(player, board, page).open(player);
                }),
                () -> new LeaderboardMenu(player, board, page).open(player));
        });
        if ((long) (page + 1) * Buttons.PAGE_SIZE < stats.count()) button(53, Buttons.next(), e -> new LeaderboardMenu(player, board, page + 1).open(player));
    }

    private static String title(Board board, int page) {
        SMPCore.get().stats().saveAll(false);
        return Text.smallCaps("Most " + board.label) + " (Page " + (page + 1) + "/" + Buttons.pages((int) SMPCore.get().stats().count()) + ")";
    }
}
