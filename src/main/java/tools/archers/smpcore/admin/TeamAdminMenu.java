package tools.archers.smpcore.admin;

import java.util.Comparator;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.teams.Team;

public final class TeamAdminMenu extends AdminMenu {
    public TeamAdminMenu(Player admin, int requestedPage) {
        this(admin, requestedPage, SMPCore.get().teams().all().stream().sorted(Comparator.comparing(Team::name, String.CASE_INSENSITIVE_ORDER)).toList());
    }

    private TeamAdminMenu(Player admin, int requestedPage, List<Team> teams) {
        super(6, "Manage Teams");
        int page = Buttons.page(requestedPage, teams.size());
        int start = page * Buttons.PAGE_SIZE;
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < teams.size(); i++) {
            Team team = teams.get(start + i);
            button(i, Icon.of(Material.WHITE_BANNER).name(team.name()).lore("Members: " + team.size()).lore("Click to manage").build(), e -> new Controls(admin, team).open(admin));
        }
        button(45, page == 0 ? Buttons.back() : Buttons.previous(), e -> {
            if (page == 0) new SetupMenu(admin).open(admin);
            else new TeamAdminMenu(admin, page - 1).open(admin);
        });
        if (start + Buttons.PAGE_SIZE < teams.size()) button(53, Buttons.next(), e -> new TeamAdminMenu(admin, page + 1).open(admin));
    }

    private static final class Controls extends AdminMenu {
        Controls(Player admin, Team team) {
            super(3, team.name() + " Controls");
            button(10, Icon.of(Material.WHITE_BANNER).name("Team Info").lore("Click to see members and stats").build(), e -> new tools.archers.smpcore.teams.TeamMenu(admin, team, p -> new Controls(p, team).open(p)).open(admin));
            button(12, Icon.of(Material.RED_DYE).name("Kick Member").lore("Click to enter a member name").build(), e -> ask(admin, team, "kick"));
            button(14, Icon.of(Material.GOLDEN_HELMET).name("Transfer Leadership").lore("Click to enter a member name").build(), e -> ask(admin, team, "transfer"));
            button(16, Icon.of(Material.WHITE_BED).name("Delete Team Home").lore("Click to remove the shared home").build(), e -> confirm(admin, team, "delhome", null));
            button(22, Icon.of(Material.TNT).name("Disband Team").lore("Click to remove the team").build(), e -> confirm(admin, team, "disband", null));
            button(18, Buttons.back(), e -> new TeamAdminMenu(admin, 0).open(admin));
        }

        private static void ask(Player admin, Team team, String action) {
            SMPCore.get().prompt().ask(admin, "Member", typed -> confirm(admin, team, action, typed), () -> new Controls(admin, team).open(admin));
        }

        private static void confirm(Player admin, Team team, String action, String member) {
            new ConfirmMenu("Confirm Team Change", Icon.of(Material.WHITE_BANNER).name(team.name()).build(), "Click to return", "Click to confirm")
                .onConfirm(p -> {
                    if (member == null) run(p, "team", action, team.name());
                    else run(p, "team", action, team.name(), member);
                    new TeamAdminMenu(p, 0).open(p);
                }).back(p -> new Controls(p, team).open(p)).open(admin);
        }
    }
}
