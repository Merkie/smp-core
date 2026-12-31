package tools.archers.smpcore.shop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Items;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.PlayerSaves;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/**
 * "Buying Potato": the product at 13, red panes to lower the amount (9 back to 1, 10 -16, 11 -1) and
 * green ones to raise it (15 +1, 16 +16, 17 a full stack). As on BagelSMP, a pane only shows when its
 * change fits between 1 and a stack, so unstackable items get none. Confirm buys and stays open.
 */
public final class BuyMenu extends Menu {
    private static final TextColor GREEN = TextColor.color(0x02DE4F);

    public BuyMenu(Player player, Shop.Category category, Shop.Product product, int amount) {
        super(3, Text.smallCaps("Buying " + product.name()));
        int max = product.max();
        if (amount > 1) {
            button(9, pane(Material.RED_STAINED_GLASS_PANE, "1", 1, Buttons.BACK_RED), e -> reopen(player, category, product, 1));
            button(11, pane(Material.RED_STAINED_GLASS_PANE, "-1", 1, Buttons.BACK_RED), e -> reopen(player, category, product, amount - 1));
        }
        if (amount > 16) button(10, pane(Material.RED_STAINED_GLASS_PANE, "-16", 16, Buttons.BACK_RED), e -> reopen(player, category, product, amount - 16));
        set(13, icon(product, amount));
        if (amount < max) {
            button(15, pane(Material.LIME_STAINED_GLASS_PANE, "+1", 1, GREEN), e -> reopen(player, category, product, amount + 1));
            button(17, pane(Material.LIME_STAINED_GLASS_PANE, String.valueOf(max), max, GREEN), e -> reopen(player, category, product, max));
        }
        if (amount + 16 <= max) button(16, pane(Material.LIME_STAINED_GLASS_PANE, "+16", 16, GREEN), e -> reopen(player, category, product, amount + 16));
        button(21, Icon.of(Material.RED_STAINED_GLASS_PANE).name(Text.of(Text.smallCaps("Cancel"), Buttons.BACK_RED)).lore("Click to cancel").build(),
            e -> new ShopMenu.CategoryMenu(player, category).open(player));
        button(23, Icon.of(Material.LIME_STAINED_GLASS_PANE).name(Text.of(Text.smallCaps("Confirm"), GREEN)).lore("Click to buy").build(),
            e -> buy(player, product, amount));
    }

    /** The product as it shows in its category and here: its name and "Buy Price: $X" for amount. */
    static ItemStack icon(Shop.Product product, int amount) {
        Component name = product.color() == null && !product.item().getType().equals(Material.SPAWNER)
            ? Text.of(product.name(), Text.WHITE)
            : Text.of(Text.smallCaps(product.name()), product.color() == null ? Text.accent() : product.color());
        return Icon.of(product.item()).hideMob().name(name).lore(Text.of("Buy Price: ", Text.WHITE).append(product.cost(amount))).amount(amount).build();
    }

    private static ItemStack pane(Material material, String label, int count, TextColor color) {
        return Icon.of(material).name(Text.of(label, color)).amount(count).build();
    }

    private static void reopen(Player player, Shop.Category category, Shop.Product product, int amount) {
        new BuyMenu(player, category, product, amount).open(player);
    }

    private static void buy(Player player, Shop.Product product, int amount) {
        SMPCore plugin = SMPCore.get();
        long total = product.price() * amount;
        boolean paid;
        if (product.currency() == Shop.Currency.MONEY) {
            paid = plugin.accounts().withdraw(player.getUniqueId(), total);
            if (paid) plugin.accounts().addSpent(player.getUniqueId(), total);
        } else {
            paid = plugin.shards().take(player.getUniqueId(), total);
        }
        if (!paid) {
            player.sendMessage(Text.error(product.currency() == Shop.Currency.MONEY ? "You don't have enough funds to do this." : "You don't have enough " + Names.get().inText() + "."));
            return;
        }
        ItemStack stack = product.stack(amount);
        if (stack != null) {
            Items.give(player, stack);
            PlayerSaves.soon(player);
        }
        for (String command : product.commands()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("{player}", player.getName()).replace("{amount}", String.valueOf(amount)));
        }
        player.sendMessage(Text.of("You bought ", Text.GRAY, amount + " " + product.name(), Text.NAME, " for ", Text.GRAY,
            product.costText(amount), product.currency() == Shop.Currency.MONEY ? Text.MONEY : Names.get().shardColor(), ".", Text.GRAY));
    }
}
