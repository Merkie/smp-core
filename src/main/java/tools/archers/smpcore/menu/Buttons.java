package tools.archers.smpcore.menu;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.catalog.Group;

/** The controls BagelSMP repeats across menus. */
public final class Buttons {
    public static final int PAGE_SIZE = 45;
    /** BagelSMP's fixed button colors, which don't follow the theme. */
    public static final TextColor BACK_RED = TextColor.color(0xE00202);
    public static final TextColor CANCEL_RED = TextColor.color(0xFD0100);
    public static final TextColor CONFIRM_GREEN = TextColor.color(0x01FC01);

    private Buttons() {}

    public static ItemStack back() {
        return Icon.of(Material.RED_STAINED_GLASS_PANE).name(Text.of(Text.smallCaps("Back"), BACK_RED)).lore("Click to return").build();
    }

    /** A red Cancel pane; add its lore. */
    public static Icon cancel() {
        return Icon.of(Material.RED_STAINED_GLASS_PANE).name(Text.of(Text.smallCaps("Cancel"), CANCEL_RED));
    }

    /** A lime Confirm pane; add its lore. */
    public static Icon confirm() {
        return Icon.of(Material.LIME_STAINED_GLASS_PANE).name(Text.of(Text.smallCaps("Confirm"), CONFIRM_GREEN));
    }

    public static ItemStack previous() {
        return Icon.of(Material.ARROW).name("Previous Page").lore("Click to view previous page").build();
    }

    public static ItemStack next() {
        return Icon.of(Material.ARROW).name("Next Page").lore("Click to view next page").build();
    }

    /** The order menus word their arrows differently from the others. */
    public static ItemStack previousOrders() {
        return Icon.of(Material.ARROW).name("Previous").lore("Click to go to the previous page").build();
    }

    public static ItemStack nextOrders() {
        return Icon.of(Material.ARROW).name("Next").lore("Click to go to the next page").build();
    }

    public static ItemStack refresh(Material icon, String title) {
        return Icon.of(icon).name(title).lore("Click to refresh").build();
    }

    public static ItemStack search() {
        return Icon.of(Material.OAK_SIGN).name("Search").lore("Click to search").build();
    }

    /** A cycling option button: the selected option is "● Name" in the accent color, the rest "○ Name". */
    public static ItemStack options(Material icon, String title, List<String> labels, int selected) {
        List<Component> lore = new ArrayList<>();
        for (int i = 0; i < labels.size(); i++) {
            lore.add(i == selected ? Text.of("● " + labels.get(i), Text.accent()) : Text.of("○ " + labels.get(i), Text.WHITE));
        }
        return Icon.of(icon).name(title).lore(lore).build();
    }

    public static ItemStack filter(Material icon, Group selected) {
        return filter(icon, selected, "All");
    }

    /** all: what the menu calls no filter, "All" or "All Items". */
    public static ItemStack filter(Material icon, Group selected, String all) {
        List<String> labels = new ArrayList<>();
        for (Group group : Group.values()) labels.add(group == Group.ALL ? all : group.label);
        return options(icon, "Filter", labels, selected.ordinal());
    }

    /** Left-click moves to the next option, right-click to the previous one. */
    public static int cycle(InventoryClickEvent event, int current, int count) {
        return Math.floorMod(current + (event.isRightClick() ? -1 : 1), count);
    }

    public static int pages(int items) {
        return (int) Math.max(1, ((long) items + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    public static int page(int requested, int items) { return Math.max(0, Math.min(requested, pages(items) - 1)); }

    /** A 21-character progress bar of strikethrough spaces, filled from the left. */
    public static Component bar(double fraction) {
        int filled = (int) Math.floor(Math.max(0, Math.min(1, fraction)) * 21);
        Component bar = Component.empty();
        for (int i = 0; i < 21; i++) {
            bar = bar.append(Component.text(" ", i < filled ? Text.MONEY : Text.WHITE).decorate(TextDecoration.STRIKETHROUGH));
        }
        return bar.decoration(TextDecoration.ITALIC, false);
    }
}
