package tools.archers.smpcore;

import java.io.File;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import tools.archers.smpcore.admin.AdminActions;
import tools.archers.smpcore.admin.AdminCommand;
import tools.archers.smpcore.admin.ConfigOptions;
import tools.archers.smpcore.admin.Plus;
import tools.archers.smpcore.amethyst.AmethystListener;
import tools.archers.smpcore.amethyst.ShardBoosters;
import tools.archers.smpcore.amethyst.WandSales;
import tools.archers.smpcore.auction.AuctionHouse;
import tools.archers.smpcore.catalog.Catalog;
import tools.archers.smpcore.combat.Bounties;
import tools.archers.smpcore.combat.Combat;
import tools.archers.smpcore.crates.CrateAnimation;
import tools.archers.smpcore.crates.CrateFile;
import tools.archers.smpcore.crates.CrateType;
import tools.archers.smpcore.crates.Crates;
import tools.archers.smpcore.cupid.CupidModel;
import tools.archers.smpcore.economy.Accounts;
import tools.archers.smpcore.economy.Npcs;
import tools.archers.smpcore.economy.Shards;
import tools.archers.smpcore.homes.Homes;
import tools.archers.smpcore.menu.Menu;
import tools.archers.smpcore.menu.MenuListener;
import tools.archers.smpcore.orders.Orders;
import tools.archers.smpcore.sell.SellService;
import tools.archers.smpcore.sell.Tiers;
import tools.archers.smpcore.sell.WorthDisplay;
import tools.archers.smpcore.settings.Ignores;
import tools.archers.smpcore.settings.SettingEffects;
import tools.archers.smpcore.shop.Shop;
import tools.archers.smpcore.spawners.SpawnerLoot;
import tools.archers.smpcore.spawners.Spawners;
import tools.archers.smpcore.settings.Settings;
import tools.archers.smpcore.stats.PlayerCards;
import tools.archers.smpcore.stats.Sidebar;
import tools.archers.smpcore.stats.Stats;
import tools.archers.smpcore.teams.Teams;
import tools.archers.smpcore.teleport.Requests;
import tools.archers.smpcore.world.AfkArea;
import tools.archers.smpcore.world.FastHoppers;
import tools.archers.smpcore.world.RandomTeleport;
import tools.archers.smpcore.worn.FirstLook;
import tools.archers.smpcore.worn.WornModels;

public final class SMPCore extends JavaPlugin implements Listener {
    private static final List<String> COMMANDS = List.of("sell", "sellmulti", "sellhistory", "worth", "ah", "orders", "settings", "team",
        "leaderboard", "baltop", "balance", "pay", "eco", "msg", "reply", "nightvision", "shop", "rtp", "shards", "afk",
        "tpa", "tpahere", "tpaccept", "tpadeny", "tpacancel", "tpauto", "home", "homes", "sethome", "crates", "keys",
        "bounty", "ignore", "unignore", "sellall", "sellhand", "delhome", "renamehome", "stats", "playtime", "ping");

    /** Files that come with the plugin and that the server's owner may change. */
    private static final List<String> FILES = List.of("prices.yml", "crates.yml", "shop.yml", "spawners.yml");

    private static SMPCore instance;

    private Database database;
    private Accounts accounts;
    private Npcs npcs;
    private volatile Catalog catalog;
    private volatile SellService sell;
    private AuctionHouse auctions;
    private Orders orders;
    private Settings settings;
    private SettingEffects effects;
    private Teams teams;
    private Stats stats;
    private Sidebar sidebar;
    private SignPrompt prompt;
    private volatile Brand brand;
    private Plus plus;
    private AdminActions admin;
    private Shards shards;
    private Shop shop;
    private RandomTeleport rtp;
    private Spawners spawners;
    private AfkArea afk;
    private Requests requests;
    private Homes homes;
    private PlayerCards cards;
    private ShardBoosters shardBoosters;
    private AmethystListener amethystListener;
    private Crates crates;
    private WornModels worn;
    private CupidModel cupid;
    private Combat combat;
    private Commands commands;
    private Bounties bounties;
    private Ignores ignores;
    private WandSales wandSales;
    private org.bukkit.scheduler.BukkitTask spawnerCycle;
    /** /stars, when that's what this server calls shards. */
    private Command shardsAlias;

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
        try { ConfigOptions.validate(getConfig()); }
        catch (IllegalArgumentException e) {
            getLogger().severe("Invalid configuration: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        for (String file : FILES) if (!new File(getDataFolder(), file).exists()) saveResource(file, false);
        brand = Brand.load(getConfig());
        brand.apply();
        Names.load(getConfig()).apply();
        try {
            database = new Database(new File(getDataFolder(), "data.db"));
        } catch (SQLException e) {
            getLogger().severe("Can't open the database: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        accounts = new Accounts(database, () -> Math.max(0, Money.parse(getConfig().getString("starting-balance", "0"))));
        npcs = new Npcs(database);
        settings = new Settings(database);
        effects = new SettingEffects(this, settings);
        auctions = new AuctionHouse(database, accounts);
        orders = new Orders(database, accounts);
        teams = new Teams(database, accounts);
        stats = new Stats(database);
        sidebar = new Sidebar();
        prompt = new SignPrompt();
        plus = new Plus(this, database);
        admin = new AdminActions(this);
        shards = new Shards(database);
        rtp = new RandomTeleport();
        spawners = new Spawners(database);
        afk = new AfkArea();
        requests = new Requests();
        homes = new Homes(database);
        cards = new PlayerCards();
        shardBoosters = new ShardBoosters(database);
        amethystListener = new AmethystListener();
        crates = new Crates(database);
        worn = new WornModels(this);
        cupid = new CupidModel();
        worn.register(cupid);
        combat = new Combat();
        bounties = new Bounties(database, accounts);
        ignores = new Ignores(database, accounts);
        wandSales = new WandSales(database);
        loadPrices();
        loadCrates();
        loadShop();
        loadSpawnerRates();

        var events = getServer().getPluginManager();
        for (Listener listener : List.of(this, new LooseItems(), new MenuListener(), prompt, effects, teams, stats, plus, spawners, requests, homes, amethystListener, crates, worn, cupid, combat, ignores, wandSales)) events.registerEvents(listener, this);
        FastHoppers hoppers = FastHoppers.create();
        if (hoppers != null) events.registerEvents(hoppers, this);
        commands = new Commands(this);
        for (String name : COMMANDS) {
            PluginCommand command = getCommand(name);
            if (command == null) continue;
            command.setExecutor(commands);
            command.setTabCompleter(commands);
        }
        PluginCommand admin = getCommand("smp");
        if (admin != null) {
            AdminCommand adminCommand = new AdminCommand(this);
            admin.setExecutor(adminCommand);
            admin.setTabCompleter(adminCommand);
        }
        nameCommands();
        if (events.getPlugin("packetevents") != null) {
            WorthDisplay.register(this);
            FirstLook.register(this);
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
        scheduler.runTaskTimer(this, () -> afk.pay(), 20L * 60, 20L * 60);
        scheduler.runTaskTimer(this, () -> requests.expire(), 20L, 20L);
        scheduleSpawners();
        scheduler.runTaskTimer(this, () -> spawners.work(), 1L, 1L);
        scheduler.runTaskTimer(this, () -> Bukkit.getOnlinePlayers().forEach(cards::update), 100L, 100L);
        scheduler.runTaskTimer(this, () -> amethystListener.tickTimers(), 20L * 30, 20L * 30);
        scheduler.runTaskTimer(this, () -> amethystListener.tickElytraTrails(), 10L, 10L);
        scheduler.runTaskTimer(this, () -> crates.tickKeyAll(), 20L, 20L);
        scheduler.runTaskTimer(this, () -> plus.expire(), 20L, 20L);
        scheduler.runTaskTimer(this, PlayerSaves::tick, 5L, 5L);
        scheduler.runTaskTimer(this, () -> combat.tick(), 20L, 20L);
        scheduler.runTaskTimer(this, () -> worn.tick(), 1L, 1L);
        scheduler.runTaskTimer(this, () -> Bukkit.getOnlinePlayers().forEach(CupidModel::giveSetBonus), 20L, 20L);
        crates.spawnHolograms();
        wandSales.checkLoaded();

        // After /reload, players are already online
        for (Player player : Bukkit.getOnlinePlayers()) {
            accounts.joined(player);
            settings.load(player.getUniqueId());
        }
        plus.attachOnline();
    }

    /** Re-reads config.yml and the other files. If something is wrong with one, nothing changes and this throws. */
    public void reload() {
        for (String file : FILES) {
            if (!new File(getDataFolder(), file).exists()) saveResource(file, false);
            readYaml(file);
        }
        List<String> problems = new ArrayList<>();
        List<CrateType> before = CrateType.all(), crates = CrateFile.read(readYaml("crates.yml"), problems);
        if (!problems.isEmpty()) throw new IllegalArgumentException("crates.yml has mistakes, so nothing was reloaded:\n" + String.join("\n", problems));
        CrateType.use(crates); // crates.keyall-crate may be a new one
        try {
            var candidate = readYaml("config.yml");
            candidate.setDefaults(getConfig().getDefaults());
            ConfigOptions.validate(candidate);
        } catch (IllegalArgumentException e) {
            CrateType.use(before);
            throw e;
        }
        reloadConfig();
        ConfigOptions.validate(getConfig());
        applyConfiguration();
    }

    public void applyConfiguration() {
        brand = Brand.load(getConfig());
        brand.apply();
        Names.load(getConfig()).apply();
        nameCommands();
        loadPrices();
        loadCrates();
        loadShop();
        loadSpawnerRates();
        crates.spawnHolograms();
        amethystListener.tickTimers();
        spawners.resetPending();
        scheduleSpawners();
        for (Player player : Bukkit.getOnlinePlayers()) {
            effects.apply(player, tools.archers.smpcore.settings.Setting.NIGHT_VISION);
            effects.apply(player, tools.archers.smpcore.settings.Setting.PLAYER_VISIBILITY);
            sidebar.update(player);
            player.updateInventory();
        }
    }

    private void scheduleSpawners() {
        if (spawnerCycle != null) spawnerCycle.cancel();
        long cycle = Math.multiplyExact(20L, getConfig().getLong("spawners.seconds-per-cycle", 25));
        spawnerCycle = getServer().getScheduler().runTaskTimer(this, () -> spawners.cycle(), cycle, cycle);
    }

    /** Saves a new name or colors from /smp setup. */
    public void brand(Brand brand) {
        this.brand = brand;
        brand.save(getConfig());
        saveConfig();
        brand.apply();
    }

    /** Says what's wrong with crates.yml and goes on with the rest of it. */
    private void loadCrates() {
        List<String> problems = new ArrayList<>();
        CrateType.use(CrateFile.read(readYaml("crates.yml"), problems));
        problems.forEach(problem -> getLogger().severe("crates.yml: " + problem));
        String keyAll = getConfig().getString("crates.keyall-crate");
        if (getConfig().getLong("crates.keyall-interval-minutes") > 0 && CrateType.parse(keyAll).isEmpty()) {
            getLogger().warning("Key-All gives nothing: there is no crate called " + keyAll + " (crates.keyall-crate).");
        }
    }

    /** Makes /stars work like /shards when the server calls them Stars. */
    private void nameCommands() {
        PluginCommand shards = getCommand("shards"), afk = getCommand("afk");
        if (shards == null || afk == null) return;
        shards.setDescription("Check " + Names.get().inText());
        afk.setDescription("Go to the AFK area to earn " + Names.get().inText());
        String word = Names.get().command();
        if (word.equals(shardsAlias == null ? "shards" : shardsAlias.getName())) return;
        var known = getServer().getCommandMap().getKnownCommands();
        if (shardsAlias != null) {
            known.remove(shardsAlias.getName(), shardsAlias);
            known.remove("smpcore:" + shardsAlias.getName(), shardsAlias);
        }
        shardsAlias = word.equals("shards") ? null : new Command(word, shards.getDescription(), "/" + word + " [player]", List.of()) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                return shards.execute(sender, label, args);
            }

            @Override
            public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                return shards.tabComplete(sender, label, args);
            }
        };
        if (shardsAlias != null) getServer().getCommandMap().register("smpcore", shardsAlias);
        Bukkit.getOnlinePlayers().forEach(Player::updateCommands);
    }

    private void loadShop() {
        shop = new Shop(readYaml("shop.yml"), getLogger());
    }

    private void loadSpawnerRates() {
        SpawnerLoot.load(readYaml("spawners.yml"), getLogger());
    }

    public boolean useDialogs() {
        return getConfig().getBoolean("ui.dialogs", true);
    }

    private void loadPrices() {
        catalog = new Catalog(readYaml("prices.yml"), getLogger());
        List<Long> thresholds = getConfig().getLongList("sell-multiplier.thresholds");
        Tiers tiers = new Tiers(thresholds.isEmpty() ? Tiers.DEFAULT_THRESHOLDS : thresholds,
            new BigDecimal(getConfig().getString("sell-multiplier.step", "0.1")));
        sell = new SellService(database, accounts, catalog, tiers);
        Bukkit.getOnlinePlayers().forEach(player -> sell.progress(player.getUniqueId()));
        orders.forgetOrderables();
        getLogger().info("Loaded " + catalog.entries().size() + " sell prices.");
    }

    private YamlConfiguration readYaml(String name) {
        var yaml = new YamlConfiguration();
        try { yaml.load(new File(getDataFolder(), name)); }
        catch (java.io.IOException | org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IllegalArgumentException("Cannot read " + name + ": " + e.getMessage(), e);
        }
        return yaml;
    }

    @Override
    public void onDisable() {
        tools.archers.smpcore.teleport.Teleports.stopAll();
        if (worn != null) worn.removeAll();
        if (crates != null) {
            CrateAnimation.stopAll();
            crates.finishAll();
            crates.removeAllHolograms();
        }
        if (database == null) return;
        // A disabling plugin gets no events, so run open menus' close handlers here: /sell chests
        // sell, delivery chests deliver, items waiting in a menu go back to the player
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) {
                player.closeInventory();
                menu.closed(player);
            }
            Menu.abandon(player);
            LooseItems.putBack(player, player.getOpenInventory());
        }
        prompt.cancelAll();
        homes.cancelAll();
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
        cards.update(event.getPlayer());
    }

    /** Keeps "smpcore:sell" and the rest out of chat suggestions, so typing /smp shows only SMPCore's real commands. */
    @EventHandler
    public void onCommandList(PlayerCommandSendEvent event) {
        event.getCommands().removeIf(command -> command.startsWith("smpcore:"));
        if (shardsAlias != null) event.getCommands().remove("shards");
    }

    /** Every plugin has started, so whoever provides items for crates.yml has said so. */
    @EventHandler
    public void onLoaded(ServerLoadEvent event) {
        crates.warnMissing(getLogger());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        sidebar.remove(event.getPlayer());
        sell.forget(event.getPlayer().getUniqueId());
        cards.remove(event.getPlayer().getUniqueId());
    }

    public Database database() { return database; }
    public Accounts accounts() { return accounts; }
    public Npcs npcs() { return npcs; }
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
    public Brand brand() { return brand; }
    public Plus plus() { return plus; }
    public AdminActions admin() { return admin; }
    public Shards shards() { return shards; }
    public Shop shop() { return shop; }
    public RandomTeleport rtp() { return rtp; }
    public Spawners spawners() { return spawners; }
    public AfkArea afk() { return afk; }
    public Requests requests() { return requests; }
    public Homes homes() { return homes; }
    public PlayerCards cards() { return cards; }
    public ShardBoosters shardBoosters() { return shardBoosters; }
    public Crates crates() { return crates; }
    public CupidModel cupid() { return cupid; }
    public WornModels worn() { return worn; }
    public Combat combat() { return combat; }
    public Commands commands() { return commands; }
    public Bounties bounties() { return bounties; }
    public Ignores ignores() { return ignores; }
    public WandSales wandSales() { return wandSales; }
}
