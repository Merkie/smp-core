package tools.archers.smpcore.settings;

import java.util.Locale;
import org.bukkit.Material;

/**
 * BagelSMP's /settings toggles, in its menu order. "works" marks the ones SMPCore acts on itself;
 * the rest are stored preferences that other plugins can read through {@link Settings}.
 */
public enum Setting {
    PUBLIC_CHAT(Material.OAK_SIGN, "Public Chat", true, false, true),
    PRIVATE_MESSAGES(Material.DARK_OAK_SIGN, "Private Messages", true, false, true),
    CHAT_SERVER_MESSAGES(Material.WARPED_SIGN, "Chat Server Messages", true, false, false),
    HOTBAR_SERVER_MESSAGES(Material.CRIMSON_SIGN, "Hotbar Server Messages", true, false, true),
    PAY_ALERTS(Material.CHERRY_SIGN, "Pay Alerts", true, false, true),
    BOUNTY_ALERTS(Material.BAMBOO_SIGN, "Bounty Alerts", true, false, false),
    AUCTION_ALERTS(Material.ACACIA_SIGN, "Auction Alerts", true, false, true),
    ORDER_ALERTS(Material.PALE_OAK_SIGN, "Order Alerts", true, false, true),
    DUEL_ALERTS(Material.SPRUCE_SIGN, "Duel Alerts", true, false, false),
    FAST_CRYSTALS(Material.END_CRYSTAL, "Fast Crystals", true, false, false),
    TOTEM_PARTICLES(Material.TOTEM_OF_UNDYING, "Totem Particles", true, false, false),
    EXPLOSION_PARTICLES(Material.TNT, "Explosion Particles", true, false, false),
    TP_AUTO(Material.GOAT_HORN, "TP Auto", false, false, false),
    QUICK_AUCTION_BUY(Material.GOLD_INGOT, "Quick Auction Buy", false, true, true),
    CHAINMAIL_ON_RESPAWN(Material.CHAINMAIL_HELMET, "Chainmail on Respawn", true, false, true),
    MOB_SPAWNING(Material.ZOMBIE_HEAD, "Mob Spawning", true, false, true),
    VOICE_CHAT(Material.JUKEBOX, "Voice Chat", false, false, false),
    HIDE_NAME(Material.CARVED_PUMPKIN, "Hide Name", false, true, false),
    PLAYER_VISIBILITY(Material.PLAYER_HEAD, "Player Visibility", true, false, true),
    SCOREBOARD(Material.LECTERN, "Scoreboard", true, false, true),
    TPA_CONFIRM_MENUS(Material.FEATHER, "TPA Confirm Menus", true, false, false),
    SOUND_NOTIFICATIONS(Material.MUSIC_DISC_RELIC, "Sound Notifications", true, false, true),
    ORDER_NOTIFICATIONS(Material.MAP, "Order Notifications", true, false, true),
    RANDOM_COORDS(Material.NETHERITE_INGOT, "Random Coords", false, false, false,
        "This setting spoofs your coordinates", "preventing leaks and block rotation."),
    NIGHT_VISION(Material.NETHER_STAR, "Night Vision", false, false, true),
    PHANTOM_SPAWNING(Material.PHANTOM_MEMBRANE, "Phantom Spawning", false, false, true),
    DISPLAY_RANK(Material.ORANGE_CANDLE, "Display Rank", true, true, false),
    AUCTION_QUICK_SELL(Material.GOLD_BLOCK, "Auction Quick Sell", false, true, true),
    TPA_REQUESTS(Material.ENDER_PEARL, "TPA Requests", true, false, false),
    TPA_HERE_REQUESTS(Material.ENDER_EYE, "TPA Here Requests", true, false, false),
    TEAM_INVITES(Material.SHIELD, "Team Invites", true, false, true),
    PAYMENTS(Material.EMERALD, "Payments", true, false, true),
    TEAM_CHAT(Material.BELL, "Team Chat", false, false, true),
    WORTH_DISPLAY(Material.LIME_CANDLE, "Worth Display", true, false, false),
    AFTER_DUEL_SONGS(Material.NOTE_BLOCK, "After Duel Songs", true, false, false),
    QUIET_SPAWN(Material.FIREWORK_ROCKET, "Quiet Spawn", false, false, false);

    public final Material icon;
    public final String label;
    public final boolean byDefault;
    /** Only players with the smpcore.plus permission can turn it on. */
    public final boolean plusOnly;
    public final boolean works;
    public final String[] description;

    Setting(Material icon, String label, boolean byDefault, boolean plusOnly, boolean works, String... description) {
        this.icon = icon;
        this.label = label;
        this.byDefault = byDefault;
        this.plusOnly = plusOnly;
        this.works = works;
        this.description = description;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
