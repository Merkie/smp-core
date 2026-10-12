package tools.archers.smpcore.orders;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Group;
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
        super(3, Text.smallCaps("Orders") + " -> " + Text.smallCaps("New Order"));
        Orders orders = SMPCore.get().orders();
        button(10, Icon.of(Material.RED_STAINED_GLASS_PANE).name("Cancel").lore("Click to return").build(), e -> new YourOrdersMenu(player, 2).open(player));
        button(12, Icon.of(draft.item().icon()).name("Item").lore(Text.of("(" + draft.item().name() + ")", Text.GRAY)).build(),
            e -> new SelectItemMenu(player, draft, new SelectItemMenu.View(0, 0, Group.ALL, null)).open(player));
        button(13, Icon.of(Material.CHEST).name("Amount").lore("Click to type number of items").lore(Text.of("(" + draft.amount() + ")", Text.GRAY)).build(), e -> {
            close(player);
            SMPCore.get().prompt().ask(player, "How many do you want?", text -> {
                int max = SMPCore.get().getConfig().getInt("orders.max-amount");
                long amount = Money.parse(text); // in cents, so "1.5k" works; a whole number of items is a multiple of 100
                if (amount < 100 || amount % 100 != 0 || amount / 100 > max) {
                    player.sendMessage(Text.error("Type a whole number from 1 to " + max + "."));
                    new NewOrderMenu(player, draft).open(player);
                    return;
                }
                new NewOrderMenu(player, new Draft(draft.item(), (int) (amount / 100), draft.price())).open(player);
            }, () -> new NewOrderMenu(player, draft).open(player));
        });
        button(14, Icon.of(Material.EMERALD).name("Price").lore("Click to type the price per item").lore(Text.of("(" + Money.brief(draft.price()) + ")", Text.GRAY)).build(), e -> {
            close(player);
            SMPCore.get().prompt().ask(player, "How much will you pay per item?", text -> {
                long price = Money.parse(text);
                long max = Money.parse(SMPCore.get().getConfig().getString("auction.max-price", "1t"));
                if (price <= 0 || price > max) {
                    player.sendMessage(Text.error(price > max ? "The maximum price is " + Money.brief(max) + "." : "That number is invalid."));
                    new NewOrderMenu(player, draft).open(player);
                    return;
                }
                new NewOrderMenu(player, new Draft(draft.item(), draft.amount(), price)).open(player);
            }, () -> new NewOrderMenu(player, draft).open(player));
        });
        long total = draft.price() * draft.amount();
        button(16, Icon.of(Material.LIME_STAINED_GLASS_PANE).name("Confirm").lore("Click to confirm order")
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
            player.sendMessage(Text.of("You ordered ", Text.GRAY, draft.amount() + " " + draft.item().name(), Text.NAME, " for ", Text.GRAY,
                Money.brief(draft.price()), Text.MONEY, " each.", Text.GRAY));
            new YourOrdersMenu(player, 2).open(player);
        });
    }
}
