package tools.archers.smpcore.stats;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.settings.Setting;

/**
 * BagelSMP's sidebar, for players with the Scoreboard setting on: the server name in a gradient,
 * then money, shards, kills, deaths and playtime, each with its own icon color, and the server's
 * own text (its address, by default) with the player's ping at the bottom.
 */
public final class Sidebar {
    /** BagelSMP's sidebar has a slightly different purple from its chat and menus. */
    private static final TextColor SHARDS = TextColor.color(0xA503FC);
    static final TextColor KILLS = TextColor.color(0xFF0000);
    static final TextColor DEATHS = TextColor.color(0xFC7703);
    static final TextColor KEYALL = TextColor.color(0x00A6FF);
    static final TextColor PLAYTIME = TextColor.color(0xFFDD00);
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();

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
        objective.displayName(title());
        Stats.PlayerStats stats = SMPCore.get().stats().of(player.getUniqueId()).orElse(null);
        if (stats == null) return;
        // BagelSMP's lines: a colored icon, the label in white, the value in the icon's color
        java.util.ArrayList<Component> lines = new java.util.ArrayList<>(List.of(
            Component.empty(),
            money(SMPCore.get().accounts().balance(player.getUniqueId())),
            shards(SMPCore.get().shards().balance(player.getUniqueId())),
            line("🗡", KILLS, "Kills", Money.number(stats.kills())),
            line("☠", DEATHS, "Deaths", Money.number(stats.deaths()))));
        Duration untilKeyAll = SMPCore.get().crates().timeUntilKeyAll();
        if (untilKeyAll != null) lines.add(line("⌛", KEYALL, "Keyall", formatKeyAll(untilKeyAll)));
        lines.add(line("⌚", PLAYTIME, "Playtime", Text.duration(Duration.ofSeconds(stats.playtime()))));
        // Only for a + rank that ends, such as one for a day
        SMPCore.get().plus().left(player).ifPresent(left -> lines.add(Text.of("✦ ", Text.NAME).append(SMPCore.get().brand().plus()).append(Text.of(" " + Text.duration(left), Text.NAME))));
        lines.add(Text.of(" ".repeat(24), Text.WHITE)); // sets the sidebar's width, as on BagelSMP
        lines.add(footer().append(Text.of(" (", Text.GRAY, player.getPing() + "ms", Text.NAME, ")", Text.GRAY)));
        for (int i = 0; i < lines.size(); i++) {
            var score = objective.getScore("line" + i);
            score.setScore(lines.size() - i);
            score.customName(lines.get(i));
        }
        for (int i = lines.size(); i < 12; i++) board.resetScores("line" + i);
    }

    /** sidebar.title in MiniMessage format, or the server's name when it's empty. */
    private static Component title() {
        String text = SMPCore.get().getConfig().getString("sidebar.title", "");
        return text.isBlank() ? SMPCore.get().brand().sidebarTitle() : MiniMessage.miniMessage().deserialize(text);
    }

    /**
     * sidebar.footer, the bottom line before the ping: gray unless it has & color codes ("&b", "&l",
     * "&#FF8800"). "Ping" when it's empty.
     */
    public static Component footer() {
        String text = SMPCore.get().getConfig().getString("sidebar.footer", "");
        return Component.text("", Text.GRAY).append(text.isBlank() ? Component.text("Ping") : LEGACY.deserialize(text));
    }

    /** "$ Money 100K", with only the $ in bold. */
    static Component money(long cents) {
        return Component.empty().append(Component.text("$ ", Text.MONEY, TextDecoration.BOLD))
            .append(Text.of("Money ", Text.WHITE, Money.number(cents / 100), Text.MONEY));
    }

    static Component shards(long amount) {
        Names names = Names.get();
        TextColor color = names.shardColor().equals(Names.DEFAULT.shardColor()) ? SHARDS : names.shardColor();
        return line("★", color, names.shards(), Money.number(amount));
    }

    static Component line(String icon, TextColor color, String label, String value) {
        return Text.of(icon + " ", color, label + " ", Text.WHITE, value, color);
    }

    private static String formatKeyAll(Duration d) {
        long secs = Math.max(0, d.toSeconds());
        long mins = secs / 60;
        long rem = secs % 60;
        return mins + "m " + rem + "s";
    }

    public void remove(Player player) {
        boards.remove(player.getUniqueId());
    }
}
