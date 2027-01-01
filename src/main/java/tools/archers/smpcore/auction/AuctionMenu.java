package tools.archers.smpcore.auction;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.catalog.Group;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.settings.Setting;

/** /ah: active listings, 45 a page, with filter, sort, refresh, search and "Your Items". */
public final class AuctionMenu extends Menu {
    static final List<String> SORTS = List.of("Recently Listed", "Oldest First", "Most Expensive", "Cheapest First");

    public record View(int page, int sort, Group group, String search) {
        View with(int page) {
            return new View(page, sort, group, search);
        }
    }

    private static final Map<UUID, View> VIEWS = new ConcurrentHashMap<>();

    /** Opens /ah with this search, or with none if it's blank, on the first page. null: where the player last left it, for coming back from another menu. */
    public static void open(Player player, String search) {
        View view = VIEWS.getOrDefault(player.getUniqueId(), new View(0, 3, Group.ALL, null));
        if (search != null) view = new View(0, view.sort(), view.group(), search.isBlank() ? null : search);
        new AuctionMenu(player, view).open(player);
    }

    private AuctionMenu(Player player, View view) {
        this(player, view, listings(view));
    }

    private AuctionMenu(Player player, View view, List<AuctionHouse.Listing> listings) {
        this(player, listings, view.with(Buttons.page(view.page(), listings.size())));
    }

    private AuctionMenu(Player player, List<AuctionHouse.Listing> listings, View view) {
        super(6, Text.smallCaps("Auction") + " (Page " + (view.page() + 1) + "/" + Buttons.pages(listings.size()) + ")");
        VIEWS.put(player.getUniqueId(), view);
        long now = System.currentTimeMillis();
        int start = view.page() * Buttons.PAGE_SIZE;
        for (int i = 0; i < Buttons.PAGE_SIZE && start + i < listings.size(); i++) {
            AuctionHouse.Listing listing = listings.get(start + i);
            button(i, display(listing, now), event -> buy(player, listing));
        }
        if (view.page() > 0) button(45, Buttons.previous(), e -> new AuctionMenu(player, view.with(view.page() - 1), listings).open(player));
        button(47, Buttons.filter(Material.CAULDRON, view.group()), e ->
            new AuctionMenu(player, new View(0, view.sort(), Group.values()[Buttons.cycle(e, view.group().ordinal(), Group.values().length)], view.search())).open(player));
        button(48, Buttons.options(Material.HOPPER, "Sort", SORTS, view.sort()), e ->
            new AuctionMenu(player, new View(0, Buttons.cycle(e, view.sort(), SORTS.size()), view.group(), view.search())).open(player));
        button(49, Icon.of(Material.ANVIL).name("Auction").lore("Click to refresh", "Sell an item using this:", "/ah sell (price)").build(),
            e -> new AuctionMenu(player, view).open(player));
        Icon search = Icon.of(Material.OAK_SIGN).name("Search").lore("Click to search");
        if (view.search() != null) search.lore(Text.of("Searching: ", Text.GRAY, view.search(), Text.WHITE), Text.of("Right-click to clear", Text.GRAY));
        button(50, search.build(), e -> {
            if (e.isRightClick() && view.search() != null) {
                new AuctionMenu(player, new View(0, view.sort(), view.group(), null)).open(player);
                return;
            }
            SMPCore.get().prompt().ask(player, "Search", text -> open(player, text), () -> open(player, ""));
        });
        button(51, Icon.of(Material.CHEST).name("Your Items").lore("Click to view the items you have listed.").build(), e -> new YourListingsMenu(player).open(player));
        if (start + Buttons.PAGE_SIZE < listings.size()) button(53, Buttons.next(), e -> new AuctionMenu(player, view.with(view.page() + 1), listings).open(player));
    }

    private static List<AuctionHouse.Listing> listings(View view) {
        Catalog catalog = SMPCore.get().catalog();
        String search = view.search() == null ? null : view.search().toLowerCase(Locale.ROOT), id = search == null ? null : search.replace(' ', '_');
        return AuctionHouse.sorted(SMPCore.get().auctions().active().stream()
            .filter(l -> view.group() == Group.ALL || view.group() == catalog.group(l.key()))
            .filter(l -> search == null || l.words().contains(search) || l.words().contains(id) || l.sellerName().equalsIgnoreCase(search)) // only a whole name, or "red" finds Fred's too
            .toList(), view.sort());
    }

    /** The listing's item with its price, seller and time left. */
    static ItemStack display(AuctionHouse.Listing listing, long now, String... extra) {
        Icon icon = Icon.of(SMPCore.get().auctions().shown(listing)).lore(
            Text.of("Price: ", Text.WHITE, Money.brief(listing.price()), Text.accent()),
            Text.of("Seller: ", Text.WHITE, listing.sellerName(), Text.accent()),
            listing.expired(now) ? Text.of("Expired", Text.RED)
                : Text.of("Time Left: ", Text.WHITE, Text.duration(Duration.ofMillis(listing.expires() - now)), Text.accent()));
        for (String line : extra) icon.lore(Text.of(line, Text.GRAY));
        return icon.build();
    }

    private void buy(Player player, AuctionHouse.Listing listing) {
        if (listing.seller().equals(player.getUniqueId())) {
            new YourListingsMenu(player).open(player);
            return;
        }
        if (SMPCore.get().settings().on(player, Setting.QUICK_AUCTION_BUY)) {
            finish(player, listing);
            return;
        }
        new ConfirmMenu("Confirm Purchase", display(listing, System.currentTimeMillis()), "Click to cancel", "Click to buy")
            .onConfirm(p -> finish(p, listing))
            .back(p -> open(p, null))
            .open(player);
    }

    private static void finish(Player player, AuctionHouse.Listing listing) {
        switch (SMPCore.get().auctions().buy(player, listing.id())) {
            case OK -> {}
            case GONE -> player.sendMessage(Text.error("This item is no longer available."));
            case OWN -> player.sendMessage(Text.error("You can't buy your own item."));
            case FUNDS -> player.sendMessage(Text.error("You don't have enough funds to do this."));
            case FULL -> player.sendMessage(Text.error("Your inventory is full."));
        }
        open(player, null);
    }
}
