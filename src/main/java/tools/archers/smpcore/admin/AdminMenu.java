package tools.archers.smpcore.admin;

import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Menu;

/** Permission checks also cover menus left open when an admin loses access. */
public abstract class AdminMenu extends Menu {
    protected AdminMenu(int rows, String title) { super(rows, Text.smallCaps(title)); }

    @Override
    public boolean canUse(Player player) { return player.hasPermission("smpcore.admin"); }

    static void run(Player player, String... args) {
        SMPCore.get().getCommand("smp").execute(player, "smp", args);
    }
}
