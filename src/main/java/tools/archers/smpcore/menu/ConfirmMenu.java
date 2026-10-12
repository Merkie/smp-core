package tools.archers.smpcore.menu;

import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Text;

/**
 * BagelSMP's 3-row confirmation: red Cancel at 11, the item at 13, lime Confirm at 15.
 * onCancel runs once whenever the player doesn't confirm, including closing the menu; back runs
 * only when they press Cancel, to open the previous menu (without it, Cancel just closes).
 */
public final class ConfirmMenu extends Menu {
    private Consumer<Player> onConfirm = p -> {};
    private Runnable onCancel = () -> {};
    private Consumer<Player> back;
    private boolean decided;

    public ConfirmMenu(String title, ItemStack shown, String cancelLore, String confirmLore) {
        this(title, shown, cancelLore, confirmLore, 11, 15);
    }

    /** With the buttons elsewhere: BagelSMP's order menus use 10 and 16. */
    public ConfirmMenu(String title, ItemStack shown, String cancelLore, String confirmLore, int cancelSlot, int confirmSlot) {
        super(3, Text.smallCaps(title));
        button(cancelSlot, Icon.of(Material.RED_STAINED_GLASS_PANE).name("Cancel").lore(cancelLore).build(), event -> {
            Player player = (Player) event.getWhoClicked();
            if (!decide(onCancel)) return;
            if (back != null) back.accept(player);
            else close(player);
        });
        set(13, shown);
        button(confirmSlot, Icon.of(Material.LIME_STAINED_GLASS_PANE).name("Confirm").lore(confirmLore).build(), event -> {
            Player player = (Player) event.getWhoClicked();
            // Close first, so a menu that onConfirm opens is not closed right after
            if (!decided) close(player);
            decide(() -> onConfirm.accept(player));
        });
    }

    public ConfirmMenu onConfirm(Consumer<Player> action) {
        onConfirm = action;
        return this;
    }

    public ConfirmMenu onCancel(Runnable action) {
        onCancel = action;
        return this;
    }

    public ConfirmMenu back(Consumer<Player> action) {
        back = action;
        return this;
    }

    private boolean decide(Runnable action) {
        if (decided) return false;
        decided = true;
        action.run();
        return true;
    }

    @Override
    public void closed(Player player) {
        decide(onCancel);
    }
}
