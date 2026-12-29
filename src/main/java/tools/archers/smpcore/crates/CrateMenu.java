package tools.archers.smpcore.crates;

import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/**
 * BagelSMP's "Choose 1 Item" crate menu (3 rows) and the /crates hub menu.
 * Players pick the exact item they want; nothing is random.
 */
public final class CrateMenu {
    private CrateMenu() {}

    /** Choice screen for one crate: gray frame showing crate info + key count, choices in the middle row. */
    public static final class ChooseMenu extends Menu {
        public ChooseMenu(Player player, CrateType crate, Location crateBlock) {
            super(3, Text.smallCaps("Choose 1 Item"));
            Crates crates = SMPCore.get().crates();
            long keys = crates.keys(player.getUniqueId(), crate);
            List<CrateType.Choice> choices = crate.choices();

            ItemStack frame = Icon.of(Material.GRAY_STAINED_GLASS_PANE)
                .name(Text.of(Text.smallCaps(crate.crateName()), crate.color))
                .lore(
                    Text.of("With a ", Text.GRAY, Text.smallCaps(crate.keyName()), crate.color, " you can choose", Text.GRAY),
                    Text.of("which of the " + choices.size() + " you want.", Text.GRAY),
                    Component.empty(),
                    Text.of("Your keys: ", Text.WHITE, String.valueOf(keys), keys > 0 ? Text.ON : Text.OFF)
                ).build();
            for (int i = 0; i < 27; i++) set(i, frame);

            for (CrateType.Choice choice : choices) {
                button(choice.slot(), choice.preview(), e -> {
                    if (!crates.takeKeys(player.getUniqueId(), crate, 1)) {
                        player.sendMessage(Text.error("You need a " + crate.keyName() + " to open this crate."));
                        return;
                    }
                    player.closeInventory();
                    CrateAnimation.play(player, crate, crateBlock, choice.label(), choice.create().get());
                });
            }
        }
    }

    /** Hub menu opened by /crates (when no physical warp is set, or via /crates menu). */
    public static final class HubMenu extends Menu {
        public HubMenu(Player player) {
            super(3, Text.smallCaps("Crates"));
            Crates crates = SMPCore.get().crates();
            int[] slots = {10, 12, 14, 16};
            CrateType[] types = CrateType.values();
            for (int i = 0; i < types.length; i++) {
                CrateType crate = types[i];
                long keys = crates.keys(player.getUniqueId(), crate);
                ItemStack icon = Icon.of(crate.displayBlock)
                    .name(Text.of(Text.smallCaps(crate.crateName()), crate.color))
                    .lore(
                        Text.of("Keys: ", Text.WHITE, String.valueOf(keys), keys > 0 ? Text.ON : Text.OFF),
                        Component.empty(),
                        Text.of("Click to view & choose an item", Text.GRAY)
                    ).build();
                button(slots[i], icon, e -> new ChooseMenu(player, crate, null).open(player));
            }
        }
    }
}
