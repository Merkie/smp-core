package tools.archers.smpcore.shop;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import tools.archers.smpcore.SMPCore;

/**
 * Makes shop spawners work for everyone. Vanilla only applies a spawner item's mob when an operator
 * places it, so the mob is set here. With spawners.silk-touch on, mining a spawner with Silk Touch
 * drops it with its mob, so a bought spawner can be moved.
 */
public final class Spawners implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        ItemStack item = event.getItemInHand();
        if (item.getType() != Material.SPAWNER || !(item.getItemMeta() instanceof BlockStateMeta meta) || !meta.hasBlockState()) return;
        if (!(meta.getBlockState() instanceof CreatureSpawner from) || from.getSpawnedType() == null) return;
        if (!(event.getBlockPlaced().getState() instanceof CreatureSpawner placed)) return;
        placed.setSpawnedType(from.getSpawnedType());
        placed.update();
    }

    // MONITOR: drop only once no other plugin can cancel the break
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.SPAWNER || event.getPlayer().getGameMode() == GameMode.CREATIVE
            || !SMPCore.get().getConfig().getBoolean("spawners.silk-touch", true)) return;
        if (!event.getPlayer().getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)) return;
        if (!(block.getState() instanceof CreatureSpawner spawner) || spawner.getSpawnedType() == null) return;
        event.setExpToDrop(0);
        block.getWorld().dropItemNaturally(block.getLocation().toCenterLocation(), SMPCore.get().shop().spawner(spawner.getSpawnedType()));
    }
}
