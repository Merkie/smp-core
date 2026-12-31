package tools.archers.smpcore.sell;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCreativeInventoryAction;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetCursorItem;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPlayerInventory;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import tools.archers.smpcore.Money;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.homes.Homes;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.settings.Setting;

/**
 * BagelSMP's "Worth: $X" line at the bottom of item tooltips: the stack's /sell value at the player's
 * multipliers. It is added only to the item packets each player receives, so real items never change.
 * SMPCore's own menu buttons are left alone; storage slots and the player's inventory get it. Needs
 * PacketEvents. Runs on network threads, so it only reads thread-safe state.
 */
public final class WorthDisplay implements PacketListener, Listener {
    /** Marks a tooltip line we added, so a creative-mode client sending the item back can't keep it. */
    private static final NamespacedKey MARK = new NamespacedKey("smpcore", "worth_line");

    public static void register(SMPCore plugin) {
        WorthDisplay display = new WorthDisplay();
        PacketEvents.getAPI().getEventManager().registerListener(display, PacketListenerPriority.NORMAL);
        plugin.getServer().getPluginManager().registerEvents(display, plugin);
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (!(event.getPlayer() instanceof Player player) || !wanted(player)) return;
        try {
            if (event.getPacketType() == PacketType.Play.Server.WINDOW_ITEMS) {
                WrapperPlayServerWindowItems packet = new WrapperPlayServerWindowItems(event);
                List<com.github.retrooper.packetevents.protocol.item.ItemStack> items = new ArrayList<>(packet.getItems());
                boolean changed = false;
                for (int slot = 0; slot < items.size(); slot++) {
                    if (!shows(player, packet.getWindowId(), slot)) continue;
                    var decorated = decorate(player, items.get(slot));
                    if (decorated == null) continue;
                    items.set(slot, decorated);
                    changed = true;
                }
                var carried = decorate(player, packet.getCarriedItem().orElse(null));
                if (carried != null) packet.setCarriedItem(carried);
                if (changed) packet.setItems(items);
                if (changed || carried != null) event.markForReEncode(true);
            } else if (event.getPacketType() == PacketType.Play.Server.SET_SLOT) {
                WrapperPlayServerSetSlot packet = new WrapperPlayServerSetSlot(event);
                if (packet.getWindowId() == -1 || !shows(player, packet.getWindowId(), packet.getSlot())) return;
                var decorated = decorate(player, packet.getItem());
                if (decorated == null) return;
                packet.setItem(decorated);
                event.markForReEncode(true);
            } else if (event.getPacketType() == PacketType.Play.Server.SET_CURSOR_ITEM) {
                // An item is put down the way it looks in the hand, and the server only corrects what differs
                WrapperPlayServerSetCursorItem packet = new WrapperPlayServerSetCursorItem(event);
                var decorated = decorate(player, packet.getStack());
                if (decorated == null) return;
                packet.setStack(decorated);
                event.markForReEncode(true);
            } else if (event.getPacketType() == PacketType.Play.Server.SET_PLAYER_INVENTORY) {
                WrapperPlayServerSetPlayerInventory packet = new WrapperPlayServerSetPlayerInventory(event);
                var decorated = decorate(player, packet.getStack());
                if (decorated == null) return;
                packet.setStack(decorated);
                event.markForReEncode(true);
            }
        } catch (RuntimeException e) {
            // Leave the packet as it was rather than break the player's inventory
            SMPCore.get().getLogger().fine("Worth display skipped a packet: " + e);
        }
    }

    /** Strips our line from items a creative-mode client sends back, so it never reaches a real item. */
    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.CREATIVE_INVENTORY_ACTION) return;
        WrapperPlayClientCreativeInventoryAction packet = new WrapperPlayClientCreativeInventoryAction(event);
        if (packet.getItemStack() == null || packet.getItemStack().isEmpty()) return;
        ItemStack item = SpigotConversionUtil.toBukkitItemStack(packet.getItemStack());
        if (item.getItemMeta() == null || !item.getItemMeta().getPersistentDataContainer().has(MARK)) return;
        item.editMeta(meta -> {
            List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
            if (!lore.isEmpty()) lore.removeLast();
            meta.lore(lore.isEmpty() ? null : lore);
            meta.getPersistentDataContainer().remove(MARK);
        });
        packet.setItemStack(SpigotConversionUtil.fromBukkitItemStack(item));
        event.markForReEncode(true);
    }

    private static boolean wanted(Player player) {
        return player.getGameMode() != GameMode.CREATIVE && SMPCore.get().settings().on(player, Setting.WORTH_DISPLAY);
    }

    /** Window 0 is the player's inventory. In an SMPCore menu, only storage slots and the player's own inventory below it. */
    private static boolean shows(Player player, int window, int slot) {
        if (window == 0) return true;
        Inventory top = player.getOpenInventory().getTopInventory();
        return !(top.getHolder(false) instanceof Menu menu) || slot >= top.getSize() || menu.showsWorth(slot);
    }

    /** The item with a "Worth: $X" line added, or null to leave it as it is. */
    private static com.github.retrooper.packetevents.protocol.item.ItemStack decorate(Player player,
                                                                                    com.github.retrooper.packetevents.protocol.item.ItemStack packetItem) {
        if (packetItem == null || packetItem.isEmpty()) return null;
        ItemStack item = SpigotConversionUtil.toBukkitItemStack(packetItem);
        if (Homes.isHomeBed(item)) return null;
        long worth = SMPCore.get().sell().worth(player.getUniqueId(), item);
        if (worth <= 0) return null;
        item.editMeta(meta -> {
            List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
            lore.add(Text.of("Worth: ", Text.GRAY, Money.brief(worth), Text.MONEY));
            meta.lore(lore);
            meta.getPersistentDataContainer().set(MARK, PersistentDataType.BYTE, (byte) 1);
        });
        return SpigotConversionUtil.fromBukkitItemStack(item);
    }

    /** Creative clients get plain items; resend the inventory when the mode changes. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        SMPCore.later(event.getPlayer()::updateInventory);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        SMPCore.later(event.getPlayer()::updateInventory);
    }
}
