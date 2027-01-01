package tools.archers.smpcore.settings;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import tools.archers.smpcore.Database;
import tools.archers.smpcore.Online;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.economy.Accounts;

/** /ignore: whose chat, messages and requests a player doesn't get. */
public final class Ignores implements Listener {
    /** For staff who may mute: they can be put on a list, but everybody still gets what they write. */
    public static final String PERMISSION = "smpcore.unignorable";
    private static final Set<String> GAME_MESSAGES = Set.of("/minecraft:msg", "/minecraft:tell", "/minecraft:w");

    private final Database db;
    private final Accounts accounts;
    /** The lists of players who are online. Chat reads it from another thread. */
    private final Map<UUID, Set<UUID>> lists = new ConcurrentHashMap<>();

    public Ignores(Database db, Accounts accounts) {
        this.db = db;
        this.accounts = accounts;
    }

    /** Whether player gets nothing from sender. Safe off the server thread. */
    public boolean isIgnoring(Player player, Player sender) {
        return lists.getOrDefault(player.getUniqueId(), Set.of()).contains(sender.getUniqueId()) && !sender.hasPermission(PERMISSION);
    }

    /** Whether target ignores from; tells from so, in the way of a setting that is off. */
    public boolean refuses(Player target, Player from) {
        if (!isIgnoring(target, from)) return false;
        from.sendMessage(Text.error(target.getName() + " is ignoring you."));
        return true;
    }

    public void add(Player player, String name) {
        Accounts.Account target = accounts.find(name).orElse(null);
        if (target == null) {
            player.sendMessage(Text.error("This user does not exist."));
            return;
        }
        // Only when they can see that this player is online: otherwise it would show who of the staff is
        Player online = Online.find(player, target.uuid());
        if (target.uuid().equals(player.getUniqueId())) player.sendMessage(Text.error("You can't ignore yourself."));
        else if (online != null && online.hasPermission(PERMISSION)) player.sendMessage(Text.error("You can't ignore " + target.name() + "."));
        else if (!list(player).add(target.uuid())) player.sendMessage(Text.error("You already ignore " + target.name() + "."));
        else {
            db.update("INSERT OR IGNORE INTO ignores (uuid, ignored) VALUES (?, ?)", player.getUniqueId(), target.uuid());
            player.sendMessage(Text.of("You are now ignoring ", Text.GRAY, target.name(), Text.NAME, ".", Text.GRAY));
        }
    }

    public void remove(Player player, String name) {
        Accounts.Account target = accounts.find(name).orElse(null);
        if (target == null || !list(player).remove(target.uuid())) {
            player.sendMessage(Text.error("You don't ignore anyone called " + name + "."));
            return;
        }
        db.update("DELETE FROM ignores WHERE uuid = ? AND ignored = ?", player.getUniqueId(), target.uuid());
        player.sendMessage(Text.of("You are no longer ignoring ", Text.GRAY, target.name(), Text.NAME, ".", Text.GRAY));
    }

    public void show(Player player) {
        List<String> names = names(player);
        if (names.isEmpty()) player.sendMessage(Text.of("You don't ignore anyone. Use ", Text.GRAY, "/ignore (player)", Text.accent(), ".", Text.GRAY));
        else player.sendMessage(Text.of("You ignore: ", Text.GRAY, String.join(", ", names), Text.NAME));
    }

    public List<String> names(Player player) {
        return list(player).stream().map(accounts::name).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private Set<UUID> list(Player player) {
        return lists.computeIfAbsent(player.getUniqueId(), uuid -> {
            Set<UUID> ignored = ConcurrentHashMap.newKeySet();
            ignored.addAll(db.query("SELECT ignored FROM ignores WHERE uuid = ?", r -> UUID.fromString(r.getString(1)), uuid));
            return ignored;
        });
    }

    /** The game's own /minecraft:msg knows nothing of who is vanished, ignored or has messages off. Early, so that a mute sees /msg. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String[] words = event.getMessage().split(" ", 2);
        if (!GAME_MESSAGES.contains(words[0].toLowerCase(Locale.ROOT))) return;
        event.setMessage(words.length == 1 ? "/msg" : "/msg " + words[1]);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        list(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        lists.remove(event.getPlayer().getUniqueId());
    }
}
