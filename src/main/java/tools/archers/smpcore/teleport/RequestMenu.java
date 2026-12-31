package tools.archers.smpcore.teleport;

import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import tools.archers.smpcore.Brand;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Buttons;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;

/**
 * BagelSMP's "Confirm Request", shown before sending or accepting a teleport request: Cancel at 10,
 * where the other player is (12), their head (13), the region and ping (14), Confirm at 16.
 */
public final class RequestMenu extends Menu {
    public RequestMenu(Player viewer, Player other, Consumer<Player> onConfirm) {
        super(3, Text.smallCaps("Confirm Request"));
        button(10, Buttons.cancel().lore("Click to cancel").build(), e -> close(viewer));
        set(12, location(other));
        ItemStack head = Icon.of(Material.PLAYER_HEAD).name("Player").lore(Text.of(other.getName(), Text.GRAY)).build();
        head.editMeta(SkullMeta.class, meta -> meta.setOwningPlayer(other));
        set(13, head);
        set(14, Icon.of(Material.FEATHER).name("Region").lore(Brand.region(viewer)).build());
        button(16, Buttons.confirm().lore("Click to confirm").build(), e -> {
            close(viewer);
            onConfirm.accept(viewer);
        });
    }

    /** The other player's dimension, or the AFK area. */
    private static ItemStack location(Player other) {
        Material icon;
        String where;
        if (SMPCore.get().afk().contains(other)) {
            icon = tools.archers.smpcore.Names.get().afkIcon();
            where = "AFK Area";
        } else if (other.getWorld().getEnvironment() == World.Environment.NETHER) {
            icon = Material.NETHERRACK;
            where = "Nether";
        } else if (other.getWorld().getEnvironment() == World.Environment.THE_END) {
            icon = Material.END_STONE;
            where = "End";
        } else {
            icon = Material.GRASS_BLOCK;
            where = "Overworld";
        }
        return Icon.of(icon).name("Location").lore(Text.of(where, Text.GRAY)).build();
    }
}
