package tools.archers.smpcore.stats;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.teams.TeamLeaderboardMenu;

/** /leaderboard: the team leaderboards and one button per player leaderboard. */
public final class LeaderboardsMenu extends Menu {
    public LeaderboardsMenu(Player player) {
        super(3, Text.smallCaps("Leaderboards"));
        button(9, Icon.of(Material.GOLDEN_AXE).name("Team Leaderboards").lore("Click to view the team leaderboards").build(),
            e -> new TeamLeaderboardMenu(player, 1, 0).open(player));
        for (Board board : Board.values()) {
            button(10 + board.ordinal(), Icon.of(board.icon).name(board.label + " Leaderboard")
                .lore("Click to view the " + board.label.toLowerCase() + " leaderboard").build(),
                e -> new LeaderboardMenu(player, board, 0).open(player));
        }
    }

    /** A player's head named after them. */
    public static ItemStack head(UUID uuid, String name) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        // Offline-mode UUIDs have no Mojang skin. Looking them up on each redraw floods the profile service.
        if (Bukkit.getOnlineMode()) head.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(Bukkit.createProfile(uuid, name)));
        return Icon.of(head).name(Text.of(name, Text.WHITE)).build();
    }
}
