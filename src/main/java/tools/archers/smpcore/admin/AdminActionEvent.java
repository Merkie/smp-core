package tools.archers.smpcore.admin;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import tools.archers.smpcore.economy.Accounts.Account;

/**
 * An admin, the console or another plugin is about to change something with /eco, /smp or an admin menu. Everything else has been checked
 * already, so unless a listener refuses it, it happens right after. For writing a log, and for rules such as who may do this to whom.
 */
public final class AdminActionEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final CommandSender sender;
    private final String action;
    private final Account target;
    private final String detail;
    private final long difference;
    private final ItemStack item;
    private final Account leader;
    private String refusal;

    AdminActionEvent(CommandSender sender, String action, Account target, String detail, long difference, ItemStack item, Account leader) {
        this.sender = sender;
        this.action = action;
        this.target = target;
        this.detail = detail;
        this.difference = difference;
        this.item = item;
        this.leader = leader;
    }

    /** Tells every listener. Throws an IllegalArgumentException with the reason, which the admin gets to read, if one of them refuses. */
    static void call(CommandSender sender, String action, Account target, String detail) {
        call(new AdminActionEvent(sender, action, target, detail, 0, null, null));
    }

    static void call(CommandSender sender, String action, Account target, String detail, long difference) {
        call(new AdminActionEvent(sender, action, target, detail, difference, null, null));
    }

    static void call(CommandSender sender, String action, Account target, String detail, ItemStack item) {
        call(new AdminActionEvent(sender, action, target, detail, 0, item, null));
    }

    static void call(CommandSender sender, String action, Account target, String detail, Account leader) {
        call(new AdminActionEvent(sender, action, target, detail, 0, null, leader));
    }

    private static void call(AdminActionEvent event) {
        if (Bukkit.getServer() == null) return; // unit tests
        event.callEvent();
        if (event.refusal != null) throw new IllegalArgumentException(event.refusal);
    }

    public CommandSender getSender() {
        return sender;
    }

    /**
     * What is done: "money.give", "money.take", "money.set" and "money.all" (everybody online), the same for shards and keys, "plus", "plus.take",
     * "item", "home.goto", "home.delete", "team.kick", "team.transfer", "team.rename", "team.disband", "team.delhome", "listing.close",
     * "listing.remove", "order.close", "setting", "progress", "worth", "config", "reload", "crate", "spawner".
     */
    public String getAction() {
        return action;
    }

    /** Whose thing it is, or null if it isn't one player's. They may be offline. */
    public Account getTarget() {
        return target;
    }

    /** The rest in plain words: "+$500, now $1,500". */
    public String getDetail() {
        return detail;
    }

    /** How much more there will be: cents, shards or keys, below 0 if there will be less. Everybody's together for "money.all". 0 for other actions. */
    public long getDifference() {
        return difference;
    }

    /** The item that is gone for good after "listing.remove", with everything on it. Null for other actions. */
    public ItemStack getItem() {
        return item == null ? null : item.clone();
    }

    /** Who leads the team, before the change, for everything that starts with "team.". Null for other actions. */
    public Account getTeamLeader() {
        return leader;
    }

    /** Stops it, and tells the admin why. */
    public void refuse(String reason) {
        refusal = reason;
    }

    @Override
    public boolean isCancelled() {
        return refusal != null;
    }

    @Override
    public void setCancelled(boolean cancel) {
        refusal = cancel ? "You can't do that." : null;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
