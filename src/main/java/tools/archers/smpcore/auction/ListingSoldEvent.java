package tools.archers.smpcore.auction;

import java.util.UUID;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Somebody bought a listing. The money and the item have changed hands already. */
public final class ListingSoldEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final AuctionHouse.Listing listing;
    private final UUID buyer;
    private final String buyerName;

    public ListingSoldEvent(AuctionHouse.Listing listing, UUID buyer, String buyerName) {
        this.listing = listing;
        this.buyer = buyer;
        this.buyerName = buyerName;
    }

    public AuctionHouse.Listing listing() { return listing; }
    public UUID buyer() { return buyer; }
    public String buyerName() { return buyerName; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
