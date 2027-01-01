package tools.archers.smpcore.orders;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** A player delivered to somebody's order, and was paid. */
public final class OrderDeliveredEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Order order;
    private final Player deliverer;
    private final int amount;

    public OrderDeliveredEvent(Order order, Player deliverer, int amount) {
        this.order = order;
        this.deliverer = deliverer;
        this.amount = amount;
    }

    public Order order() { return order; }
    public Player deliverer() { return deliverer; }
    public int amount() { return amount; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
