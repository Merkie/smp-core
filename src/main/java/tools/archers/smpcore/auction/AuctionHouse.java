package tools.archers.smpcore.auction;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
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
 *
 * An NPC's listings (see {@link tools.archers.smpcore.economy.Npcs}) are in memory only and have ids below 0. The plugin that runs
 * the NPCs shows them again after a restart, and keeps the NPCs' money itself.
 */
public final class AuctionHouse {
    /** key and words are the item's, worked out once: /ah looks at every listing each time it opens. */
    public record Listing(long id, UUID seller, String sellerName, ItemStack item, long price, long created, long expires, String key, String words) {
        Listing(long id, UUID seller, String sellerName, ItemStack item, long price, long created, long expires) {
            this(id, seller, sellerName, item, price, created, expires, Catalog.key(item),
                (Catalog.name(item) + " " + item.getType().getKey().getKey()).toLowerCase(Locale.ROOT));
        }

        public boolean npc() {
            return id < 0;
        }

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
    private long lastNpc;
    /** Listings from before there was a limit, or from before it was lowered. */
    private final Set<Long> tooLarge = new HashSet<>();
    /** The highest number so far. SQLite gives out that of a deleted listing again, and a menu that still shows that one would sell the new one. */
    private long newest;

    public AuctionHouse(Database db, Accounts accounts) {
        this.db = db;
        this.accounts = accounts;
        for (Listing listing : db.load("listing", "SELECT id, seller, seller_name, item, price, created, expires FROM listings ORDER BY id",
            r -> new Listing(r.getLong(1), UUID.fromString(r.getString(2)), r.getString(3), ItemStack.deserializeBytes(r.getBytes(4)),
                r.getLong(5), r.getLong(6), r.getLong(7)))) {
            listings.put(listing.id(), listing);
            if (Items.isTooLarge(listing.item())) tooLarge.add(listing.id());
            newest = listing.id();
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
        if (listing.npc()) listings.remove(id);
        else listings.put(id, new Listing(id, listing.seller(), listing.sellerName(), listing.item(), listing.price(), listing.created(), 0));
        return true;
    }

    /** The listing and its item are gone. The item is nowhere else, so there is nothing to give back. */
    public void remove(long id) {
        db.update("DELETE FROM listings WHERE id = ?", id);
        listings.remove(id);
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
        long id = newest = db.insert("INSERT INTO listings (id, seller, seller_name, item, price, created, expires) VALUES (?, ?, ?, ?, ?, ?, ?)",
            newest + 1, seller.getUniqueId(), seller.getName(), item.serializeAsBytes(), price, now, expires);
        Listing listing = new Listing(id, seller.getUniqueId(), seller.getName(), item.clone(), price, now, expires);
        listings.put(id, listing);
        PlayerSaves.now(seller); // without the item, or a crash would copy it
        seller.sendMessage(Text.of("You listed ", Text.GRAY, describe(item), Text.NAME, " for ", Text.GRAY, Money.brief(price), Text.MONEY, ".", Text.GRAY));
        return listing;
    }

    /** Lists something for an NPC. */
    public Listing show(UUID npc, String name, ItemStack item, long price, long created, long expires) {
        Listing listing = new Listing(--lastNpc, npc, name, item.clone(), price, created, expires);
        listings.put(listing.id(), listing);
        return listing;
    }

    /** Takes an NPC's listing away. */
    public void hide(long id) {
        if (id < 0) listings.remove(id);
    }

    /**
     * An NPC buys a player's listing: the seller is paid and told, and the item is gone. What it costs
     * the NPC is up to the caller. False if the listing isn't there any more.
     */
    public boolean buyAs(UUID npc, String name, long id) {
        Listing listing = listings.get(id);
        if (listing == null || listing.npc() || listing.expired(System.currentTimeMillis())) return false;
        long toSeller = afterTax(listing.price());
        db.transaction(() -> {
            accounts.deposit(listing.seller(), toSeller);
            db.update("DELETE FROM listings WHERE id = ?", id);
        });
        listings.remove(id);
        tellSeller(listing, name, toSeller);
        Bukkit.getPluginManager().callEvent(new ListingSoldEvent(listing, npc, name));
        return true;
    }

    private static long afterTax(long price) {
        java.math.BigDecimal tax = java.math.BigDecimal.valueOf(SMPCore.get().getConfig().getDouble("auction.tax-percent"));
        return price - java.math.BigDecimal.valueOf(price).multiply(tax)
            .divide(java.math.BigDecimal.valueOf(100), 0, java.math.RoundingMode.DOWN).longValueExact();
    }

    private static void tellSeller(Listing listing, String buyer, long paid) {
        SMPCore.get().effects().alert(listing.seller(), Setting.AUCTION_ALERTS, Text.of(buyer, Text.NAME, " bought your ", Text.GRAY,
            describe(listing.item()), Text.NAME, " for ", Text.GRAY, Money.brief(paid), Text.MONEY, ".", Text.GRAY));
    }

    /** Buys a listing: money moves (less the configured tax), the buyer gets the item, the seller an alert. */
    public Result buy(Player buyer, long id) {
        Listing listing = listings.get(id);
        if (listing == null || listing.expired(System.currentTimeMillis())) return Result.GONE;
        if (listing.seller().equals(buyer.getUniqueId())) return Result.OWN;
        if (Items.room(buyer, listing.item()) < listing.item().getAmount()) return Result.FULL;
        long toSeller = afterTax(listing.price());
        boolean[] paid = new boolean[1];
        db.transaction(() -> {
            if (!accounts.withdraw(buyer.getUniqueId(), listing.price())) return;
            accounts.addSpent(buyer.getUniqueId(), listing.price());
            if (!listing.npc()) {
                accounts.deposit(listing.seller(), toSeller);
                db.update("DELETE FROM listings WHERE id = ?", id);
            }
            paid[0] = true;
        });
        if (!paid[0]) return Result.FUNDS;
        listings.remove(id);
        Items.give(buyer, listing.item());
        PlayerSaves.now(buyer);
        buyer.sendMessage(Text.of("Purchased", Text.accent(), " " + describe(listing.item()) + " from ", Text.GRAY, listing.sellerName(), Text.accent(), "!", Text.GRAY));
        tellSeller(listing, buyer.getName(), toSeller);
        Bukkit.getPluginManager().callEvent(new ListingSoldEvent(listing, buyer.getUniqueId(), buyer.getName()));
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
