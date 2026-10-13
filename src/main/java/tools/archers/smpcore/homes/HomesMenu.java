package tools.archers.smpcore.homes;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/**
 * /home and /homes: BagelSMP's five home slots. Beds at 12-16 teleport, dyes at 21-25 open each
 * home's settings. An empty slot starts /sethome; a + slot says it needs the + rank.
 */
public final class HomesMenu extends Menu {
    public HomesMenu(Player player) {
        super(4, Text.smallCaps("Homes"));
        Homes homes = SMPCore.get().homes();
        List<Home> mine = homes.of(player.getUniqueId());
        int limit = homes.limit(player);
        for (int slot = 1; slot <= Homes.SLOTS; slot++) {
            int n = slot;
            Home home = mine.stream().filter(h -> h.slot() == n).findFirst().orElse(null);
            if (home != null) {
                button(11 + slot, Icon.of(home.bedMaterial()).name(home.label()).lore("Click to teleport to your home").build(), e -> {
                    close(player);
                    homes.teleport(player, home);
                });
                button(20 + slot, Icon.of(Home.dye(home.color())).name(home.label()).lore("Click to open home settings").build(),
                    e -> new HomeMenu(player, home).open(player));
            } else if (slot <= limit) {
                for (int at : new int[] {11 + slot, 20 + slot}) {
                    button(at, Icon.of(at < 20 ? Material.LIGHT_GRAY_BED : Material.GRAY_DYE).name(Text.of(Text.smallCaps("No Home Set"), Text.GRAY))
                        .lore("Click to create a home").build(), e -> {
                        close(player);
                        SMPCore.later(() -> homes.startSetHome(player, n));
                    });
                }
            } else {
                for (int at : new int[] {11 + slot, 20 + slot}) {
                    button(at, Icon.of(at < 20 ? Material.RED_BED : Material.RED_DYE).name(Text.of(Text.smallCaps("No Permission"), Text.RED))
                        .lore(Text.of("You need ", Text.WHITE).append(SMPCore.get().brand().plus()).append(Text.of(" for this home.", Text.WHITE))).build(),
                        e -> player.sendMessage(Homes.needPlus()));
                }
            }
        }
    }
}
