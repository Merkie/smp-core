package tools.archers.smpcore.orders;

import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.ui.Dialogs;

/**
 * Native Minecraft Dialog screens for creating buy orders: a DonutSMP-style 4-column searchable
 * "Choose Item" grid and a single-screen New Order form for amount and price.
 */
public final class OrderDialogs {
    private static final int ITEMS_PER_PAGE = 44;

    private OrderDialogs() {}

    /** DonutSMP-style searchable 4-column item picker. */
    public static void openChooseItem(Player player, NewOrderMenu.Draft draft, String search, int page, Consumer<Player> back) {
        String query = search == null ? "" : search.trim();
        List<Orders.Orderable> matches = searchItems(query);
        int pages = Math.max(1, (matches.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        int clampedPage = Math.max(0, Math.min(page, pages - 1));
        int start = clampedPage * ITEMS_PER_PAGE;
        int end = Math.min(matches.size(), start + ITEMS_PER_PAGE);

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(Dialogs.button(Text.of("Search", Text.accent()), Text.of("Filter items by text above", Text.GRAY), 115, (p, view) -> {
            String nextQuery = Dialogs.textValue(view, "search", "");
            openChooseItem(p, draft, nextQuery, 0, back);
        }));
        if (clampedPage > 0) {
            buttons.add(Dialogs.button(Text.of("← Prev (" + clampedPage + "/" + pages + ")", Text.WHITE), null, 115,
                (p, view) -> openChooseItem(p, draft, Dialogs.textValue(view, "search", query), clampedPage - 1, back)));
        }
        if (clampedPage + 1 < pages) {
            buttons.add(Dialogs.button(Text.of("Next (" + (clampedPage + 2) + "/" + pages + ") →", Text.WHITE), null, 115,
                (p, view) -> openChooseItem(p, draft, Dialogs.textValue(view, "search", query), clampedPage + 1, back)));
        }
        if (!query.isEmpty()) {
            buttons.add(Dialogs.button(Text.of("Clear Search", Text.GRAY), null, 115,
                (p, view) -> openChooseItem(p, draft, "", 0, back)));
        }

        var catalog = SMPCore.get().catalog();
        for (int i = start; i < end; i++) {
            Orders.Orderable item = matches.get(i);
            long worth = catalog.price(item.icon());
            Component tip = worth > 0
                ? Text.of("Click to select — Base worth: ", Text.GRAY, Money.brief(worth), Text.MONEY)
                : Text.of("Click to select", Text.GRAY);
            buttons.add(Dialogs.button(Text.of(item.name(), Text.WHITE), tip, 115,
                (p, view) -> openNewOrder(p, new NewOrderMenu.Draft(item, draft.amount(), draft.price()), back)));
        }

        List<DialogBody> body = new ArrayList<>();
        if (matches.isEmpty()) {
            body.add(Dialogs.text(Text.error("No items matched \"" + query + "\".")));
        } else {
            body.add(Dialogs.text(Text.of(matches.size() + " items" + (pages > 1 ? " — Page " + (clampedPage + 1) + "/" + pages : ""), Text.GRAY)));
        }

        ActionButton cancel = Dialogs.button(Text.of("Cancel", Text.OFF), null, 150,
            (p, view) -> new NewOrderMenu(p, draft, back).open(p));
        Component title = Component.text(pages > 1 ? "Choose Item (" + (clampedPage + 1) + "/" + pages + ")" : "Choose Item");
        Dialogs.show(player, Dialogs.multiAction(
            title,
            body,
            List.of(Dialogs.textInput("search", "Search", query, 48, 240)),
            buttons,
            cancel,
            4
        ));
    }

    /** Single-screen New Order form: preview chosen item, enter amount & price, confirm in one click. */
    public static void openNewOrder(Player player, NewOrderMenu.Draft draft, Consumer<Player> back) {
        long worth = SMPCore.get().catalog().price(draft.item().icon());
        Component desc = worth > 0
            ? Text.of(draft.item().name(), Text.WHITE, "\nBase worth: ", Text.GRAY, Money.brief(worth), Text.MONEY)
            : Text.of(draft.item().name(), Text.WHITE);

        String initialPrice = draft.price() > 0 ? Money.plainDollars(draft.price()) : "";
        List<DialogInput> inputs = List.of(
            Dialogs.textInput("amount", "Amount (e.g. 64, 1k, 10k)", String.valueOf(draft.amount()), 24, 220),
            Dialogs.textInput("price", "Price Each (e.g. 50, 1.5k, 2m)", initialPrice, 24, 220)
        );

        List<ActionButton> buttons = List.of(
            Dialogs.button(Text.of("Confirm Order", Text.ON), Text.of("Create this buy order now", Text.GRAY), 150, (p, view) -> {
                String amountText = Dialogs.textValue(view, "amount", "");
                String priceText = Dialogs.textValue(view, "price", "");
                long amount = Money.count(amountText);
                long price = Money.parse(priceText);
                if (amount < 1 || amount > Integer.MAX_VALUE) {
                    p.sendMessage(Text.error("Invalid amount: " + amountText));
                    openNewOrder(p, draft, back);
                    return;
                }
                if (price <= 0) {
                    p.sendMessage(Text.error("Invalid price per item: " + priceText));
                    openNewOrder(p, new NewOrderMenu.Draft(draft.item(), (int) amount, draft.price()), back);
                    return;
                }
                NewOrderMenu.Draft updated = new NewOrderMenu.Draft(draft.item(), (int) amount, price);
                Orders orders = SMPCore.get().orders();
                if (orders.of(p.getUniqueId()).size() >= orders.limit(p)) {
                    p.sendMessage(Text.error("You have reached your order limit."));
                    return;
                }
                if (orders.create(p, updated.item(), updated.amount(), updated.price()) == null) {
                    p.sendMessage(Text.error("You don't have enough funds to do this."));
                    openNewOrder(p, updated, back);
                    return;
                }
                p.sendMessage(Text.of("You ordered ", Text.GRAY, Money.number(updated.amount()) + " " + updated.item().name(), Text.NAME, ".", Text.GRAY));
                OrdersMenu.open(p, null);
            }),
            Dialogs.button(Text.of("Choose Item", Text.accent()), Text.of("Pick a different item", Text.GRAY), 150, (p, view) -> {
                long amount = Money.count(Dialogs.textValue(view, "amount", ""));
                long price = Money.parse(Dialogs.textValue(view, "price", ""));
                NewOrderMenu.Draft kept = new NewOrderMenu.Draft(
                    draft.item(),
                    amount >= 1 && amount <= Integer.MAX_VALUE ? (int) amount : draft.amount(),
                    price > 0 ? price : draft.price()
                );
                openChooseItem(p, kept, "", 0, back);
            }),
            Dialogs.button(Text.of("Classic Menu", Text.GRAY), Text.of("Switch back to the chest menu", Text.GRAY), 150,
                (p, view) -> new NewOrderMenu(p, draft, back).open(p))
        );

        ActionButton cancel = Dialogs.button(Text.of("Cancel", Text.OFF), null, 150, (p, view) -> back.accept(p));
        Dialogs.show(player, Dialogs.multiAction(
            Component.text("New Order"),
            List.of(Dialogs.item(draft.item().icon(), desc)),
            inputs,
            buttons,
            cancel,
            2
        ));
    }

    static List<Orders.Orderable> searchItems(String query) {
        List<Orders.Orderable> all = SMPCore.get().orders().orderables();
        if (query == null || query.isBlank()) return all;
        String needle = query.toLowerCase(Locale.ROOT);
        return all.stream()
            .filter(o -> o.name().toLowerCase(Locale.ROOT).contains(needle) || o.key().toLowerCase(Locale.ROOT).contains(needle))
            .sorted(Comparator.comparingInt(o -> {
                String name = o.name().toLowerCase(Locale.ROOT);
                return name.equals(needle) ? 0 : name.startsWith(needle) ? 1 : 2;
            }))
            .toList();
    }
}
