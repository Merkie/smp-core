package tools.archers.smpcore.stats;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.settings.Setting;
import tools.archers.smpcore.teams.Team;
import tools.archers.smpcore.teams.Teams;

/** The sidebar, titled with the server name: money, kills, deaths, playtime and team, for players with the Scoreboard setting on. */
public final class Sidebar {
    private final Map<UUID, Scoreboard> boards = new ConcurrentHashMap<>();

    public void update(Player player) {
        boolean wanted = SMPCore.get().getConfig().getBoolean("sidebar.enabled") && SMPCore.get().settings().on(player, Setting.SCOREBOARD);
        Scoreboard board = boards.get(player.getUniqueId());
        if (!wanted) {
            if (board != null && player.getScoreboard() == board) player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            boards.remove(player.getUniqueId());
            return;
        }
        if (board == null) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective objective = board.registerNewObjective("smpcore", Criteria.DUMMY, Component.empty());
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            objective.numberFormat(NumberFormat.blank());
            boards.put(player.getUniqueId(), board);
        }
        if (player.getScoreboard() != board) player.setScoreboard(board);
        Objective objective = board.getObjective("smpcore");
        objective.displayName(SMPCore.get().brand().title().decorate(TextDecoration.BOLD));
        Stats.PlayerStats stats = SMPCore.get().stats().of(player.getUniqueId()).orElse(null);
        if (stats == null) return;
        Team team = SMPCore.get().teams().teamOf(player.getUniqueId());
        List<Component> lines = List.of(
            Component.empty(),
            Text.of("$ ", Text.MONEY, "Money ", Text.WHITE, Money.number(SMPCore.get().accounts().balance(player.getUniqueId()) / 100), Text.MONEY),
            Text.of("⚔ ", Text.RED, "Kills ", Text.WHITE, Money.number(stats.kills()), Text.accent()),
            Text.of("☠ ", Text.NAME, "Deaths ", Text.WHITE, Money.number(stats.deaths()), Text.accent()),
            Text.of("⌚ ", Text.accent(), "Playtime ", Text.WHITE, Text.duration(Duration.ofSeconds(stats.playtime())), Text.accent()),
            Text.of("⚑ ", Text.GRAY, "Team ", Text.WHITE, team == null ? "None" : Teams.display(team), Text.accent()),
            Component.empty(),
            Text.of(SMPCore.get().getConfig().getString("sidebar.footer", ""), Text.GRAY));
        for (int i = 0; i < lines.size(); i++) {
            var score = objective.getScore("line" + i);
            score.setScore(lines.size() - i);
            score.customName(lines.get(i));
        }
    }

    public void remove(Player player) {
        boards.remove(player.getUniqueId());
    }
}
