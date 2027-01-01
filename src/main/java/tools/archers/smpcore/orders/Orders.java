package tools.archers.smpcore.orders;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.amethyst.AmethystItems;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.cupid.CupidSet;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.homes.Homes;
import tools.archers.smpcore.sell.SellService;
import tools.archers.smpcore.settings.Setting;

/**
 * Buy orders. An NPC's orders (see {@link tools.archers.smpcore.economy.Npcs}) are in memory only and have ids below 0. The plugin that
 * runs the NPCs shows them again after a restart, keeps their money, and does what it wants with what is delivered.
 */
public final class Orders {
    /** Something a player can order: any survival item, plus each enchanted book and potion in the catalog. */
    public record Orderable(String key, ItemStack icon, String name) {}

    private static final Set<String> UNORDERABLE = Set.of("AIR", "BARRIER", "LIGHT", "STRUCTURE_BLOCK", "STRUCTURE_VOID", "JIGSAW",
        "DEBUG_STICK", "KNOWLEDGE_BOOK", "BEDROCK", "COMMAND_BLOCK_MINECART", "TEST_BLOCK", "TEST_INSTANCE_BLOCK", "END_PORTAL_FRAME",
        "PETRIFIED_OAK_SLAB", "REINFORCED_DEEPSLATE", "BUNDLE", "FILLED_MAP", "WRITTEN_BOOK", "PLAYER_HEAD",
        "ENCHANTED_BOOK", "POTION", "SPLASH_POTION", "LINGERING_POTION", "TIPPED_ARROW");

    private final Database db;
    private final Accounts accounts;
    private final Map<Long, Order> orders = new LinkedHashMap<>();
    /** The highest number so far, so that none is used again, as in the auction house. */
    private long newest;
    private List<Orderable> orderables;
    private Map<String, Orderable> byKey = Map.of();
    private long lastNpc;

    public Orders(Database db, Accounts accounts) {
        this.db = db;
        this.accounts = accounts;
        for (Order order : db.load("order", "SELECT id, owner, owner_name, item, amount, delivered, price, created, expires, open, stored FROM orders ORDER BY id",
            r -> new Order(r.getLong(1), UUID.fromString(r.getString(2)), r.getString(3), r.getString(4), r.getInt(5), r.getInt(6),
                r.getLong(7), r.getLong(8), r.getLong(9), r.getInt(10) == 1, Order.unpack(r.getBytes(11))))) {
            orders.put(order.id, order);
            newest = order.id;
        }
    }

    public List<Orderable> orderables() {
        if (orderables != null) return orderables;
        Catalog catalog = SMPCore.get().catalog();
        Map<String, Orderable> all = new LinkedHashMap<>();
        for (Material material : Material.values()) {
            String name = material.name();
            if (name.startsWith("LEGACY_") || !material.isItem() || UNORDERABLE.contains(name) || name.endsWith("_SPAWN_EGG") || name.contains("COMMAND_BLOCK")) continue;
            ItemStack icon = new ItemStack(material);
            all.put(Catalog.key(icon), new Orderable(Catalog.key(icon), icon, Catalog.name(icon)));
        }
        for (Catalog.Entry entry : catalog.entries()) {
            if (entry.key().contains("[")) all.put(entry.key(), new Orderable(entry.key(), entry.icon(), entry.name()));
        }
        orderables = all.values().stream().sorted(Comparator.comparing(o -> o.name().toLowerCase(Locale.ROOT))).toList();
        byKey = all;
        return orderables;
    }

    /** Rebuilds the orderable list next time, after prices.yml is reloaded. */
    public void forgetOrderables() {
        orderables = null;
    }

    public Optional<Orderable> orderable(String key) {
        orderables();
        return Optional.ofNullable(byKey.get(key));
    }

    public ItemStack icon(Order order) {
        return orderable(order.item).map(o -> o.icon().clone()).orElseGet(() -> new ItemStack(Material.BARRIER));
    }

    public String name(Order order) {
        return orderable(order.item).map(Orderable::name).orElse(order.item);
    }

    /** Orders others can deliver to. */
    public List<Order> open() {
        long now = System.currentTimeMillis();
        return orders.values().stream().filter(o -> o.open && o.expires > now && o.remaining() > 0).toList();
    }

    public List<Order> of(UUID owner) {
        return orders.values().stream().filter(o -> o.owner.equals(owner)).toList();
    }

    public Optional<Order> get(long id) {
        return Optional.ofNullable(orders.get(id));
    }

    public int limit(Player player) {
        return SMPCore.get().getConfig().getInt(player.hasPermission("smpcore.plus") ? "orders.plus-order-limit" : "orders.order-limit");
    }

    /** Creates an order, taking amount * price from the owner now. Null if they can't afford it. */
    public Order create(Player owner, Orderable item, int amount, long price) {
        if (amount <= 0 || price <= 0) return null;
        long total;
        try {
            total = Math.multiplyExact(price, amount);
        } catch (ArithmeticException e) {
            return null;
        }
        long now = System.currentTimeMillis();
        long expires = Math.addExact(now, Duration.ofHours(SMPCore.get().getConfig().getLong("orders.duration-hours")).toMillis());
        long[] id = {-1};
        db.transaction(() -> {
            if (!accounts.withdraw(owner.getUniqueId(), total)) return;
            id[0] = db.insert("INSERT INTO orders (id, owner, owner_name, item, amount, delivered, price, created, expires, open, stored) VALUES (?, ?, ?, ?, ?, 0, ?, ?, ?, 1, ?)",
                newest + 1, owner.getUniqueId(), owner.getName(), item.key(), amount, price, now, expires, Order.pack(List.of()));
        });
        if (id[0] < 0) return null;
        newest = id[0];
        Order order = new Order(id[0], owner.getUniqueId(), owner.getName(), item.key(), amount, 0, price, now, expires, true, new ArrayList<>());
        orders.put(order.id, order);
        return order;
    }

    /** Opens an order for an NPC. */
    public Order show(UUID npc, String name, String item, int amount, int delivered, long price, long created, long expires) {
        Order order = new Order(--lastNpc, npc, name, item, amount, delivered, price, created, expires, true, new ArrayList<>());
        orders.put(order.id, order);
        return order;
    }

    /** What an NPC's order has now, after other NPCs delivered to it. It closes when that is all of it. */
    public void progress(Order order, int delivered) {
        if (!order.npc()) return;
        order.delivered = Math.min(order.amount, delivered);
        if (order.remaining() == 0) hide(order);
    }

    /** Takes an NPC's order away. Somebody who has its delivery chest open gets their items back. */
    public void hide(Order order) {
        if (!order.npc()) return;
        order.open = false;
        orders.remove(order.id);
    }

    /**
     * An NPC delivers plain items to a player's order, and the owner is told. Paying the NPC is up to the caller. Returns how many
     * were taken, which is less than count when the order needs less.
     */
    public int deliverAs(String name, Order order, int count) {
        Orderable item = orderable(order.item).orElse(null);
        if (order.npc() || !order.open || order.expires <= System.currentTimeMillis() || item == null) return 0;
        int taken = Math.min(count, order.remaining());
        if (taken <= 0) return 0;
        List<ItemStack> stored = new ArrayList<>(order.stored.stream().map(ItemStack::clone).toList());
        store(stored, item.icon().asQuantity(taken));
        take(order, stored, taken, () -> {});
        tellOwner(order, name, taken);
        return taken;
    }

    /**
     * Delivers matching items to an order, up to what it still needs, and pays the deliverer.
     * Returns the items that weren't taken.
     */
    public List<ItemStack> deliver(Player deliverer, Order order, List<ItemStack> items) {
        List<ItemStack> kept = new ArrayList<>();
        if (!order.open || order.expires <= System.currentTimeMillis() || order.owner.equals(deliverer.getUniqueId())) {
            kept.addAll(items);
            return kept;
        }
        int taken = 0;
        List<ItemStack> stored = new ArrayList<>(order.stored.stream().map(ItemStack::clone).toList());
        for (ItemStack item : items) {
            int take = Catalog.key(item).equals(order.item) && refusal(item) == null ? Math.min(item.getAmount(), order.remaining() - taken) : 0;
            if (take > 0) {
                ItemStack part = item.clone();
                part.setAmount(take);
                store(stored, part);
                taken += take;
            }
            if (take < item.getAmount()) kept.add(item.clone().subtract(take));
        }
        if (taken == 0) return kept;
        long pay = order.price * taken;
        int count = taken;
        try { take(order, stored, taken, () -> accounts.deposit(deliverer.getUniqueId(), pay)); }
        catch (ArithmeticException e) {
            deliverer.sendMessage(Text.error(e.getMessage()));
            return items;
        }
        PlayerSaves.now(deliverer);
        String name = name(order);
        deliverer.sendMessage(Text.of("+" + Money.brief(pay), Text.MONEY));
        SMPCore.get().effects().hotbar(deliverer, Text.of("Delivered " + Money.number(count) + " " + name + " for ", Text.GRAY, Money.brief(pay), Text.MONEY));
        tellOwner(order, deliverer.getName(), count);
        Bukkit.getPluginManager().callEvent(new OrderDeliveredEvent(order, deliverer, count));
        return kept;
    }

    /** Adds taken items to an order. pay runs in the same transaction. An NPC has no use for the items, so they are gone. */
    private void take(Order order, List<ItemStack> stored, int taken, Runnable pay) {
        int delivered = order.delivered + taken;
        boolean open = delivered < order.amount;
        db.transaction(() -> {
            pay.run();
            if (order.npc()) return;
            accounts.addSpent(order.owner, order.price * taken);
            db.update("UPDATE orders SET delivered = ?, open = ?, stored = ? WHERE id = ?", delivered, open ? 1 : 0, Order.pack(stored), order.id);
        });
        order.delivered = delivered;
        order.open = open;
        if (order.npc()) {
            if (!open) orders.remove(order.id);
            return;
        }
        order.stored.clear();
        order.stored.addAll(stored);
        Player owner = Bukkit.getPlayer(order.owner);
        if (owner != null && owner.getOpenInventory().getTopInventory().getHolder(false) instanceof CollectMenu menu && menu.shows(order)) menu.render();
    }

    private void tellOwner(Order order, String deliverer, int count) {
        String name = name(order);
        SMPCore.get().effects().alert(order.owner, Setting.ORDER_ALERTS,
            Text.of(deliverer, Text.NAME, " delivered " + Money.number(count) + " " + name + " to your order.", Text.GRAY));
        if (!order.open) SMPCore.get().effects().alert(order.owner, Setting.ORDER_NOTIFICATIONS,
            Text.of("Your order for " + Money.number(order.amount) + " " + name + " is complete. Collect it in ", Text.GRAY, "/orders", Text.accent(), ".", Text.GRAY));
    }

    /** Why this item, which matches the order, still can't be delivered, or null if it can. */
    String refusal(Order order, ItemStack item) {
        return Catalog.key(item).equals(order.item) ? refusal(item) : null;
    }

    private static String refusal(ItemStack item) {
        // They look like the plain one that was ordered, but aren't: Amethyst items are gone after a few days
        if (AmethystItems.isAmethyst(item) || CupidSet.isCupid(item) || Items.isKept(item) || Homes.isHomeBed(item)) return "Special items can't be delivered.";
        if (item.getItemMeta() instanceof Damageable worn && worn.hasDamage()) return "Worn items can't be delivered. Repair them first.";
        if (Items.isTooLarge(item)) return "There is too much written in this item to deliver it.";
        return null;
    }

    /**
     * Takes these out of what waits in an order, as many as are still there; deletes the order once it's closed and empty. That is
     * saved before the caller hands them over, so a crash can't copy them.
     */
    List<ItemStack> withdraw(Order order, List<ItemStack> wanted) {
        if (orders.get(order.id) != order) return List.of();
        List<ItemStack> taken = remove(order.stored, wanted);
        if (!taken.isEmpty()) {
            write(order, order.stored);
            forgetEmpty(order);
        }
        return taken;
    }

    /** Sells these out of what waits in an order, as many as are still there. The money and what's left are saved together. */
    SellService.StockSale sell(Player owner, Order order, List<ItemStack> wanted) {
        List<ItemStack> rest = new ArrayList<>(order.stored.stream().map(ItemStack::clone).toList());
        List<ItemStack> taken = orders.get(order.id) == order ? remove(rest, wanted) : List.of();
        SellService.StockSale sale = SMPCore.get().sell().sellStock(owner, taken.stream().map(item -> new SellService.Stock(item.asOne(), item.getAmount())).toList(), kept -> {
            for (SellService.Stock stock : kept) store(rest, stock.item().asQuantity((int) stock.amount()));
            write(order, rest);
        });
        if (sale.count() == 0) return sale;
        order.stored.clear();
        order.stored.addAll(rest);
        forgetEmpty(order);
        return sale;
    }

    /** Takes the wanted items out of a list of stacks. Returns what was there. */
    private static List<ItemStack> remove(List<ItemStack> from, List<ItemStack> wanted) {
        List<ItemStack> taken = new ArrayList<>();
        for (ItemStack want : wanted) {
            int left = want.getAmount();
            for (Iterator<ItemStack> stacks = from.iterator(); left > 0 && stacks.hasNext(); ) {
                ItemStack stack = stacks.next();
                if (!stack.isSimilar(want)) continue;
                int move = Math.min(left, stack.getAmount());
                left -= move;
                if (move == stack.getAmount()) stacks.remove();
                else stack.subtract(move);
            }
            if (left < want.getAmount()) taken.add(want.asQuantity(want.getAmount() - left));
        }
        return taken;
    }

    /** Saves what still waits in an order. A closed one is gone when that's nothing, here and in {@link #forgetEmpty}. */
    private void write(Order order, List<ItemStack> stored) {
        if (!order.open && stored.isEmpty()) db.update("DELETE FROM orders WHERE id = ?", order.id);
        else db.update("UPDATE orders SET stored = ? WHERE id = ?", Order.pack(stored), order.id);
    }

    private void forgetEmpty(Order order) {
        if (!order.open && order.stored.isEmpty()) orders.remove(order.id);
    }

    /** Closes an open order and refunds what hasn't been delivered. */
    public void cancel(Order order) {
        if (!order.open) return;
        if (order.npc()) {
            hide(order);
            return;
        }
        long refund = order.price * order.remaining();
        db.transaction(() -> {
            accounts.deposit(order.owner, refund);
            db.update("UPDATE orders SET open = 0 WHERE id = ?", order.id);
        });
        order.open = false;
        if (order.stored.isEmpty()) {
            write(order, order.stored);
            forgetEmpty(order);
        }
    }

    /** Closes expired orders with a refund. Runs every minute. */
    public void expire() {
        long now = System.currentTimeMillis();
        for (Order order : List.copyOf(orders.values())) {
            if (!order.open || order.npc() || order.expires > now) continue;
            long refund = order.price * order.remaining();
            try { cancel(order); }
            catch (ArithmeticException e) {
                SMPCore.get().getLogger().warning("Cannot refund order #" + order.id + ": " + e.getMessage());
                continue;
            }
            SMPCore.get().effects().alert(order.owner, Setting.ORDER_NOTIFICATIONS, Text.of("Your order for " + name(order) + " expired. ", Text.GRAY,
                Money.brief(refund), Text.MONEY, " was refunded.", Text.GRAY));
        }
    }

    /** Merges item into a list of stacks. */
    private static void store(List<ItemStack> stacks, ItemStack item) {
        for (ItemStack stack : stacks) {
            if (item.getAmount() == 0) return;
            if (!stack.isSimilar(item)) continue;
            int move = Math.min(item.getAmount(), stack.getMaxStackSize() - stack.getAmount());
            stack.add(move);
            item.subtract(move);
        }
        while (item.getAmount() > 0) {
            ItemStack part = item.clone();
            part.setAmount(Math.min(item.getAmount(), item.getMaxStackSize()));
            stacks.add(part);
            item.subtract(part.getAmount());
        }
    }
}
