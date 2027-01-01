package tools.archers.smpcore.auction;

import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.homes.Homes;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.settings.Setting;

/** "Auction -> Your Items": list something new, or take a listing back. */
public final class YourListingsMenu extends Menu {
    public YourListingsMenu(Player player) {
        this(player, 0);
    }

    public YourListingsMenu(Player player, int page) {
        this(player, page, SMPCore.get().auctions().of(player.getUniqueId()));
    }

    private YourListingsMenu(Player player, int requestedPage, List<AuctionHouse.Listing> listings) {
        super(listings.size() <= 25 ? 4 : 6, Text.smallCaps("Auction") + " -> " + Text.smallCaps("Your Items"));
        int info = listings.size() <= 25 ? 26 : 52;
        int lastListing = info == 26 ? 25 : 44;
        int page = Math.max(0, Math.min(requestedPage, Math.max(0, (listings.size() - 1) / lastListing)));
        int start = page * lastListing;
        long now = System.currentTimeMillis();
        button(0, Icon.of(Material.MAP).name(Text.of("Sell Item", Text.WHITE))
            .lore("Click to list an item").lore(Component.empty()).lore("Or...", "Hold an item and type", "/ah sell (price)").build(),
            e -> new InsertItemMenu(player).open(player));
        for (int i = 0; start + i < listings.size() && i + 1 <= lastListing; i++) {
            AuctionHouse.Listing listing = listings.get(start + i);
            boolean expired = listing.expired(now);
            button(i + 1, AuctionMenu.display(listing, now, expired ? "Click to take back" : "Click to cancel listing"), e -> {
                ItemStack shown = Icon.of(SMPCore.get().auctions().shown(listing)).lore(
                    Text.of("Price: ", Text.WHITE, Money.brief(listing.price()), Text.accent())).build();
                new ConfirmMenu("Confirm Cancel", shown, "Click to keep item listed", "Click to take item")
                    .onConfirm(p -> {
                        SMPCore.get().auctions().takeBack(p, listing.id());
                        new YourListingsMenu(p, page).open(p);
                    })
                    .back(p -> new YourListingsMenu(p, page).open(p))
                    .open(player);
            });
        }
        set(info, Icon.of(Material.WRITABLE_BOOK).name("Information")
            .lore(Text.of("Listing Limit: ", Text.WHITE, listings.size() + "/" + SMPCore.get().auctions().limit(player), Text.accent())).build());
        button(info == 26 ? 31 : 49, Buttons.back(), e -> AuctionMenu.open(player, null));
        if (page > 0) button(45, Buttons.previous(), e -> new YourListingsMenu(player, page - 1).open(player));
        if (start + lastListing < listings.size()) button(53, Buttons.next(), e -> new YourListingsMenu(player, page + 1).open(player));
    }

    /** Lists an item the player has already handed over, confirming first unless Auction Quick Sell is on. */
    static void confirm(Player player, ItemStack item, long price) {
        if (!listable(player, item)) {
            Items.give(player, item);
            return;
        }
        if (SMPCore.get().settings().on(player, Setting.AUCTION_QUICK_SELL)) {
            finish(player, item, price);
            return;
        }
        ItemStack shown = Icon.of(item).lore(Text.of("You're going to sell", Text.WHITE), Text.of("this item for ", Text.WHITE, Money.brief(price), Text.accent())).build();
        new ConfirmMenu("Confirm Listing", shown, "Click to cancel", "Click to sell")
            .onConfirm(p -> finish(p, item, price))
            .onCancel(() -> Items.give(player, item))
            .open(player);
    }

    private static void finish(Player player, ItemStack item, long price) {
        AuctionHouse auctions = SMPCore.get().auctions();
        if (auctions.of(player.getUniqueId()).size() >= auctions.limit(player)) {
            Items.give(player, item);
            player.sendMessage(Text.error("You have reached your listing limit."));
            return;
        }
        auctions.list(player, item, price);
    }

    /** Whether this item may be on /ah; tells the player if not. */
    private static boolean listable(Player player, ItemStack item) {
        if (Homes.isHomeBed(item)) player.sendMessage(Text.error("You can't sell a Home Bed.")); // what it replaced comes back
        else if (Items.isTooLarge(item)) player.sendMessage(Text.error("There is too much written in this item to sell it."));
        else return true;
        return false;
    }

    /** Checks a typed price: at least the minimum. Returns -1 after telling the player why not. */
    static long price(Player player, String text) {
        long price = Money.parse(text);
        long min = Money.parse(SMPCore.get().getConfig().getString("auction.min-price", "1"));
        if (price < 0) player.sendMessage(Text.error("That number is invalid."));
        else if (price < min) player.sendMessage(Text.error("The minimum price is " + Money.brief(min) + "."));
        else return price;
        return -1;
    }

    /** /ah sell (price): lists the held stack. */
    public static void sellHeld(Player player, String priceText) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.isEmpty()) {
            player.sendMessage(Text.error("Hold the item you want to sell."));
            return;
        }
        AuctionHouse auctions = SMPCore.get().auctions();
        if (auctions.of(player.getUniqueId()).size() >= auctions.limit(player)) {
            player.sendMessage(Text.error("You have reached your listing limit."));
            return;
        }
        long price = price(player, priceText);
        if (price < 0 || !listable(player, held)) return;
        player.getInventory().setItemInMainHand(null);
        confirm(player, held, price);
    }
}
