package tools.archers.smpcore.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import net.milkbowl.vault.economy.AbstractEconomy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.milkbowl.vault.economy.EconomyResponse.ResponseType;
import org.bukkit.OfflinePlayer;
import tools.archers.smpcore.Money;

/** Exposes SMPCore balances to other plugins through Vault. Banks aren't supported. */
public final class VaultEconomy extends AbstractEconomy {
    private final Accounts accounts;

    public VaultEconomy(Accounts accounts) {
        this.accounts = accounts;
    }

    private static long cents(double amount) {
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("Amount must be finite");
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.DOWN).movePointRight(2).longValueExact();
    }

    private static double dollars(long cents) {
        return cents / 100.0;
    }

    private UUID uuid(OfflinePlayer player) {
        if (!accounts.exists(player.getUniqueId())) accounts.create(player.getUniqueId(), player.getName());
        return player.getUniqueId();
    }

    private UUID uuid(String name) {
        return accounts.find(name).map(Accounts.Account::uuid).orElse(null);
    }

    @Override public boolean isEnabled() { return true; }
    @Override public String getName() { return "SMPCore"; }
    @Override public boolean hasBankSupport() { return false; }
    @Override public int fractionalDigits() { return 2; }
    @Override public String format(double amount) { return Money.brief(cents(amount)); }
    @Override public String currencyNamePlural() { return "dollars"; }
    @Override public String currencyNameSingular() { return "dollar"; }

    @Override public boolean hasAccount(OfflinePlayer player) { return accounts.exists(player.getUniqueId()); }
    @Override public boolean hasAccount(OfflinePlayer player, String world) { return hasAccount(player); }
    @Override public boolean hasAccount(String name) { return uuid(name) != null; }
    @Override public boolean hasAccount(String name, String world) { return hasAccount(name); }

    @Override public double getBalance(OfflinePlayer player) { return dollars(accounts.balance(player.getUniqueId())); }
    @Override public double getBalance(OfflinePlayer player, String world) { return getBalance(player); }
    @Override public double getBalance(String name) { UUID id = uuid(name); return id == null ? 0 : dollars(accounts.balance(id)); }
    @Override public double getBalance(String name, String world) { return getBalance(name); }

    @Override public boolean has(OfflinePlayer player, double amount) { return accounts.balance(player.getUniqueId()) >= cents(amount); }
    @Override public boolean has(OfflinePlayer player, String world, double amount) { return has(player, amount); }
    @Override public boolean has(String name, double amount) { UUID id = uuid(name); return id != null && accounts.balance(id) >= cents(amount); }
    @Override public boolean has(String name, String world, double amount) { return has(name, amount); }

    @Override
    public EconomyResponse withdrawPlayer(OfflinePlayer player, double amount) {
        return withdraw(uuid(player), amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(String name, double amount) {
        return withdraw(uuid(name), amount);
    }

    private EconomyResponse withdraw(UUID id, double amount) {
        if (id == null) return new EconomyResponse(0, 0, ResponseType.FAILURE, "No such account");
        if (amount < 0) return new EconomyResponse(0, dollars(accounts.balance(id)), ResponseType.FAILURE, "Negative amount");
        try {
            boolean ok = accounts.withdraw(id, cents(amount));
            return new EconomyResponse(ok ? amount : 0, dollars(accounts.balance(id)), ok ? ResponseType.SUCCESS : ResponseType.FAILURE, ok ? null : "Insufficient funds");
        } catch (IllegalArgumentException | ArithmeticException e) {
            return new EconomyResponse(0, dollars(accounts.balance(id)), ResponseType.FAILURE, "Invalid or excessive amount");
        }
    }

    @Override public EconomyResponse withdrawPlayer(OfflinePlayer player, String world, double amount) { return withdrawPlayer(player, amount); }
    @Override public EconomyResponse withdrawPlayer(String name, String world, double amount) { return withdrawPlayer(name, amount); }

    @Override
    public EconomyResponse depositPlayer(OfflinePlayer player, double amount) {
        return deposit(uuid(player), amount);
    }

    @Override
    public EconomyResponse depositPlayer(String name, double amount) {
        return deposit(uuid(name), amount);
    }

    private EconomyResponse deposit(UUID id, double amount) {
        if (id == null) return new EconomyResponse(0, 0, ResponseType.FAILURE, "No such account");
        if (amount < 0) return new EconomyResponse(0, dollars(accounts.balance(id)), ResponseType.FAILURE, "Negative amount");
        try { accounts.deposit(id, cents(amount)); }
        catch (IllegalArgumentException | ArithmeticException e) {
            return new EconomyResponse(0, dollars(accounts.balance(id)), ResponseType.FAILURE, "Invalid or excessive amount");
        }
        return new EconomyResponse(amount, dollars(accounts.balance(id)), ResponseType.SUCCESS, null);
    }

    @Override public EconomyResponse depositPlayer(OfflinePlayer player, String world, double amount) { return depositPlayer(player, amount); }
    @Override public EconomyResponse depositPlayer(String name, String world, double amount) { return depositPlayer(name, amount); }

    @Override public boolean createPlayerAccount(OfflinePlayer player) { uuid(player); return true; }
    @Override public boolean createPlayerAccount(OfflinePlayer player, String world) { return createPlayerAccount(player); }
    @Override public boolean createPlayerAccount(String name) { return hasAccount(name); }
    @Override public boolean createPlayerAccount(String name, String world) { return createPlayerAccount(name); }

    private static EconomyResponse noBanks() {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "SMPCore has no banks");
    }

    @Override public EconomyResponse createBank(String name, String player) { return noBanks(); }
    @Override public EconomyResponse deleteBank(String name) { return noBanks(); }
    @Override public EconomyResponse bankBalance(String name) { return noBanks(); }
    @Override public EconomyResponse bankHas(String name, double amount) { return noBanks(); }
    @Override public EconomyResponse bankWithdraw(String name, double amount) { return noBanks(); }
    @Override public EconomyResponse bankDeposit(String name, double amount) { return noBanks(); }
    @Override public EconomyResponse isBankOwner(String name, String player) { return noBanks(); }
    @Override public EconomyResponse isBankMember(String name, String player) { return noBanks(); }
    @Override public List<String> getBanks() { return List.of(); }
}
