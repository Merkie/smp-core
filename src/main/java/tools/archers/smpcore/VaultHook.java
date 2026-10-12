package tools.archers.smpcore;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.plugin.ServicePriority;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.economy.VaultEconomy;

/** Kept apart from SMPCore so Vault's classes are only loaded when Vault is installed. */
final class VaultHook {
    private VaultHook() {}

    static void register(SMPCore plugin, Accounts accounts) {
        plugin.getServer().getServicesManager().register(Economy.class, new VaultEconomy(accounts), plugin, ServicePriority.Highest);
    }
}
