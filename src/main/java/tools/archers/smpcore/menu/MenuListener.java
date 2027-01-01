package tools.archers.smpcore.menu;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.SMPCore;

public final class MenuListener implements Listener {
    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        if (event.getWhoClicked() instanceof Player player && !menu.canUse(player)) {
            event.setCancelled(true);
            Menu.close(player);
            return;
        }
        int slot = event.getRawSlot();
        boolean inMenu = slot >= 0 && slot < event.getView().getTopInventory().getSize();
        // Double-click collecting could pull menu icons onto the cursor
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            event.setCancelled(true);
            return;
        }
        if (inMenu) {
            if (menu.isStorage(slot)) return;
            event.setCancelled(true);
            try { menu.clicked(event); }
            catch (IllegalArgumentException | ArithmeticException e) {
                event.getWhoClicked().sendMessage(tools.archers.smpcore.Text.error(e.getMessage() == null ? "That value is too large." : e.getMessage()));
            }
            return;
        }
        // The player's own inventory: normal clicks are fine, but shift-clicking would push items into
        // whatever menu slot the server picks, so store them in the menu's storage slots by hand
        if (event.isShiftClick()) {
            event.setCancelled(true);
            ItemStack item = event.getCurrentItem();
            if (item == null || item.isEmpty()) return;
            event.setCurrentItem(menu.store(item.clone()));
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        int size = event.getView().getTopInventory().getSize();
        for (int slot : event.getRawSlots()) {
            if (slot < size && !menu.isStorage(slot)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Menu.abandon(event.getPlayer());
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder(false) instanceof Menu menu && event.getPlayer() instanceof Player player) {
            menu.closed(player);
            if (event.getReason() == InventoryCloseEvent.Reason.PLAYER) menu.left(player);
            // Somebody who shift-clicks a button and closes the menu before our answer arrives keeps
            // seeing the button in their inventory, so show them what they really have
            SMPCore.later(() -> {
                if (player.isOnline()) player.updateInventory();
            });
        }
    }

    /** In creative the game tells the server what is in a slot, so a button seen there would become a real item. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCreative(InventoryCreativeEvent event) {
        if (!Menu.isMarked(event.getCursor())) return;
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player player) SMPCore.later(player::updateInventory);
    }
}
