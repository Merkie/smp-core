package tools.archers.smpcore;

import java.io.File;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import tools.archers.smpcore.auction.AuctionHouse;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.menu.MenuListener;
import tools.archers.smpcore.orders.Orders;
import tools.archers.smpcore.sell.SellService;
import tools.archers.smpcore.sell.Tiers;
import tools.archers.smpcore.sell.WorthDisplay;
import tools.archers.smpcore.settings.SettingEffects;
import tools.archers.smpcore.settings.Settings;
import tools.archers.smpcore.stats.Sidebar;
import tools.archers.smpcore.stats.Stats;
import tools.archers.smpcore.teams.Teams;

public final class SMPCore extends JavaPlugin implements Listener {
    private static final List<String> COMMANDS = List.of("sell", "sellmulti", "sellhistory", "worth", "ah", "orders", "settings", "team",
        "leaderboard", "baltop", "balance", "pay", "eco", "msg", "reply", "nightvision", "smpcore");

    private static SMPCore instance;

    private Database database;
    private Accounts accounts;
    private Catalog catalog;
    private SellService sell;
    private AuctionHouse auctions;
    private Orders orders;
    private Settings settings;
    private SettingEffects effects;
    private Teams teams;
    private Stats stats;
    private Sidebar sidebar;
    private SignPrompt prompt;

    public static SMPCore get() {
        return instance;
    }

    /** Runs on the server thread next tick. Skipped while the plugin is stopping: nothing runs after that. */
    public static void later(Runnable task) {
        if (instance.isEnabled()) Bukkit.getScheduler().runTask(instance, task);
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        if (!new File(getDataFolder(), "prices.yml").exists()) saveResource("prices.yml", false);
        try {
            database = new Database(new File(getDataFolder(), "data.db"));
        } catch (SQLException e) {
            getLogger().severe("Can't open the database: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        accounts = new Accounts(database, Money.parse(getConfig().getString("starting-balance", "0")));
        settings = new Settings(database);
        effects = new SettingEffects(this, settings);
        auctions = new AuctionHouse(database, accounts);
        orders = new Orders(database, accounts);
        teams = new Teams(database, accounts);
        stats = new Stats(database);
        sidebar = new Sidebar();
        prompt = new SignPrompt();
        loadPrices();

        var events = getServer().getPluginManager();
        for (Listener listener : List.of(this, new MenuListener(), prompt, effects, teams, stats)) events.registerEvents(listener, this);
        Commands commands = new Commands(this);
        for (String name : COMMANDS) {
            PluginCommand command = getCommand(name);
            if (command == null) continue;
            command.setExecutor(commands);
            command.setTabCompleter(commands);
        }
        if (events.getPlugin("packetevents") != null) {
            WorthDisplay.register(this);
            getLogger().info("Showing item worth in tooltips through PacketEvents.");
        } else {
            getLogger().info("Install PacketEvents to show item worth in tooltips.");
        }
        if (events.getPlugin("Vault") != null) {
            VaultHook.register(this, accounts);
            getLogger().info("Registered SMPCore balances with Vault.");
        }

        var scheduler = getServer().getScheduler();
        scheduler.runTaskTimer(this, () -> orders.expire(), 20L * 60, 20L * 60);
        scheduler.runTaskTimer(this, () -> stats.saveAll(true), 20L * 300, 20L * 300);
        scheduler.runTaskTimer(this, () -> Bukkit.getOnlinePlayers().forEach(sidebar::update), 40L, 40L);

        // After /reload, players are already online
        for (Player player : Bukkit.getOnlinePlayers()) {
            accounts.joined(player);
            settings.load(player.getUniqueId());
        }
    }

    /** Re-reads config.yml and prices.yml. */
    public void reload() {
        reloadConfig();
        loadPrices();
    }

    private void loadPrices() {
        catalog = new Catalog(YamlConfiguration.loadConfiguration(new File(getDataFolder(), "prices.yml")), getLogger());
        List<Long> thresholds = getConfig().getLongList("sell-multiplier.thresholds");
        Tiers tiers = new Tiers(thresholds.isEmpty() ? Tiers.DEFAULT_THRESHOLDS : thresholds,
            new BigDecimal(getConfig().getString("sell-multiplier.step", "0.1")));
        sell = new SellService(database, accounts, catalog, tiers);
        Bukkit.getOnlinePlayers().forEach(player -> sell.progress(player.getUniqueId()));
        orders.forgetOrderables();
        getLogger().info("Loaded " + catalog.entries().size() + " sell prices.");
    }

    @Override
    public void onDisable() {
        if (database == null) return;
        // A disabling plugin gets no events, so run open menus' close handlers here: /sell chests
        // sell, delivery chests deliver, items waiting in a menu go back to the player
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) {
                player.closeInventory();
                menu.closed(player);
            }
        }
        prompt.cancelAll();
        stats.saveAll(true);
        try {
            database.close();
        } catch (SQLException e) {
            getLogger().warning("Closing the database: " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        accounts.joined(event.getPlayer());
        sell.progress(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        sidebar.remove(event.getPlayer());
        sell.forget(event.getPlayer().getUniqueId());
    }

    public Database database() { return database; }
    public Accounts accounts() { return accounts; }
    public Catalog catalog() { return catalog; }
    public SellService sell() { return sell; }
    public AuctionHouse auctions() { return auctions; }
    public Orders orders() { return orders; }
    public Settings settings() { return settings; }
    public SettingEffects effects() { return effects; }
    public Teams teams() { return teams; }
    public Stats stats() { return stats; }
    public Sidebar sidebar() { return sidebar; }
    public SignPrompt prompt() { return prompt; }
}
