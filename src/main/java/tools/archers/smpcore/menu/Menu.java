package tools.archers.smpcore.menu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import tools.archers.smpcore.SMPCore;

/**
 * A chest menu. Buttons run an action when clicked; every other slot is locked unless isStorage
 * says players may put items there (the /sell and order delivery chests). Menus are rebuilt and
 * reopened to change their title, which is how BagelSMP pages through lists.
 */
public abstract class Menu implements InventoryHolder {
    /** On every button and picture of a menu, so that one that got out is known: see MenuListener.onCreative. */
    private static final NamespacedKey MARK = new NamespacedKey("smpcore", "menu_item");
    /** Menus that open next tick. */
    private static final Map<Menu, Player> OPENING = new HashMap<>();

    private final Inventory inventory;
    private final Map<Integer, Consumer<InventoryClickEvent>> buttons = new HashMap<>();

    protected Menu(int rows, String title) {
        inventory = Bukkit.createInventory(this, rows * 9, Component.text(title));
    }

    protected Menu(InventoryType type, String title) {
        inventory = Bukkit.createInventory(this, type, Component.text(title));
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    protected void set(int slot, ItemStack item) {
        inventory.setItem(slot, marked(item));
        buttons.remove(slot);
    }

    protected void button(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        inventory.setItem(slot, marked(item));
        buttons.put(slot, action);
    }

    private static ItemStack marked(ItemStack item) {
        if (item == null || item.isEmpty()) return item;
        ItemStack marked = item.clone();
        marked.editPersistentDataContainer(data -> data.set(MARK, PersistentDataType.BOOLEAN, true));
        return marked;
    }

    static boolean isMarked(ItemStack item) {
        return item != null && !item.isEmpty() && item.getPersistentDataContainer().has(MARK);
    }

    protected void fill(ItemStack filler, int... slots) {
        for (int slot : slots) set(slot, filler);
    }

    /** Slots players may freely put items into and take them out of. */
    public boolean isStorage(int slot) {
        return false;
    }

    /** Slots whose items get the worth line in tooltips: storage, unless a menu shows real items elsewhere. */
    public boolean showsWorth(int slot) {
        return isStorage(slot);
    }

    /**
     * Runs when the player closes the menu, including by disconnecting or opening another menu, and
     * when it can't open at all, so whatever it holds always goes back.
     */
    public void closed(Player player) {}

    /** Runs after closed when the player closed the menu themselves. Some of BagelSMP's menus go back to the one before them then. */
    public void left(Player player) {}

    public boolean canUse(Player player) { return true; }

    void clicked(InventoryClickEvent event) {
        Consumer<InventoryClickEvent> action = buttons.get(event.getRawSlot());
        if (action != null) action.accept(event);
    }

    /** Puts as much of item as fits into storage slots, returning what didn't fit (or null). */
    ItemStack store(ItemStack item) {
        for (int pass = 0; pass < 2 && item != null; pass++) {
            for (int slot = 0; slot < inventory.getSize() && item != null; slot++) {
                if (!isStorage(slot)) continue;
                ItemStack there = inventory.getItem(slot);
                if (pass == 0 && there != null && there.isSimilar(item)) {
                    int move = Math.min(item.getAmount(), there.getMaxStackSize() - there.getAmount());
                    inventory.setItem(slot, there.add(move));
                    item = item.getAmount() == move ? null : item.subtract(move);
                } else if (pass == 1 && (there == null || there.isEmpty())) {
                    inventory.setItem(slot, item);
                    item = null;
                }
            }
        }
        return item;
    }

    /** Empties the storage slots, returning their items. */
    protected List<ItemStack> takeStorage() {
        List<ItemStack> items = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (!isStorage(slot) || item == null || item.isEmpty()) continue;
            items.add(item);
            inventory.setItem(slot, null);
        }
        return items;
    }

    /** Opens on the next tick: opening a menu inside a click handler is not allowed. */
    public void open(Player player) {
        OPENING.put(this, player);
        SMPCore.later(() -> {
            if (!OPENING.remove(this, player)) return;
            // null: another plugin refused it, for example because the player is in a duel
            if (!canUse(player) || player.openInventory(inventory) == null) closed(player);
        });
    }

    /** For a player who leaves, or a server stop: menus that were about to open give back what they hold. */
    public static void abandon(Player player) {
        for (Menu menu : List.copyOf(OPENING.keySet())) if (OPENING.remove(menu, player)) menu.closed(player);
    }

    public static void close(Player player) {
        SMPCore.later(player::closeInventory);
    }
}
