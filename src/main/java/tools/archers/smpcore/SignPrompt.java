package tools.archers.smpcore;

import io.papermc.paper.event.packet.UncheckedSignChangeEvent;
import io.papermc.paper.math.Position;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.TileState;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Vector;
import tools.archers.smpcore.menu.Menu;

/**
 * Asks for an amount, price or search on a sign, as BagelSMP does: the player gets a sign that exists
 * only for them, reading "", "↑↑↑↑↑↑↑↑↑↑↑↑", the label, "", and types on the first line. Longer text
 * (askLong) uses the first two lines, joined as typed, under the arrows and label. A blank sign,
 * leaving, being asked something else or a server stop runs onCancel, so anything held for the
 * answer can be given back.
 */
public final class SignPrompt implements Listener {
    private static final String ARROWS = "↑↑↑↑↑↑↑↑↑↑↑↑";

    private static final class Question {
        final Consumer<String> answer;
        final Runnable onCancel;
        final int lines; // how many lines, from the top, make up the answer
        final BooleanSupplier allowed;
        Location at; // set once the sign is shown

        Question(Consumer<String> answer, Runnable onCancel, int lines, BooleanSupplier allowed) {
            this.answer = answer;
            this.onCancel = onCancel;
            this.lines = lines;
            this.allowed = allowed;
        }
    }

    private final Map<UUID, Question> waiting = new ConcurrentHashMap<>();

    public void ask(Player player, String label, Consumer<String> answer) {
        ask(player, label, answer, () -> {});
    }

    public void ask(Player player, String label, Consumer<String> answer, Runnable onCancel) {
        ask(player, label, answer, onCancel, 1);
    }

    /** Two lines of answer (about 30 characters), for text such as the sidebar's address. */
    public void askLong(Player player, String label, Consumer<String> answer, Runnable onCancel) {
        ask(player, label, answer, onCancel, 2);
    }

    private void ask(Player player, String label, Consumer<String> answer, Runnable onCancel, int lines) {
        var holder = player.getOpenInventory().getTopInventory().getHolder(false);
        BooleanSupplier allowed = holder instanceof Menu menu ? () -> menu.canUse(player) : () -> true;
        Question question = new Question(answer, onCancel, lines, allowed);
        Question previous = waiting.put(player.getUniqueId(), question);
        if (previous != null) cancel(player, previous);
        // Next tick: a menu can't be closed inside its own click handler, and the sign has to open after it closes
        SMPCore.later(() -> {
            if (waiting.get(player.getUniqueId()) != question) return;
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) player.closeInventory();
            question.at = spot(player);
            player.sendBlockChange(question.at, Material.OAK_SIGN.createBlockData());
            Sign sign = (Sign) Material.OAK_SIGN.createBlockData().createBlockState();
            sign.getSide(Side.FRONT).line(lines, Component.text(ARROWS));
            sign.getSide(Side.FRONT).line(lines + 1, Component.text(label));
            player.sendBlockUpdate(question.at, sign);
            player.openVirtualSign(Position.block(question.at), Side.FRONT);
        });
    }

    @EventHandler
    public void onSign(UncheckedSignChangeEvent event) {
        Player player = event.getPlayer();
        Question question = waiting.get(player.getUniqueId());
        if (question == null || question.at == null || !event.getEditedBlockPosition().equals(Position.block(question.at))) return;
        event.setCancelled(true);
        StringBuilder typed = new StringBuilder();
        for (int i = 0; i < question.lines; i++) typed.append(PlainTextComponentSerializer.plainText().serialize(event.lines().get(i)));
        String text = typed.toString().trim();
        SMPCore.later(() -> {
            if (!waiting.remove(player.getUniqueId(), question)) return;
            restore(player, question.at);
            if (text.isEmpty() || !player.isOnline() || !question.allowed.getAsBoolean()) question.onCancel.run();
            else {
                try { question.answer.accept(text); }
                catch (IllegalArgumentException | ArithmeticException e) {
                    player.sendMessage(Text.error(e.getMessage() == null ? "That value is too large." : e.getMessage()));
                    question.onCancel.run();
                }
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Question question = waiting.remove(event.getPlayer().getUniqueId());
        if (question != null) question.onCancel.run();
    }

    /**
     * Ends the player's open question as if they had left it empty, at once: whatever was held for the
     * answer is back in their inventory when this returns. The sign closes, and an answer that is still
     * on its way does nothing.
     */
    public static void cancel(Player player) {
        Question question = SMPCore.get().prompt().waiting.remove(player.getUniqueId());
        if (question == null) return;
        player.closeInventory();
        cancel(player, question);
    }

    /** Cancels every open question, for a server stop. */
    public void cancelAll() {
        waiting.forEach((uuid, question) -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) cancel(player, question);
            else question.onCancel.run();
        });
        waiting.clear();
    }

    private static void cancel(Player player, Question question) {
        if (question.at != null) restore(player, question.at);
        question.onCancel.run();
    }

    /** Puts the real block back on the player's screen. */
    private static void restore(Player player, Location at) {
        if (!player.isOnline()) return;
        BlockState real = at.getBlock().getState();
        player.sendBlockChange(at, real.getBlockData());
        if (real instanceof TileState tile) player.sendBlockUpdate(at, tile);
    }

    /** Three blocks behind the player at eye height: close enough to edit, out of view. */
    private static Location spot(Player player) {
        Location eye = player.getEyeLocation();
        Vector back = eye.getDirection().setY(0);
        if (back.lengthSquared() < 1.0E-4) back = new Vector(0, 0, 1);
        Location at = eye.clone().add(back.normalize().multiply(-3)).toBlockLocation();
        at.setY(Math.max(player.getWorld().getMinHeight(), Math.min(player.getWorld().getMaxHeight() - 1, at.getBlockY())));
        return at;
    }
}
