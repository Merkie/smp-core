package tools.archers.smpcore.sell;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.catalog.SellCategory;
import tools.archers.smpcore.economy.Accounts;

/**
 * Sells items at catalog prices times the player's multiplier for each item's category, and
 * records category progress (money earned) and per-item history.
 */
public final class SellService {
    /** What a sale paid, and the items it handed back because they can't be sold. */
    public record Sale(long total, long count, List<ItemStack> kept) {}
    /** Aggregated storage, so a million drops never need a million physical stacks in memory. */
    public record Stock(ItemStack item, long amount) {}
    public record StockSale(long total, long count, List<Stock> kept) {}

    public record HistoryRow(String item, long amount, long money, long firstSold, long lastSold) {}

    private final Database db;
    private final Accounts accounts;
    private final Catalog catalog;
    private final Tiers tiers;
    // Online players' progress, for worth tooltips, which are built off the server thread
    private final Map<UUID, Map<SellCategory, Long>> cached = new ConcurrentHashMap<>();

    public SellService(Database db, Accounts accounts, Catalog catalog, Tiers tiers) {
        this.db = db;
        this.accounts = accounts;
        this.catalog = catalog;
        this.tiers = tiers;
    }

    public Tiers tiers() {
        return tiers;
    }

    public Map<SellCategory, Long> progress(UUID uuid) {
        Map<SellCategory, Long> earned = new EnumMap<>(SellCategory.class);
        for (SellCategory category : SellCategory.values()) earned.put(category, 0L);
        for (var row : db.query("SELECT category, earned FROM sell_progress WHERE uuid = ?", r -> Map.entry(r.getString(1), r.getLong(2)), uuid)) {
            SellCategory.parse(row.getKey()).ifPresent(category -> earned.put(category, row.getValue()));
        }
        if (Bukkit.getPlayer(uuid) != null) cached.put(uuid, Collections.unmodifiableMap(new EnumMap<>(earned)));
        return earned;
    }

    public void forget(UUID uuid) {
        cached.remove(uuid);
    }

    public void setProgress(UUID uuid, SellCategory category, long cents) {
        if (cents < 0) throw new IllegalArgumentException("Progress cannot be negative.");
        db.update("INSERT INTO sell_progress (uuid, category, earned) VALUES (?, ?, ?) ON CONFLICT (uuid, category) DO UPDATE SET earned = excluded.earned", uuid, category.id(), cents);
        progress(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) player.updateInventory();
    }

    /**
     * What /sell would pay for this stack right now (a shulker box: its sellable contents), or 0.
     * Safe off the server thread: it reads only the catalog and cached progress.
     */
    public long worth(UUID uuid, ItemStack item) {
        Map<SellCategory, Long> earned = cached.getOrDefault(uuid, Map.of());
        if (item.getItemMeta() instanceof BlockStateMeta meta && meta.getBlockState() instanceof ShulkerBox box && !box.getInventory().isEmpty()) {
            long total = 0;
            for (ItemStack inside : box.getInventory().getContents()) {
                if (inside != null && !inside.isEmpty() && sellable(inside)) total = Math.addExact(total, value(earned, inside));
            }
            return total;
        }
        return sellable(item) ? value(earned, item) : 0;
    }

    private long value(Map<SellCategory, Long> earned, ItemStack item) {
        return Tiers.apply(Math.multiplyExact(catalog.price(item), item.getAmount()), tiers.multiplierFor(earned.getOrDefault(category(item), 0L)));
    }

    public BigDecimal multiplier(UUID uuid, SellCategory category) {
        return tiers.multiplierFor(progress(uuid).get(category));
    }

    public SellCategory category(ItemStack item) {
        return catalog.entry(item).map(Catalog.Entry::category)
            .orElse(item.getType() == Material.ENCHANTED_BOOK ? SellCategory.ENCHANTED_BOOKS : SellCategory.BLOCKS);
    }

    /** One stack's value for this player, multiplier included. */
    public long quote(UUID uuid, ItemStack item) {
        Map<SellCategory, Long> earned = cached.get(uuid);
        return value(earned == null ? progress(uuid) : earned, item);
    }

    /** The sum of full-stack payouts and the last partial stack, keeping per-stack rounding. */
    public long quote(UUID uuid, Stock stock) {
        int max = stock.item().getMaxStackSize();
        long full = Math.multiplyExact(quote(uuid, stock.item().asQuantity(max)), stock.amount() / max);
        return Math.addExact(full, quote(uuid, stock.item().asQuantity((int) (stock.amount() % max))));
    }

    /** Keeps the stock update and payment in one database transaction. */
    public StockSale sellStock(Player player, List<Stock> stock, java.util.function.Consumer<List<Stock>> persistKept) {
        List<Stock> kept = stock.stream().filter(s -> !sellable(s.item())).toList();
        List<Stock> sold = stock.stream().filter(s -> sellable(s.item())).toList();
        if (sold.isEmpty()) return new StockSale(0, 0, stock);
        try {
            Sale sale = payout(player.getUniqueId(), sold, List.of(), () -> persistKept.accept(kept));
            return new StockSale(sale.total(), sale.count(), kept);
        } catch (ArithmeticException e) {
            player.sendMessage(tools.archers.smpcore.Text.error("That sale would exceed the supported amount. Your items were kept."));
            return new StockSale(0, 0, stock);
        }
    }

    public Sale sell(Player player, List<ItemStack> items) {
        return sell(player, items, () -> {});
    }

    /** with: database work that belongs to this sale, so that it happens together with the payment or not at all. */
    public Sale sell(Player player, List<ItemStack> items, Runnable with) {
        List<ItemStack> originals = items.stream().map(ItemStack::clone).toList();
        try { return sellChecked(player, items.stream().map(ItemStack::clone).toList(), with); }
        catch (ArithmeticException e) {
            player.sendMessage(tools.archers.smpcore.Text.error("That sale would exceed the supported amount. Your items were kept."));
            return new Sale(0, 0, originals);
        }
    }

    private Sale sellChecked(Player player, List<ItemStack> items, Runnable with) {
        List<ItemStack> sold = new ArrayList<>();
        List<ItemStack> kept = new ArrayList<>();
        for (ItemStack item : items) sort(item, sold, kept);
        if (sold.isEmpty()) return new Sale(0, 0, kept);

        return payout(player.getUniqueId(), sold.stream().map(item -> new Stock(item.asOne(), item.getAmount())).toList(), kept, with);
    }

    private Sale payout(UUID uuid, List<Stock> sold, List<ItemStack> kept, Runnable persist) {
        Map<SellCategory, Long> earned = progress(uuid);
        Map<SellCategory, Long> paid = new EnumMap<>(SellCategory.class);
        Map<String, long[]> history = new HashMap<>();
        long total = 0;
        long count = 0;
        for (Stock stock : sold) {
            ItemStack item = stock.item();
            SellCategory category = category(item);
            int max = item.getMaxStackSize();
            BigDecimal multiplier = tiers.multiplierFor(earned.get(category));
            long pay = Math.addExact(Math.multiplyExact(Tiers.apply(Math.multiplyExact(catalog.price(item), max), multiplier), stock.amount() / max),
                Tiers.apply(Math.multiplyExact(catalog.price(item), stock.amount() % max), multiplier));
            paid.merge(category, pay, Math::addExact);
            long[] row = history.computeIfAbsent(Catalog.key(item), k -> new long[2]);
            row[0] = Math.addExact(row[0], stock.amount());
            row[1] = Math.addExact(row[1], pay);
            total = Math.addExact(total, pay);
            count = Math.addExact(count, stock.amount());
        }
        long sum = total;
        long now = System.currentTimeMillis();
        db.transaction(() -> {
            accounts.deposit(uuid, sum);
            persist.run();
            accounts.addSold(uuid, sum);
            paid.forEach((category, pay) -> db.update(
                "INSERT INTO sell_progress (uuid, category, earned) VALUES (?, ?, ?) "
                    + "ON CONFLICT (uuid, category) DO UPDATE SET earned = CASE WHEN earned > ? THEN ? ELSE earned + excluded.earned END",
                uuid, category.id(), pay, Long.MAX_VALUE - pay, Long.MAX_VALUE));
            history.forEach((key, row) -> db.update(
                "INSERT INTO sell_history (uuid, item, amount, money, first_sold, last_sold) VALUES (?, ?, ?, ?, ?, ?) "
                    + "ON CONFLICT (uuid, item) DO UPDATE SET amount = CASE WHEN amount > ? THEN ? ELSE amount + excluded.amount END, money = CASE WHEN money > ? THEN ? ELSE money + excluded.money END, last_sold = excluded.last_sold",
                uuid, key, row[0], row[1], now, now, Long.MAX_VALUE - row[0], Long.MAX_VALUE, Long.MAX_VALUE - row[1], Long.MAX_VALUE));
        });
        progress(uuid);
        return new Sale(total, count, kept);
    }

    public List<HistoryRow> history(UUID uuid) {
        return db.query("SELECT item, amount, money, first_sold, last_sold FROM sell_history WHERE uuid = ?",
            r -> new HistoryRow(r.getString(1), r.getLong(2), r.getLong(3), r.getLong(4), r.getLong(5)), uuid);
    }

    /**
     * Splits an item into what can be sold and what goes back. A shulker box's sellable contents are
     * sold and the rest stay inside it; the box itself sells once it's empty. Bundles holding items are
     * returned whole rather than selling the bundle and losing what's in it.
     */
    private void sort(ItemStack item, List<ItemStack> sold, List<ItemStack> kept) {
        if (item.getItemMeta() instanceof BlockStateMeta meta && meta.getBlockState() instanceof ShulkerBox box && !box.getInventory().isEmpty()) {
            Inventory contents = box.getInventory();
            for (int i = 0; i < contents.getSize(); i++) {
                ItemStack inside = contents.getItem(i);
                if (inside == null || inside.isEmpty() || !sellable(inside)) continue;
                sold.add(inside);
                contents.setItem(i, null);
            }
            meta.setBlockState(box);
            item.setItemMeta(meta);
            if (contents.isEmpty() && catalog.price(item) > 0) sold.add(item);
            else kept.add(item);
            return;
        }
        (sellable(item) ? sold : kept).add(item);
    }

    public boolean sellable(ItemStack item) {
        if (tools.archers.smpcore.amethyst.AmethystItems.isAmethyst(item)) return false;
        if (tools.archers.smpcore.cupid.CupidSet.isCupid(item) || tools.archers.smpcore.Items.isKept(item)) return false;
        if (tools.archers.smpcore.homes.Homes.isHomeBed(item)) return false; // what it replaced comes back, so it would be free money
        if (item.getItemMeta() instanceof BundleMeta bundle && bundle.hasItems()) return false;
        if (item.getItemMeta() instanceof BlockStateMeta meta && meta.getBlockState() instanceof ShulkerBox box && !box.getInventory().isEmpty()) return false;
        return catalog.price(item) > 0;
    }
}
