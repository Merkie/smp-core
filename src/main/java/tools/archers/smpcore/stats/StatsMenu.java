package tools.archers.smpcore.stats;

import java.time.Duration;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.Online;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.teams.Team;
import tools.archers.smpcore.teams.Teams;

/** "<Name> Stats": one player's totals. */
public final class StatsMenu extends Menu {
    public StatsMenu(Player viewer, UUID uuid) {
        this(viewer, uuid, p -> new LeaderboardsMenu(p).open(p));
    }

    public StatsMenu(Player viewer, UUID uuid, Consumer<Player> back) {
        this(viewer, SMPCore.get().stats().of(uuid).orElseThrow(), back);
    }

    private StatsMenu(Player viewer, Stats.PlayerStats stats, Consumer<Player> back) {
        super(4, Text.smallCaps(stats.name() + " Stats"));
        long now = System.currentTimeMillis();
        stat(10, Material.EMERALD, "Money", Money.number(stats.balance() / 100));
        stat(11, Material.DIAMOND_SWORD, "Kills", Money.number(stats.kills()));
        stat(12, Material.SKELETON_SKULL, "Deaths", Money.number(stats.deaths()));
        stat(13, Material.CLOCK, "Playtime", Text.duration(Duration.ofSeconds(stats.playtime())));
        stat(14, Material.STONE, "Blocks Placed", Money.number(stats.placed()));
        stat(15, Material.COBBLESTONE, "Blocks Broken", Money.number(stats.broken()));
        stat(16, Material.ZOMBIE_HEAD, "Mobs Killed", Money.number(stats.mobs()));
        stat(19, Material.GOLD_NUGGET, "Money Spent on Market", Money.number(stats.spent() / 100));
        stat(20, Material.IRON_NUGGET, "Money Made on /sell", Money.number(stats.sold() / 100));
        stat(21, Material.NAME_TAG, "First Join", Text.duration(Duration.ofMillis(now - stats.firstJoin())) + " ago");
        stat(22, Material.SPYGLASS, "Last Online", Online.find(viewer, stats.uuid()) != null ? "Online now"
            : Text.duration(Duration.ofMillis(now - stats.lastSeen())) + " ago");
        Team team = SMPCore.get().teams().teamOf(stats.uuid());
        stat(23, Material.WHITE_BANNER, "Team", team == null ? "None" : Teams.display(team));
        button(27, Buttons.back(), e -> back.accept(viewer));
    }

    private void stat(int slot, Material icon, String label, String value) {
        set(slot, Icon.of(icon).name(label).lore(Text.of(value, Text.WHITE)).build());
    }
}
