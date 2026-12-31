package tools.archers.smpcore.shop;

import java.util.Locale;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Names;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** /shop: BagelSMP's End, Nether, Gear, Food and Shard Shop buttons, or whatever shop.yml lists. */
public final class ShopMenu extends Menu {
    public ShopMenu(Player player) {
        super(3, Text.smallCaps("Shop"));
        for (Shop.Category category : SMPCore.get().shop().categories()) {
            // "the end shop" and "the shard shop" as on BagelSMP, but "the Star Shop"
            boolean named = category.currency() == Shop.Currency.SHARDS && !Names.get().bagelShards();
            String shop = named ? category.name() : category.name().toLowerCase(Locale.ROOT);
            button(category.slot(), Icon.of(category.icon()).name(Text.of(Text.smallCaps(category.name()), category.nameColor()))
                .lore("Click to view the " + (shop.toLowerCase(Locale.ROOT).endsWith("shop") ? shop : shop + " shop")).build(),
                e -> new CategoryMenu(player, category).open(player));
        }
    }

    /** "Shop - End": the category's products. Clicking one opens its buy screen. */
    public static final class CategoryMenu extends Menu {
        public CategoryMenu(Player player, Shop.Category category) {
            super(rows(category), Text.smallCaps("Shop") + " - " + Text.smallCaps(category.title()));
            for (Shop.Product product : category.products()) {
                button(product.slot(), BuyMenu.icon(product, product.amount()), e -> new BuyMenu(player, category, product, product.amount()).open(player));
            }
            button((rows(category) - 1) * 9, Buttons.back(), e -> new ShopMenu(player).open(player));
        }

        /** Room for the products plus a bottom row for Back: 3 rows for BagelSMP's 9 items. */
        private static int rows(Shop.Category category) {
            int last = category.products().stream().mapToInt(Shop.Product::slot).max().orElse(0);
            return Math.min(6, Math.max(3, last / 9 + 2));
        }
    }
}
