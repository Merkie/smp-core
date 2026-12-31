package tools.archers.smpcore.homes;

import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/**
 * /home and /homes: the home slots (BagelSMP has five), centered, or to the right of a team home as
 * on BagelSMP. Beds in the second row teleport, dyes under them open each home's settings. An empty
 * slot starts /sethome; a + slot says it needs the + rank, also when a home is still in it.
 */
public final class HomesMenu extends Menu {
    public HomesMenu(Player player) {
        super(4, Text.smallCaps("Homes"));
        Homes homes = SMPCore.get().homes();
        List<Home> mine = homes.of(player.getUniqueId());
        int limit = homes.limit(player);
        var team = SMPCore.get().teams().teamOf(player.getUniqueId());
        boolean shared = team != null && SMPCore.get().teams().homes().get(team).isPresent();
        int slots = homes.slots();
        if (shared) {
            int column = slots <= 5 ? 1 : 0;
            button(9 + column, Icon.of(Material.WHITE_BED).name("Team Home").lore("Click to teleport to your team home").build(), e -> {
                close(player);
                SMPCore.get().teams().homes().teleport(player);
            });
            button(18 + column, Icon.of(Material.WHITE_BANNER).name("Team Settings").lore("Click to manage your team").build(), e -> new tools.archers.smpcore.teams.TeamManageMenu(player).open(player));
        }
        for (int slot = 1; slot <= slots; slot++) {
            int n = slot;
            int bed = 9 + column(slot, slots, shared), dye = bed + 9;
            Home home = mine.stream().filter(h -> h.slot() == n).findFirst().orElse(null);
            Component needsPlus = Text.of("You need ", Text.WHITE).append(SMPCore.get().brand().plus()).append(Text.of(" for this home.", Text.WHITE));
            if (home != null) {
                if (slot > limit) button(bed, Icon.of(home.bedMaterial()).name(home.label()).lore(needsPlus).build(), e -> player.sendMessage(Homes.needPlus()));
                else button(bed, Icon.of(home.bedMaterial()).name(home.label()).lore("Click to teleport to your home").build(), e -> {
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
                        .lore(needsPlus).build(),
                        e -> player.sendMessage(Homes.needPlus()));
                }
            }
        }
    }

    /** The column (0-8) of a home slot: centered, with a gap in the middle for an even number, or right of the team home. */
    static int column(int slot, int slots, boolean shared) {
        if (shared) return slots <= 5 ? 2 + slot : 8 - slots + slot;
        return 4 - slots / 2 + (slot - 1) + (slots % 2 == 0 && slot > slots / 2 ? 1 : 0);
    }
}
