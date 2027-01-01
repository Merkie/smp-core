package tools.archers.smpcore.auction;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.amethyst.AmethystItems;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.settings.Setting;

/**
 * Player listings. Each listing holds the real item until it is bought, taken back, or (after it
 * expires) reclaimed from "Your Items".
 */
public final class AuctionHouse {
    public record Listing(long id, UUID seller, String sellerName, ItemStack item, long price, long created, long expires) {
        public boolean expired(long now) {
            return now >= expires;
        }

        public ItemStack item() {
            ItemStack copy = item.clone();
            AmethystItems.refresh(copy, System.currentTimeMillis());
            return copy;
        }
    }

    public enum Result { OK, GONE, OWN, FUNDS, FULL }

    private final Database db;
    private final Accounts accounts;
    private final Map<Long, Listing> listings = new LinkedHashMap<>();
    /** Listings from before there was a limit, or from before it was lowered. */
    private final Set<Long> tooLarge = new HashSet<>();

    public AuctionHouse(Database db, Accounts accounts) {
        this.db = db;
        this.accounts = accounts;
        for (Listing listing : db.load("listing", "SELECT id, seller, seller_name, item, price, created, expires FROM listings ORDER BY id",
            r -> new Listing(r.getLong(1), UUID.fromString(r.getString(2)), r.getString(3), ItemStack.deserializeBytes(r.getBytes(4)),
                r.getLong(5), r.getLong(6), r.getLong(7)))) {
            listings.put(listing.id(), listing);
            if (Items.isTooLarge(listing.item())) tooLarge.add(listing.id());
        }
    }

    /** What menus show of a listing: a plain one of its kind if the real one is too large to send. */
    public ItemStack shown(Listing listing) {
        return tooLarge.contains(listing.id()) ? new ItemStack(listing.item().getType(), listing.item().getAmount()) : listing.item();
    }

    public List<Listing> active() {
        long now = System.currentTimeMillis();
        return listings.values().stream().filter(l -> !l.expired(now)).toList();
    }

    public List<Listing> of(UUID seller) {
        return listings.values().stream().filter(l -> l.seller().equals(seller)).toList();
    }

    public Optional<Listing> get(long id) {
        return Optional.ofNullable(listings.get(id));
    }

    public boolean expire(long id) {
        Listing listing = listings.get(id);
        if (listing == null || listing.expired(System.currentTimeMillis())) return false;
        db.update("UPDATE listings SET expires = 0 WHERE id = ?", id);
        listings.put(id, new Listing(id, listing.seller(), listing.sellerName(), listing.item(), listing.price(), listing.created(), 0));
        return true;
    }

    public int limit(Player player) {
        return SMPCore.get().getConfig().getInt(player.hasPermission("smpcore.plus") ? "auction.plus-listing-limit" : "auction.listing-limit");
    }

    public long duration() {
        return Duration.ofHours(SMPCore.get().getConfig().getLong("auction.duration-hours")).toMillis();
    }

    public Listing list(Player seller, ItemStack item, long price) {
        long now = System.currentTimeMillis();
        long expires = Math.addExact(now, duration());
        long id = db.insert("INSERT INTO listings (seller, seller_name, item, price, created, expires) VALUES (?, ?, ?, ?, ?, ?)",
            seller.getUniqueId(), seller.getName(), item.serializeAsBytes(), price, now, expires);
        Listing listing = new Listing(id, seller.getUniqueId(), seller.getName(), item.clone(), price, now, expires);
        listings.put(id, listing);
        PlayerSaves.now(seller); // without the item, or a crash would copy it
        seller.sendMessage(Text.of("You listed ", Text.GRAY, describe(item), Text.NAME, " for ", Text.GRAY, Money.brief(price), Text.MONEY, ".", Text.GRAY));
        return listing;
    }

    /** Buys a listing: money moves (less the configured tax), the buyer gets the item, the seller an alert. */
    public Result buy(Player buyer, long id) {
        Listing listing = listings.get(id);
        if (listing == null || listing.expired(System.currentTimeMillis())) return Result.GONE;
        if (listing.seller().equals(buyer.getUniqueId())) return Result.OWN;
        if (Items.room(buyer, listing.item()) < listing.item().getAmount()) return Result.FULL;
        java.math.BigDecimal tax = java.math.BigDecimal.valueOf(SMPCore.get().getConfig().getDouble("auction.tax-percent"));
        long toSeller = listing.price() - java.math.BigDecimal.valueOf(listing.price()).multiply(tax)
            .divide(java.math.BigDecimal.valueOf(100), 0, java.math.RoundingMode.DOWN).longValueExact();
        boolean[] paid = new boolean[1];
        db.transaction(() -> {
            if (!accounts.withdraw(buyer.getUniqueId(), listing.price())) return;
            accounts.addSpent(buyer.getUniqueId(), listing.price());
            accounts.deposit(listing.seller(), toSeller);
            db.update("DELETE FROM listings WHERE id = ?", id);
            paid[0] = true;
        });
        if (!paid[0]) return Result.FUNDS;
        listings.remove(id);
        Items.give(buyer, listing.item());
        PlayerSaves.now(buyer);
        buyer.sendMessage(Text.of("Purchased", Text.accent(), " " + describe(listing.item()) + " from ", Text.GRAY, listing.sellerName(), Text.accent(), "!", Text.GRAY));
        SMPCore.get().effects().alert(listing.seller(), Setting.AUCTION_ALERTS, Text.of(buyer.getName(), Text.NAME, " bought your ", Text.GRAY,
            describe(listing.item()), Text.NAME, " for ", Text.GRAY, Money.brief(toSeller), Text.MONEY, ".", Text.GRAY));
        return Result.OK;
    }

    /** The seller takes a listing back (active or expired). */
    public boolean takeBack(Player seller, long id) {
        Listing listing = listings.get(id);
        if (listing == null || !listing.seller().equals(seller.getUniqueId())) return false;
        db.update("DELETE FROM listings WHERE id = ?", id);
        listings.remove(id);
        Items.give(seller, listing.item());
        PlayerSaves.now(seller);
        seller.sendMessage(Text.of("You unlisted ", Text.GRAY, describe(listing.item()), Text.NAME, ".", Text.GRAY));
        return true;
    }

    /** "Stone Sword", or "16x Cooked Beef". */
    public static String describe(ItemStack item) {
        return (item.getAmount() > 1 ? item.getAmount() + "x " : "") + Catalog.name(item);
    }

    public static List<Listing> sorted(List<Listing> list, int sort) {
        List<Listing> copy = new ArrayList<>(list);
        switch (sort) {
            case 0 -> copy.sort((a, b) -> Long.compare(b.created(), a.created()));
            case 1 -> copy.sort((a, b) -> Long.compare(a.created(), b.created()));
            case 2 -> copy.sort((a, b) -> Long.compare(b.price(), a.price()));
            default -> copy.sort((a, b) -> a.price() != b.price() ? Long.compare(a.price(), b.price()) : Long.compare(a.created(), b.created()));
        }
        return copy;
    }
}
