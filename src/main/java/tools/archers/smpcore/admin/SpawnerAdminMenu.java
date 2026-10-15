package tools.archers.smpcore.admin;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;

public final class SpawnerAdminMenu extends AdminMenu {
    public SpawnerAdminMenu(Player admin) {
        super(3, "Spawner Controls");
        Block block = admin.getTargetBlockExact(6);
        var spawner = SMPCore.get().spawners().at(block).orElse(null);
        if (spawner == null) {
            set(13, Icon.of(Material.BARRIER).name("Look at a shop spawner").build());
        } else {
            button(13, Icon.of(Material.SPAWNER).name(spawner.mobName()).lore("Stack: " + spawner.count(), "Stored items: " + spawner.stored(), "Click to change the stack size").build(), e ->
                SMPCore.get().prompt().ask(admin, "Stack Size", typed -> {
                    run(admin, "spawners", "count", typed, block.getWorld().getName(), String.valueOf(block.getX()), String.valueOf(block.getY()), String.valueOf(block.getZ()));
                    new SetupMenu(admin).open(admin);
                }, () -> new SetupMenu(admin).open(admin)));
        }
        button(18, Buttons.back(), e -> new SetupMenu(admin).open(admin));
    }
}
