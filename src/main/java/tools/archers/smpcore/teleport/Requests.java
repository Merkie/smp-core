package tools.archers.smpcore.teleport;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import tools.archers.smpcore.Online;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.settings.Setting;
import tools.archers.smpcore.settings.SettingEffects;
import tools.archers.smpcore.settings.Settings;

/**
 * /tpa and /tpahere requests, as on BagelSMP. A request lasts 60 seconds. Each player confirms in a
 * menu first (if they have TPA Confirm Menus on), and TP Auto accepts incoming requests at once.
 * Once accepted, the player who moves gets the teleport countdown.
 */
public final class Requests implements Listener {
    /** here: the receiver comes to the sender (/tpahere) instead of the other way round. */
    public record Request(UUID from, UUID to, boolean here, long expires) {
        String kind() {
            return here ? "tpahere" : "tpa";
        }
    }

    private static final long LIFETIME_MILLIS = 60_000;

    private final List<Request> pending = new ArrayList<>();

    /** /tpa or /tpahere: checks the target, then asks the sender to confirm. */
    public void request(Player from, String targetName, boolean here) {
        if (SMPCore.get().combat().stops(from)) return;
        Player to = Online.find(from, targetName);
        Settings settings = SMPCore.get().settings();
        if (to == null) {
            from.sendMessage(Text.error("This user is offline or does not exist."));
        } else if (to.equals(from)) {
            from.sendMessage(Text.error("You can not teleport to yourself."));
        } else if (SMPCore.get().ignores().refuses(to, from)) {
            return;
        } else if (find(r -> r.from().equals(from.getUniqueId()) && r.to().equals(to.getUniqueId())).isPresent()) {
            from.sendMessage(Text.error("You already have a pending teleport request to this player."));
        } else if (!settings.on(to, here ? Setting.TPA_HERE_REQUESTS : Setting.TPA_REQUESTS)) {
            from.sendMessage(Text.error(to.getName() + " has " + (here ? "tpahere" : "teleport") + " requests turned off."));
        } else if (settings.on(from, Setting.TPA_CONFIRM_MENUS)) {
            new RequestMenu(from, to, p -> send(p, to, here)).open(from);
        } else {
            send(from, to, here);
        }
    }

    private void send(Player from, Player to, boolean here) {
        if (SMPCore.get().combat().stops(from)) return; // the confirm menu may have been open for a while
        if (!to.isOnline() || !Online.knows(from, to)) {
            from.sendMessage(Text.error("This user is offline or does not exist."));
            return;
        }
        if (find(r -> r.from().equals(from.getUniqueId()) && r.to().equals(to.getUniqueId())).isPresent()) {
            from.sendMessage(Text.error("You already have a pending teleport request to this player."));
            return;
        }
        Request request = new Request(from.getUniqueId(), to.getUniqueId(), here, System.currentTimeMillis() + LIFETIME_MILLIS);
        pending.add(request);
        String name = from.getName();
        SettingEffects effects = SMPCore.get().effects();
        if (here) {
            effects.tell(from, Text.of("You sent ", Text.GRAY, to.getName(), Text.NAME, " a tpahere.", Text.GRAY));
        } else {
            from.sendMessage(Text.of("You sent ", Text.GRAY, to.getName(), Text.NAME, " a teleport request.", Text.GRAY));
            effects.hotbar(from, Text.of("You sent a teleport request.", Text.GRAY));
        }
        effects.tell(to, Text.of(name, Text.NAME, " sent you a " + request.kind() + " request.", Text.GRAY));
        to.sendMessage(Text.of("[CLICK]", Text.NAME)
            .clickEvent(ClickEvent.runCommand("/tpaccept " + name))
            .hoverEvent(HoverEvent.showText(Text.of("Click to accept.", Text.NAME)))
            .append(Text.of(" or type ", Text.GRAY, "/tpaccept " + name, Text.NAME, ".", Text.GRAY)));
        to.sendMessage(Text.of("This teleport request might be a tp trap.", Text.RED));
        if (SMPCore.get().settings().on(to, Setting.TP_AUTO) && !SMPCore.get().combat().isTagged(to)) accept(to, request);
    }

    /** /tpaccept [player]: the named request, or the newest. */
    public void accept(Player player, String fromName) {
        Request request = incoming(player, fromName).orElse(null);
        Player from = request == null ? null : Online.find(player, request.from());
        if (request == null || from == null) {
            player.sendMessage(Text.error("You have no pending teleport requests."));
            return;
        }
        if (SMPCore.get().combat().stops(player)) return;
        if (SMPCore.get().settings().on(player, Setting.TPA_CONFIRM_MENUS)) new RequestMenu(player, from, p -> accept(p, request)).open(player);
        else accept(player, request);
    }

    private void accept(Player player, Request request) {
        if (SMPCore.get().combat().stops(player)) return; // the request stays, for after the fight
        Player from = Online.find(player, request.from());
        if (from != null && !request.here() && SMPCore.get().combat().isTagged(from)) {
            player.sendMessage(Text.error(from.getName() + " is in combat. Accept it when the fight is over."));
            return;
        }
        if (!pending.remove(request) || from == null) {
            player.sendMessage(Text.error("You have no pending teleport requests."));
            return;
        }
        SettingEffects effects = SMPCore.get().effects();
        effects.tell(player, Text.of("You accepted this " + request.kind() + ".", Text.GRAY));
        effects.tell(from, Text.of(player.getName(), Text.NAME, " accepted your teleport request.", Text.GRAY));
        Player mover = request.here() ? player : from;
        Player destination = request.here() ? from : player;
        Teleports.countdown(mover, () -> {
            if (!destination.isOnline() || !Online.knows(mover, destination)) return;
            SMPCore.get().cupid().teleport(mover, destination.getLocation()).thenAccept(done -> {
                if (done) effects.hotbar(mover, Text.of("You teleported.", Text.GRAY));
            });
        });
    }

    /** /tpadeny [player]: the named request, or the newest. */
    public void deny(Player player, String fromName) {
        Request request = incoming(player, fromName).orElse(null);
        if (request == null) {
            player.sendMessage(Text.error("You have no pending teleport requests."));
            return;
        }
        pending.remove(request);
        String name = Bukkit.getOfflinePlayer(request.from()).getName();
        player.sendMessage(Text.of("You denied ", Text.GRAY, name, Text.NAME, "'s teleport request.", Text.GRAY));
        Player from = Bukkit.getPlayer(request.from());
        if (from != null) from.sendMessage(Text.of(player.getName(), Text.NAME, " denied your teleport request.", Text.GRAY));
    }

    /** /tpacancel [player]: the request to that player, or the newest one sent. */
    public void cancel(Player player, String toName) {
        Request request = latest(r -> r.from().equals(player.getUniqueId()) && named(r.to(), toName)).orElse(null);
        if (request == null) {
            player.sendMessage(Text.error("You have no outgoing teleport requests."));
            return;
        }
        pending.remove(request);
        player.sendMessage(Text.of("You cancelled your teleport request to ", Text.GRAY, Bukkit.getOfflinePlayer(request.to()).getName(), Text.NAME, ".", Text.GRAY));
    }

    /** /tpauto flips TP Auto, which accepts requests without asking. */
    public void toggleAuto(Player player) {
        boolean on = !SMPCore.get().settings().on(player, Setting.TP_AUTO);
        SMPCore.get().settings().set(player.getUniqueId(), Setting.TP_AUTO, on);
        player.sendMessage(Text.of("You've turned " + (on ? "on" : "off") + " tpauto.", Text.GRAY));
    }

    /** Ends requests older than a minute. Runs every second. */
    public void expire() {
        long now = System.currentTimeMillis();
        // As when they leave: what was asked of them or by them may not show that they are still here
        pending.removeIf(r -> isVanished(r.from()) || isVanished(r.to()));
        for (Request request : List.copyOf(pending)) {
            if (request.expires() > now) continue;
            pending.remove(request);
            Player from = Bukkit.getPlayer(request.from());
            if (from != null) {
                from.sendMessage(Text.of("Your teleport request to ", Text.GRAY, Bukkit.getOfflinePlayer(request.to()).getName(), Text.NAME, " expired.", Text.GRAY));
            }
        }
    }

    private static boolean isVanished(UUID uuid) {
        return Bukkit.getPlayer(uuid) instanceof Player player && Online.isVanished(player);
    }

    /** Names of players with a request to this player, for /tpaccept and /tpadeny completion. */
    public List<String> requesters(Player player) {
        return pending.stream().filter(r -> r.to().equals(player.getUniqueId())).map(r -> Bukkit.getOfflinePlayer(r.from()).getName()).toList();
    }

    /** Names of players this player has asked, for /tpacancel completion. */
    public List<String> asked(Player player) {
        return pending.stream().filter(r -> r.from().equals(player.getUniqueId())).map(r -> Bukkit.getOfflinePlayer(r.to()).getName()).toList();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        pending.removeIf(r -> r.from().equals(uuid) || r.to().equals(uuid));
    }

    private Optional<Request> incoming(Player player, String fromName) {
        return latest(r -> r.to().equals(player.getUniqueId()) && named(r.from(), fromName));
    }

    private Optional<Request> latest(Predicate<Request> test) {
        for (int i = pending.size() - 1; i >= 0; i--) if (test.test(pending.get(i))) return Optional.of(pending.get(i));
        return Optional.empty();
    }

    private Optional<Request> find(Predicate<Request> test) {
        return pending.stream().filter(test).findFirst();
    }

    private static boolean named(UUID uuid, String name) {
        return name == null || name.equalsIgnoreCase(Bukkit.getOfflinePlayer(uuid).getName());
    }
}
