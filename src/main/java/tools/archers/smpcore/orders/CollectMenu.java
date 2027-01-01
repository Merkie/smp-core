package tools.archers.smpcore.orders;

import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/**
 * "Orders -> Collect Items": what was delivered to an order, in stacks at 0-44 (click one to take it). Like a shop spawner's storage it has
 * previous page at 45, Drop Page at 50 and next page at 53, and here Collect All at 48 and back at 49. What's left stays in the order.
 */
final class CollectMenu extends Menu {
    private final Player player;
    private final Order order;
    private final Consumer<Player> back;
    private int page;

    CollectMenu(Player player, Order order, int page, Consumer<Player> back) {
        super(6, Text.smallCaps("Orders") + " -> " + Text.smallCaps("Collect Items"));
        this.player = player;
        this.order = order;
        this.page = page;
        this.back = back;
        render();
    }

    /** Draws the page; also when something is delivered while it's open. */
    void render() {
        page = Buttons.page(page, order.stored.size());
        List<ItemStack> stacks = page();
        for (int slot = 0; slot < Buttons.PAGE_SIZE; slot++) {
            if (slot >= stacks.size()) {
                set(slot, null);
                continue;
            }
            ItemStack stack = stacks.get(slot);
            button(slot, stack, e -> take(stack));
        }
        if (page > 0) button(45, Buttons.previous(), e -> turn(-1));
        else set(45, null);
        button(48, Icon.of(Material.CHEST).name("Collect All").lore("Click to take everything that fits").build(), e -> {
            SMPCore.get().orders().collect(player, order);
            changed();
        });
        button(49, Buttons.back(), e -> back.accept(player));
        button(50, Icon.of(Material.DROPPER).name("Drop Page").lore("Click to drop this page's items").build(), e -> drop());
        if (page < Buttons.pages(order.stored.size()) - 1) button(53, Buttons.next(), e -> turn(1));
        else set(53, null);
    }

    boolean shows(Order other) {
        return order == other;
    }

    private List<ItemStack> page() {
        int start = page * Buttons.PAGE_SIZE;
        return order.stored.subList(start, Math.min(start + Buttons.PAGE_SIZE, order.stored.size())).stream().map(ItemStack::clone).toList();
    }

    private void turn(int by) {
        new CollectMenu(player, order, page + by, back).open(player);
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
        changed();
    }

    /** Throws this page's items the way the player is looking, as if they pressed Q. */
    private void drop() {
        for (ItemStack item : SMPCore.get().orders().withdraw(order, page())) player.dropItem(item);
        changed();
    }

    /** A closed order is gone once it's empty. */
    private void changed() {
        if (canUse(player)) render();
        else back.accept(player);
    }

    @Override
    public boolean showsWorth(int slot) {
        return slot < Buttons.PAGE_SIZE;
    }

    @Override
    public boolean canUse(Player viewer) {
        return SMPCore.get().orders().get(order.id()).orElse(null) == order;
    }
}
