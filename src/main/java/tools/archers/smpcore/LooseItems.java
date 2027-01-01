package tools.archers.smpcore;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

/**
 * What is on the cursor or in a crafting grid when somebody's game or connection ends. The server drops that, and where nobody else is
 * near, it is never seen again. So it goes back into their inventory, before anything else happens to that, like the death for leaving in
 * combat.
 */
public final class LooseItems implements Listener {
    /** With a chest or a crafting table open: it closes before they leave. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClose(InventoryCloseEvent event) {
        if (event.getReason() == InventoryCloseEvent.Reason.DISCONNECT && event.getPlayer() instanceof Player player) putBack(player, event.getView());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        putBack(event.getPlayer(), event.getPlayer().getOpenInventory());
    }

    static void putBack(Player player, InventoryView view) {
        if (player.isDead()) return; // what they had is on the floor already
        List<ItemStack> loose = new ArrayList<>();
        loose.add(view.getCursor().clone());
        view.setCursor(null);
        if (view.getTopInventory() instanceof CraftingInventory grid) {
            for (ItemStack item : grid.getMatrix()) if (item != null) loose.add(item.clone());
            grid.setMatrix(new ItemStack[grid.getMatrix().length]);
        }
        loose.removeIf(ItemStack::isEmpty);
        Items.give(player, loose);
    }
}
