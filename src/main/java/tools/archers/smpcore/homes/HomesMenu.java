package tools.archers.smpcore.homes;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/**
 * /home and /homes: BagelSMP's five home slots, centered since there are no team homes (Bagel has
 * one at 10/19 and shifts these right). Beds at 11-15 teleport, dyes at 20-24 open each home's
 * settings. An empty slot starts /sethome; a + slot says it needs the + rank.
 */
public final class HomesMenu extends Menu {
    public HomesMenu(Player player) {
        super(4, Text.smallCaps("Homes"));
        Homes homes = SMPCore.get().homes();
        List<Home> mine = homes.of(player.getUniqueId());
        int limit = homes.limit(player);
        var team = SMPCore.get().teams().teamOf(player.getUniqueId());
        boolean shared = team != null && SMPCore.get().teams().homes().get(team).isPresent();
        if (shared) {
            button(10, Icon.of(Material.WHITE_BED).name("Team Home").lore("Click to teleport to your team home").build(), e -> {
                close(player);
                SMPCore.get().teams().homes().teleport(player);
            });
            button(19, Icon.of(Material.WHITE_BANNER).name("Team Settings").lore("Click to manage your team").build(), e -> new tools.archers.smpcore.teams.TeamManageMenu(player).open(player));
        }
        for (int slot = 1; slot <= Homes.SLOTS; slot++) {
            int n = slot;
            int bed = (shared ? 11 : 10) + slot, dye = (shared ? 20 : 19) + slot;
            Home home = mine.stream().filter(h -> h.slot() == n).findFirst().orElse(null);
            if (home != null) {
                button(bed, Icon.of(home.bedMaterial()).name(home.label()).lore("Click to teleport to your home").build(), e -> {
                    close(player);
                    homes.teleport(player, home);
                });
                button(dye, Icon.of(Home.dye(home.color())).name(home.label()).lore("Click to open home settings").build(),
                    e -> new HomeMenu(player, home).open(player));
            } else if (slot <= limit) {
                for (int at : new int[] {bed, dye}) {
                    button(at, Icon.of(at == bed ? Material.LIGHT_GRAY_BED : Material.GRAY_DYE).name(Text.of(Text.smallCaps("No Home Set"), Text.GRAY))
                        .lore("Click to create a home").build(), e -> {
                        close(player);
                        SMPCore.later(() -> homes.startSetHome(player, n));
                    });
                }
            } else {
                for (int at : new int[] {bed, dye}) {
                    button(at, Icon.of(at == bed ? Material.RED_BED : Material.RED_DYE).name(Text.of(Text.smallCaps("No Permission"), Text.RED))
                        .lore(Text.of("You need ", Text.WHITE).append(SMPCore.get().brand().plus()).append(Text.of(" for this home.", Text.WHITE))).build(),
                        e -> player.sendMessage(Homes.needPlus()));
                }
            }
        }
    }
}
