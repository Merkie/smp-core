package tools.archers.smpcore.menu;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import tools.archers.smpcore.Text;

/** Builds menu items: Icon.of(Material.ANVIL).name("Refresh").lore("Click to refresh").build(). */
public final class Icon {
    private final ItemStack item;
    private final List<Component> lore = new ArrayList<>();
    /** One of the game's own skins on a head. Not on the item while it is edited: the server would look up at Mojang whose it is. */
    private final ResolvableProfile skin;

    private Icon(ItemStack item) {
        this.item = item;
        ResolvableProfile profile = item.getData(DataComponentTypes.PROFILE);
        skin = profile != null && profile.uuid() == null && profile.name() == null ? profile : null;
        if (skin != null) item.unsetData(DataComponentTypes.PROFILE);
        List<Component> existing = item.getItemMeta() == null ? null : item.getItemMeta().lore();
        if (existing != null) lore.addAll(existing);
    }

    public static Icon of(Material material) {
        return new Icon(new ItemStack(material));
    }

    /** Starts from a copy of an existing item, keeping its lore. */
    public static Icon of(ItemStack item) {
        return new Icon(item.clone());
    }

    /** A small-caps name in the accent color, as BagelSMP names its buttons. */
    public Icon name(String text) {
        return name(Text.of(Text.smallCaps(text), Text.accent()));
    }

    public Icon name(Component name) {
        item.editMeta(meta -> meta.displayName(name));
        return this;
    }

    /** Lore lines in white. */
    public Icon lore(String... lines) {
        for (String line : lines) lore.add(Text.of(line, Text.WHITE));
        return this;
    }

    public Icon lore(Component... lines) {
        lore.addAll(List.of(lines));
        return this;
    }

    public Icon lore(List<Component> lines) {
        lore.addAll(lines);
        return this;
    }

    public Icon amount(int amount) {
        item.setAmount(Math.max(1, Math.min(amount, item.getMaxStackSize())));
        return this;
    }

    /** The shine of an enchanted item, without an enchantment. */
    public Icon glint(boolean on) {
        if (on) item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        return this;
    }

    /**
     * Hides the mob that the game writes under a spawner, for menus that name it themselves. Only on
     * icons: a real spawner without that line wouldn't stack with the ones players have.
     */
    public Icon hideMob() {
        if (item.getType() == Material.SPAWNER) item.editMeta(meta -> meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP));
        return this;
    }

    public ItemStack build() {
        item.editMeta(this::finish);
        if (skin != null) item.setData(DataComponentTypes.PROFILE, skin);
        return item;
    }

    private void finish(ItemMeta meta) {
        meta.lore(lore.isEmpty() ? null : lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
    }

    public static ItemStack filler(Material pane) {
        return of(pane).name(Component.text(" ")).build();
    }
}
