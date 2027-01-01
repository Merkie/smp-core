package tools.archers.smpcore.orders;

import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Group;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** "Orders -> New Order": pick the item, type the amount and price per item, confirm. */
public final class NewOrderMenu extends Menu {
    public record Draft(Orders.Orderable item, int amount, long price) {
        static Draft start() {
            return new Draft(SMPCore.get().orders().orderable("stone").orElseThrow(), 1, 0);
        }
    }

    public NewOrderMenu(Player player, Draft draft) {
        this(player, draft, p -> new YourOrdersMenu(p, 2).open(p));
    }

    public NewOrderMenu(Player player, Draft draft, Consumer<Player> back) {
        super(3, Text.smallCaps("Orders") + " -> " + Text.smallCaps("New Order"));
        Orders orders = SMPCore.get().orders();
        button(10, Buttons.cancel().lore("Click to return").build(), e -> back.accept(player));
        button(12, Icon.of(draft.item().icon()).name("Item").lore(Text.of("(" + draft.item().name() + ")", Text.GRAY)).build(), e -> {
            if (SMPCore.get().useDialogs()) OrderDialogs.openChooseItem(player, draft, "", 0, back);
            else new SelectItemMenu(player, draft, new SelectItemMenu.View(0, 0, Group.ALL, null), back).open(player);
        });
        button(13, Icon.of(Material.CHEST).name("Amount").lore("Click to type number of items").lore(Text.of("(" + Money.number(draft.amount()) + ")", Text.GRAY)).build(), e -> {
            if (SMPCore.get().useDialogs()) {
                OrderDialogs.openNewOrder(player, draft, back);
                return;
            }
            SMPCore.get().prompt().ask(player, "Amount", text -> {
                long amount = Money.count(text); // "1.5k" works
                if (amount < 1 || amount > Integer.MAX_VALUE) {
                    player.sendMessage(Text.error("That number is invalid."));
                    new NewOrderMenu(player, draft, back).open(player);
                    return;
                }
                new NewOrderMenu(player, new Draft(draft.item(), (int) amount, draft.price()), back).open(player);
            }, () -> new NewOrderMenu(player, draft, back).open(player));
        });
        button(14, Icon.of(Material.EMERALD).name("Price").lore("Click to type the price per item").lore(Text.of("(" + Money.brief(draft.price()) + ")", Text.GRAY)).build(), e -> {
            if (SMPCore.get().useDialogs()) {
                OrderDialogs.openNewOrder(player, draft, back);
                return;
            }
            SMPCore.get().prompt().ask(player, "Price", text -> {
                long price = Money.parse(text);
                if (price <= 0) {
                    player.sendMessage(Text.error("That number is invalid."));
                    new NewOrderMenu(player, draft, back).open(player);
                    return;
                }
                new NewOrderMenu(player, new Draft(draft.item(), draft.amount(), price), back).open(player);
            }, () -> new NewOrderMenu(player, draft, back).open(player));
        });
        long total;
        try {
            total = Math.multiplyExact(draft.price(), (long) draft.amount());
        } catch (ArithmeticException e) {
            total = Long.MAX_VALUE; // more than anyone has; confirming says they can't afford it
        }
        button(16, Buttons.confirm().lore("Click to confirm order")
            .lore(Text.of("(Total: " + Money.brief(total) + ")", Text.GRAY)).build(), e -> {
            if (draft.price() <= 0) {
                player.sendMessage(Text.error("Set a price per item first."));
                return;
            }
            if (orders.of(player.getUniqueId()).size() >= orders.limit(player)) {
                player.sendMessage(Text.error("You have reached your order limit."));
                return;
            }
            if (orders.create(player, draft.item(), draft.amount(), draft.price()) == null) {
                player.sendMessage(Text.error("You don't have enough funds to do this."));
                return;
            }
            player.sendMessage(Text.of("You ordered ", Text.GRAY, Money.number(draft.amount()) + " " + draft.item().name(), Text.NAME, ".", Text.GRAY));
            OrdersMenu.open(player, null);
        });
    }
}
