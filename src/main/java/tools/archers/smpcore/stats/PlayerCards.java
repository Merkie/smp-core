package tools.archers.smpcore.stats;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;

/**
 * The card shown when hovering over someone's chat message, as on BagelSMP: their money, kills,
 * playtime, deaths and shards, and "Click to teleport". Built on the server thread every few
 * seconds and on join, so chat (which runs off it) only reads this map.
 */
public final class PlayerCards {
    private static final TextColor NAME_GRAY = TextColor.color(0xB5B4B9);
    private static final TextColor RULE = TextColor.color(0xBEC3CB);

    private final Map<UUID, Component> cards = new ConcurrentHashMap<>();

    public void update(Player player) {
        Stats.PlayerStats stats = SMPCore.get().stats().of(player.getUniqueId()).orElse(null);
        if (stats == null) return;
        Component rule = Component.text("----------", RULE, TextDecoration.STRIKETHROUGH);
        Component newline = Component.newline();
        long bounty = SMPCore.get().bounties().amount(player.getUniqueId());
        cards.put(player.getUniqueId(), Component.empty()
            .append(Component.text(player.getName(), NAME_GRAY)).append(newline)
            .append(rule).append(newline)
            .append(Sidebar.money(SMPCore.get().accounts().balance(player.getUniqueId()))).append(newline)
            .append(Sidebar.line("🗡", Sidebar.KILLS, "Kills", Money.number(stats.kills()))).append(newline)
            .append(Sidebar.line("⌚", Sidebar.PLAYTIME, "Playtime", Text.duration(Duration.ofSeconds(stats.playtime())))).append(newline)
            .append(Sidebar.line("☠", Sidebar.DEATHS, "Deaths", Money.number(stats.deaths()))).append(newline)
            .append(Sidebar.shards(SMPCore.get().shards().balance(player.getUniqueId()))).append(newline)
            .append(bounty == 0 ? Component.empty() : Sidebar.line("⚔", Sidebar.KILLS, "Bounty", Money.brief(bounty)).append(newline))
            .append(rule).append(newline)
            .append(Component.text(Text.smallCaps("Click to teleport"), Text.GRAY)));
    }

    /** The player's card, or just their name before the first update. */
    public Component of(Player player) {
        return cards.getOrDefault(player.getUniqueId(), Component.text(player.getName(), NAME_GRAY));
    }

    public void remove(UUID uuid) {
        cards.remove(uuid);
    }
}
