package tools.archers.smpcore.admin;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;

/** Closing keeps auction items claimable; orders refund their unfilled escrow and retain deliveries. */
public final class MarketAdminMenu extends AdminMenu {
    private record Entry(long id, String owner, org.bukkit.inventory.ItemStack item) {}

    public MarketAdminMenu(Player admin, boolean orders, int requestedPage) {
        super(6, orders ? "Manage Orders" : "Manage Auctions");
        SMPCore plugin = SMPCore.get();
        List<Entry> entries = orders
            ? plugin.orders().open().stream().map(o -> new Entry(o.id(), plugin.accounts().name(o.owner()), plugin.orders().icon(o))).toList()
            : plugin.auctions().active().stream().map(l -> new Entry(l.id(), l.sellerName(), plugin.auctions().shown(l))).toList();
        int page = Buttons.page(requestedPage, entries.size());
        int start = page * Buttons.PAGE_SIZE;
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < entries.size(); i++) {
            Entry entry = entries.get(start + i);
            button(i, Icon.of(entry.item()).lore("ID: " + entry.id(), "Owner: " + entry.owner(), "Click to close safely").build(), e ->
                new ConfirmMenu("Close " + (orders ? "Order" : "Listing"), entry.item(), "Click to keep it open", "Return items and unused funds")
                    .onConfirm(p -> {
                        run(p, orders ? "order" : "auction", "close", String.valueOf(entry.id()));
                        new MarketAdminMenu(p, orders, page).open(p);
                    }).back(p -> new MarketAdminMenu(p, orders, page).open(p)).open(admin));
        }
        button(45, page == 0 ? Buttons.back() : Buttons.previous(), e -> {
            if (page == 0) new SetupMenu(admin).open(admin);
            else new MarketAdminMenu(admin, orders, page - 1).open(admin);
        });
        button(49, Icon.of(Material.CHEST).name(orders ? "Auctions" : "Orders").lore("Click to switch").build(), e -> new MarketAdminMenu(admin, !orders, 0).open(admin));
        if (start + Buttons.PAGE_SIZE < entries.size()) button(53, Buttons.next(), e -> new MarketAdminMenu(admin, orders, page + 1).open(admin));
    }
}
