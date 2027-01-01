package tools.archers.smpcore.world;

import org.bukkit.World;
import org.bukkit.entity.Player;
import tools.archers.smpcore.Brand;
import tools.archers.smpcore.Online;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/** /rtp: Overworld at 11, Nether at 13, End at 15, with how many players are in each. */
public final class RtpMenu extends Menu {
    public RtpMenu(Player player) {
        super(3, Text.smallCaps("Random Teleport"));
        RandomTeleport rtp = SMPCore.get().rtp();
        int slot = 11;
        for (RandomTeleport.Dimension dimension : RandomTeleport.Dimension.values()) {
            World world = rtp.world(dimension).orElse(null);
            if (world != null) {
                button(slot, Icon.of(dimension.icon).name(dimension.label())
                    .lore("Click to randomly teleport", "")
                    .lore(Text.of("Players (", Text.GRAY, String.valueOf(Online.count(player, world.getPlayers())), Text.NAME, ")", Text.GRAY),
                        Brand.region(player))
                    .build(), e -> {
                    close(player);
                    rtp.teleport(player, dimension);
                });
            }
            slot += 2;
        }
    }
}
