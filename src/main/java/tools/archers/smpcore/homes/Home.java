package tools.archers.smpcore.homes;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import tools.archers.smpcore.Text;

/** One of a player's homes: the bed at (x, y, z) is its foot half. name is null until renamed. */
public record Home(UUID owner, int slot, String name, String world, int x, int y, int z, DyeColor color, boolean respawn) {
    /** The bed's foot block, or null if its world isn't loaded. */
    public Block foot() {
        World w = Bukkit.getWorld(world);
        return w == null ? null : w.getBlockAt(x, y, z);
    }

    /** Whether this is the home with the number or name that somebody typed. */
    public boolean isCalled(String typed) {
        return typed.equals(String.valueOf(slot)) || typed.equalsIgnoreCase(name);
    }

    /** "Home 1" or "Base", as the home's menu title. */
    public String title() {
        return name != null ? name : "Home " + slot;
    }

    /** "ʜᴏᴍᴇ 1 Base", as the homes menu names it. */
    public Component label() {
        Component label = Text.of(Text.smallCaps("Home " + slot), Text.NAME);
        return name == null ? label : label.append(Text.of(" ", Text.WHITE, name, Text.NAME));
    }

    public Material bedMaterial() {
        return bed(color);
    }

    public static Material bed(DyeColor color) {
        return Material.valueOf(color.name() + "_BED");
    }

    public static Material dye(DyeColor color) {
        return Material.valueOf(color.name() + "_DYE");
    }
}
