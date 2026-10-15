package tools.archers.smpcore.teams;

import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.settings.Setting;

/** Team actions use the same membership and leader checks as commands. Text is entered on signs. */
public final class TeamManageMenu extends Menu {
    public TeamManageMenu(Player player) {
        super(4, Text.smallCaps("Team Settings"));
        Teams teams = SMPCore.get().teams();
        Team team = teams.teamOf(player.getUniqueId());
        if (team == null) {
            button(13, Icon.of(Material.WHITE_BANNER).name("Create Team").lore("Click to choose a team name").build(), e -> ask(player, "Team Name", typed -> {
                teams.create(player, typed);
                new TeamManageMenu(player).open(player);
            }));
            return;
        }
        boolean leader = team.owner().equals(player.getUniqueId());
        button(10, Icon.of(Material.WHITE_BED).name("Team Home").lore("Click to teleport").build(), e -> {
            close(player);
            teams.homes().teleport(player);
        });
        if (leader) {
            button(11, Icon.of(Material.COMPASS).name("Set Team Home").lore("Use your current location").build(), e -> act(player, p -> teams.homes().set(p)));
            button(12, Icon.of(Material.BARRIER).name("Delete Team Home").lore("Click to remove the shared home").build(), e -> confirm(player, "Delete Team Home", p -> teams.homes().delete(p)));
            button(14, Icon.of(Material.PLAYER_HEAD).name("Invite Player").lore("Click to enter a player name").build(), e -> ask(player, "Player", typed -> {
                teams.invite(player, typed);
                new TeamManageMenu(player).open(player);
            }));
            button(15, Icon.of(Material.RED_DYE).name("Kick Member").lore("Click to enter a member name").build(), e -> ask(player, "Member", typed -> confirm(player, "Kick " + typed, p -> teams.kick(p, typed))));
            button(16, Icon.of(Material.GOLDEN_HELMET).name("Transfer Leadership").lore("Click to enter a member name").build(), e -> ask(player, "Member", typed -> confirm(player, "Transfer Leadership", p -> teams.transfer(p, typed))));
            button(22, Icon.of(Material.TNT).name("Disband Team").lore("Remove everyone from the team").build(), e -> confirm(player, "Disband Team", teams::disband));
        } else {
            button(22, Icon.of(Material.OAK_DOOR).name("Leave Team").lore("Click to leave your team").build(), e -> confirm(player, "Leave Team", teams::leave));
        }
        button(20, Icon.of(Material.BELL).name("Team Chat").lore("Click to toggle team chat").build(), e -> {
            if (teams.teamOf(player.getUniqueId()) == null) return;
            var settings = SMPCore.get().settings();
            settings.set(player.getUniqueId(), Setting.TEAM_CHAT, !settings.on(player, Setting.TEAM_CHAT));
            new TeamManageMenu(player).open(player);
        });
        button(27, Buttons.back(), e -> {
            Team now = teams.teamOf(player.getUniqueId());
            if (now != null) new TeamMenu(player, now).open(player);
            else close(player);
        });
    }

    private static void ask(Player player, String label, Consumer<String> action) {
        SMPCore.get().prompt().ask(player, label, typed -> {
            try { action.accept(typed); }
            catch (IllegalArgumentException e) {
                player.sendMessage(Text.error(e.getMessage()));
                new TeamManageMenu(player).open(player);
            }
            // An action may open a confirmation; don't replace it with the team menu.
        }, () -> new TeamManageMenu(player).open(player));
    }

    private static void act(Player player, Consumer<Player> action) {
        try { action.accept(player); }
        catch (IllegalArgumentException e) { player.sendMessage(Text.error(e.getMessage())); }
        new TeamManageMenu(player).open(player);
    }

    private static void confirm(Player player, String title, Consumer<Player> action) {
        new ConfirmMenu(title, Icon.of(Material.WHITE_BANNER).name(title).build(), "Click to return", "Click to confirm")
            .onConfirm(p -> act(p, action)).back(p -> new TeamManageMenu(p).open(p)).open(player);
    }
}
