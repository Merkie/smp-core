package tools.archers.smpcore.combat;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.stats.LeaderboardsMenu;
import tools.archers.smpcore.stats.StatsMenu;

/** /bounty: 45 heads a page, the highest bounty first, and your own at the bottom. Click a head for that player's stats. */
public final class BountyMenu extends Menu {
    public BountyMenu(Player player, int page) {
        this(player, SMPCore.get().bounties().all(), page);
    }

    private BountyMenu(Player player, List<Bounties.Bounty> all, int requestedPage) {
        super(6, Text.smallCaps("Bounties") + " (Page " + (Buttons.page(requestedPage, all.size()) + 1) + "/" + Buttons.pages(all.size()) + ")");
        int page = Buttons.page(requestedPage, all.size());
        int start = page * Buttons.PAGE_SIZE;
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < all.size(); i++) {
            Bounties.Bounty bounty = all.get(start + i);
            button(i, Icon.of(LeaderboardsMenu.head(bounty.uuid(), bounty.name()))
                .lore(Text.of("Bounty: ", Text.WHITE, Money.brief(bounty.amount()), Text.MONEY)).build(),
                e -> new StatsMenu(player, bounty.uuid(), p -> new BountyMenu(p, page).open(p)).open(player));
        }
        if (page > 0) button(45, Buttons.previous(), e -> new BountyMenu(player, page - 1).open(player));
        long own = SMPCore.get().bounties().amount(player.getUniqueId());
        set(48, Icon.of(LeaderboardsMenu.head(player.getUniqueId(), player.getName())).name(Text.smallCaps(player.getName()))
            .lore(own == 0 ? Text.of("No bounty", Text.WHITE) : Text.of("Bounty: ", Text.WHITE, Money.brief(own), Text.MONEY)).build());
        button(49, Icon.of(Material.GOLDEN_SWORD).name("Bounties").lore("Click to refresh", "Put a bounty on a player:", "/bounty add (player) (amount)").build(),
            e -> new BountyMenu(player, page).open(player));
        if (start + Buttons.PAGE_SIZE < all.size()) button(53, Buttons.next(), e -> new BountyMenu(player, page + 1).open(player));
    }
}
