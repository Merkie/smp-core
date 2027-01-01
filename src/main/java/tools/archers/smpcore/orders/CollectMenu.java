package tools.archers.smpcore.orders;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.ConfirmMenu;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.sell.QuickSell;
import tools.archers.smpcore.sell.SellService;

/**
 * "Orders -> Collect Items": what was delivered to an order, in stacks at 0-50 (click one to take it), then Sell at 51, Drop at 52 and the
 * next page at 53. What's left stays in the order. Once nothing is left the screen stays, empty and without buttons.
 */
final class CollectMenu extends Menu {
    private static final int PAGE_SIZE = 51;

    private final Player player;
    private final Order order;
    /** This page was just sold. It stays empty until the arrow is clicked, as on BagelSMP; DreadClient's Auto Sell goes by that. */
    private final boolean sold;
    private int page;

    CollectMenu(Player player, Order order) {
        this(player, order, 0, false);
    }

    private CollectMenu(Player player, Order order, int page, boolean sold) {
        super(6, Text.smallCaps("Orders") + " -> " + Text.smallCaps("Collect Items"));
        this.player = player;
        this.order = order;
        this.page = page;
        this.sold = sold;
        render();
    }

    /** Draws the page; also when something is delivered while it's open. */
    void render() {
        int pages = Math.max(1, (order.stored.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.min(page, pages - 1);
        List<ItemStack> stacks = sold ? List.of() : page();
        for (int slot = 0; slot < getInventory().getSize(); slot++) set(slot, null);
        for (int slot = 0; slot < stacks.size(); slot++) {
            ItemStack stack = stacks.get(slot);
            button(slot, stack, e -> take(stack));
        }
        if (!stacks.isEmpty()) {
            button(51, Icon.of(Material.EMERALD).name("Sell").lore("Click to sell this page").build(), e -> sell());
            button(52, Icon.of(Material.DROPPER).name("Drop").lore("Click to drop this page").build(), e -> drop());
        }
        if (sold ? !order.stored.isEmpty() : page < pages - 1) {
            button(53, Buttons.nextOrders(), e -> new CollectMenu(player, order, sold ? page : page + 1, false).open(player));
        }
    }

    boolean shows(Order other) {
        return order == other;
    }

    private List<ItemStack> page() {
        int start = page * PAGE_SIZE;
        return order.stored.subList(start, Math.min(start + PAGE_SIZE, order.stored.size())).stream().map(ItemStack::clone).toList();
    }

    /** Moves the clicked stack into the player's inventory, as much as fits. */
    private void take(ItemStack stack) {
        int fit = Math.min(stack.getAmount(), Items.room(player, stack));
        if (fit == 0) {
            player.sendMessage(Text.error("Your inventory is full."));
            return;
        }
        for (ItemStack item : SMPCore.get().orders().withdraw(order, List.of(stack.asQuantity(fit)))) player.getInventory().addItem(item);
        PlayerSaves.soon(player);
        render();
    }

    /** Throws this page's items the way the player is looking, as if they pressed Q. */
    private void drop() {
        for (ItemStack item : SMPCore.get().orders().withdraw(order, page())) player.dropItem(item);
        render();
    }

    /** Asks first, then sells the stacks that were on the page at /sell's prices. */
    private void sell() {
        SellService service = SMPCore.get().sell();
        List<ItemStack> stacks = page();
        long worth = 0;
        int count = 0;
        for (ItemStack stack : stacks) {
            if (!service.sellable(stack)) continue;
            worth = Math.addExact(worth, service.quote(player.getUniqueId(), stack));
            count += stack.getAmount();
        }
        if (count == 0) {
            player.sendMessage(Text.error("These items can't be sold."));
            return;
        }
        ItemStack shown = Icon.of(stacks.getFirst().asOne()).lore(Text.of(Money.number(count) + " items", Text.GRAY)).build();
        new ConfirmMenu("Orders -> Sell Items", shown, "Click to return", "Click to sell for " + Money.brief(worth))
            .onConfirm(p -> {
                SellService.StockSale sale = SMPCore.get().orders().sell(p, order, stacks);
                if (sale.count() > 0) QuickSell.tell(p, sale.total(), sale.count());
                new CollectMenu(p, order, page, sale.count() > 0).open(p);
            })
            .back(p -> new CollectMenu(p, order, page, false).open(p))
            .open(player);
    }

    @Override
    public boolean showsWorth(int slot) {
        return slot < PAGE_SIZE;
    }
}
