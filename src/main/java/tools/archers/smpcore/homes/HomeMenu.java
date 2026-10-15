package tools.archers.smpcore.homes;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.menu.Icon;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.menu.Buttons;

/** A home's settings, from right-clicking its bed or its dye in /homes: Rename at 11, Bed Color at 13, Set Respawn Point at 15. */
public final class HomeMenu extends Menu {
    public HomeMenu(Player player, Home home) {
        super(3, Text.smallCaps(home.title()));
        Homes homes = SMPCore.get().homes();
        button(11, item(Material.OAK_SIGN, "Rename", "Click to rename this home."), e -> SMPCore.get().prompt().ask(player, "Set home name", typed -> {
            if (typed.length() > 16) {
                player.sendMessage(Text.error("Home names can be up to 16 characters."));
            } else {
                homes.rename(home, typed);
                player.sendMessage(Text.of("Home ", Text.GRAY, String.valueOf(home.slot()), Text.NAME, " renamed.", Text.GRAY));
            }
            reopen(player, home);
        }, () -> reopen(player, home)));
        button(13, item(home.bedMaterial(), "Bed Color", "Click to cycle."), e -> new HomeMenu(player, homes.cycleColor(home)).open(player));
        button(15, item(Material.COMPASS, "Set Respawn Point", home.respawn() ? "Currently your respawn point." : "Respawn at this bed when you die."), e -> {
            if (home.respawn()) return;
            homes.setRespawn(home);
            player.sendMessage(Text.of("Respawn point set.", Text.GRAY));
            reopen(player, home);
        });
        button(18, Buttons.back(), e -> new HomesMenu(player).open(player));
    }

    private static ItemStack item(Material icon, String name, String lore) {
        return Icon.of(icon).name(Text.of(Text.smallCaps(name), Text.NAME)).lore(Text.of(lore, Text.GRAY)).build();
    }

    private static void reopen(Player player, Home home) {
        SMPCore.get().homes().get(home.owner(), home.slot()).ifPresent(now -> new HomeMenu(player, now).open(player));
    }

    /** Someone else's home bed: the owner's head in the middle. */
    public static final class Visitor extends Menu {
        private static final TextColor PLAYER_GRAY = TextColor.color(0xB5B4B9);

        public Visitor(Player player, Home home) {
            super(3, Text.smallCaps(Bukkit.getOfflinePlayer(home.owner()).getName() + "'s Home"));
            OfflinePlayer owner = Bukkit.getOfflinePlayer(home.owner());
            ItemStack head = Icon.of(Material.PLAYER_HEAD).name(Text.of(owner.getName(), PLAYER_GRAY))
                .lore(Text.of("This bed is " + owner.getName() + "'s home.", Text.GRAY)).build();
            head.editMeta(SkullMeta.class, meta -> meta.setOwningPlayer(owner));
            set(13, head);
        }
    }
}
