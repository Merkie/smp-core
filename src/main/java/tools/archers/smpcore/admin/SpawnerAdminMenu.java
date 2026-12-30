package tools.archers.smpcore.admin;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.spawners.Spawners;

public final class SpawnerAdminMenu extends AdminMenu {
    public SpawnerAdminMenu(Player admin) {
        super(3, "Spawner Controls");
        Block block = admin.getTargetBlockExact(6);
        var spawner = SMPCore.get().spawners().at(block).orElse(null);
        if (spawner == null) {
            set(11, Icon.of(Material.BARRIER).name("Look at a shop spawner").build());
        } else {
            button(11, Icon.of(Material.SPAWNER).name(spawner.type().displayName())
                .lore("Stack: " + spawner.count(), "Rate: " + Spawners.formatRate(spawner.rate()), "Stored items: " + spawner.stored(), "Click to change stack size").build(), e ->
                SMPCore.get().prompt().ask(admin, "Stack Size", typed -> {
                    run(admin, "spawners", "count", typed, block.getWorld().getName(), String.valueOf(block.getX()), String.valueOf(block.getY()), String.valueOf(block.getZ()));
                    new SpawnerAdminMenu(admin).open(admin);
                }, () -> new SpawnerAdminMenu(admin).open(admin)));
            button(13, Icon.of(Material.CLOCK).name("Rate Multiplier")
                .lore("Currently: " + Spawners.formatRate(spawner.rate()), "Click to change (e.g. 1x, 10x, 100x)").build(), e ->
                SMPCore.get().prompt().ask(admin, "Rate (e.g. 10x)", typed -> {
                    run(admin, "spawners", "rate", typed, block.getWorld().getName(), String.valueOf(block.getX()), String.valueOf(block.getY()), String.valueOf(block.getZ()));
                    new SpawnerAdminMenu(admin).open(admin);
                }, () -> new SpawnerAdminMenu(admin).open(admin)));
        }
        button(15, Icon.of(Material.COMMAND_BLOCK).name("Spawner Workbench Dialog")
            .lore("Inspect live rates, spawn boosted", "spawners, and benchmark vs BagelSMP").build(), e -> AdminDialogs.openSpawners(admin));
        button(18, Buttons.back(), e -> new SetupMenu(admin).open(admin));
    }
}
