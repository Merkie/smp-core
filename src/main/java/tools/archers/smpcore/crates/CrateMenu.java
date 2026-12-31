package tools.archers.smpcore.crates;

import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/**
 * BagelSMP's crate menus, "Choose 1 Item" and "Get Random Item", and the /crates menu.
 */
public final class CrateMenu {
    private CrateMenu() {}

    /** Choice screen for one crate: gray frame showing crate info + key count, choices in the middle. */
    static final class ChooseMenu extends Menu {
        ChooseMenu(Player player, CrateType crate, Location at) {
            this(player, crate, at, crate.rewards());
        }

        private ChooseMenu(Player player, CrateType crate, Location at, List<Reward> choices) {
            super(rows(choices.size(), 9) + 2, Text.smallCaps("Choose 1 Item"));
            long keys = SMPCore.get().crates().keys(player.getUniqueId(), crate);
            ItemStack frame = Icon.of(Material.GRAY_STAINED_GLASS_PANE)
                .name(Text.of(Text.smallCaps(crate.crateName()), crate.color))
                .lore(
                    Text.of("With a ", Text.GRAY, Text.smallCaps(crate.keyName()), crate.color, " you can choose", Text.GRAY),
                    Text.of("which of the " + choices.size() + " you want.", Text.GRAY),
                    Component.empty(),
                    yourKeys(keys)
                ).build();
            for (int i = 0; i < getInventory().getSize(); i++) set(i, frame);
            for (int i = 0; i < choices.size(); i++) {
                Reward choice = choices.get(i);
                button(slot(i, choices.size(), 9), icon(choice, List.of()), e -> {
                    if (SMPCore.get().crates().open(player, crate, at, choice)) close(player);
                });
            }
        }
    }

    /** A random crate: its rewards with their chances in a gray frame, and the key that opens it under them. */
    static final class OpenMenu extends Menu {
        private boolean opened;

        OpenMenu(Player player, CrateType crate, Location at) {
            this(player, crate, at, crate.rewards(), width(crate.rewards().size()));
        }

        private OpenMenu(Player player, CrateType crate, Location at, List<Reward> rewards, int width) {
            super(rows(rewards.size(), width) + 2, Text.smallCaps("Get Random Item"));
            boolean key = SMPCore.get().crates().keys(player.getUniqueId(), crate) > 0;
            long total = crate.totalWeight();
            ItemStack frame = Icon.filler(Material.GRAY_STAINED_GLASS_PANE);
            for (int i = 0; i < getInventory().getSize(); i++) set(i, frame);
            for (int i = 0; i < rewards.size(); i++) {
                Reward reward = rewards.get(i);
                set(slot(i, rewards.size(), width), icon(reward, List.of(Text.of("Chance: ", Text.GRAY, chance(reward.weight(), total), Text.WHITE))));
            }
            Consumer<InventoryClickEvent> open = e -> {
                if (opened || !SMPCore.get().crates().open(player, crate, at)) return; // a double click opens one
                opened = true;
                close(player);
            };
            Component name = key ? Text.of("Open", crate.color) : Text.of("You need a " + crate.keyName(), Text.RED);
            button(getInventory().getSize() - 5, Icon.of(Material.TRIAL_KEY).name(name).build(), open);
        }
    }

    /** Hub menu opened by /crates (when no physical warp is set, or via /crates menu). */
    public static final class HubMenu extends Menu {
        public HubMenu(Player player) {
            this(player, CrateType.all());
        }

        private HubMenu(Player player, List<CrateType> crates) {
            super(Math.max(1, (crates.size() + 6) / 7) + 2, Text.smallCaps("Crates"));
            var keys = SMPCore.get().crates().allKeys(player.getUniqueId());
            for (int i = 0; i < crates.size(); i++) {
                CrateType crate = crates.get(i);
                ItemStack icon = Icon.of(crate.displayBlock)
                    .name(Text.of(Text.smallCaps(crate.crateName()), crate.color))
                    .lore(
                        Text.of("Keys: ", Text.WHITE, String.valueOf(keys.get(crate)), keys.get(crate) > 0 ? Text.ON : Text.OFF),
                        Component.empty(),
                        Text.of(crate.mode == CrateType.Mode.CHOOSE ? "Click to view & choose an item" : "Click to view", Text.GRAY)
                    ).build();
                button(slot(i, crates.size(), crates.size() <= 5 ? 0 : 7), icon, e -> SMPCore.get().crates().menu(player, crate, null));
            }
        }
    }

    private static Component yourKeys(long keys) {
        return Text.of("Your keys: ", Text.WHITE, String.valueOf(keys), keys > 0 ? Text.ON : Text.OFF);
    }

    /** A reward as one menu item: its first item, and the names of the others under it. */
    private static ItemStack icon(Reward reward, List<Component> lore) {
        List<ItemStack> items = reward.preview();
        ItemStack first = items.getFirst();
        if (items.size() == 1 && lore.isEmpty() && first.getType() != Material.SPAWNER) return first;
        Icon icon = Icon.of(first).hideMob();
        if (items.size() > 1) icon.name(Text.of(reward.label(), first.effectiveName().color() == null ? Text.WHITE : first.effectiveName().color()));
        return icon.lore(lore).build();
    }

    private static int rows(int count, int width) {
        return Math.max(1, (count + width - 1) / width);
    }

    /** How many rewards go in a row between the sides of the frame: 5 if that takes no more rows than 7. Too many for the frame take all 9. */
    static int width(int count) {
        if (count > 4 * 7) return 9;
        return rows(count, 5) == rows(count, 7) ? 5 : 7;
    }

    /**
     * The place of number i of count, from the menu's second row on. Rows of width are full but the
     * last, which is centered: an even number leaves the middle free. Width 0 is one row with gaps.
     */
    static int slot(int i, int count, int width) {
        if (width == 0) return 9 + 4 - (count - 1) + 2 * i;
        int row = i / width, inRow = Math.min(width, count - row * width), column = i % width;
        int slot = 4 - inRow / 2 + column + (inRow % 2 == 0 && column >= inRow / 2 ? 1 : 0);
        return 9 * (row + 1) + slot;
    }

    /** "12.5%", with as many decimals as a small chance needs. */
    static String chance(long weight, long total) {
        double percent = 100.0 * weight / total;
        return new java.math.BigDecimal(percent).round(new java.math.MathContext(percent >= 1 ? 3 : 2)).stripTrailingZeros().toPlainString() + "%";
    }
}
