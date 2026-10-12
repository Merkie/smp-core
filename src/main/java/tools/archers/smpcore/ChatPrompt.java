package tools.archers.smpcore;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Asks a player to type an answer in chat (a price, an amount, a search). Typing "cancel", asking
 * them something else, leaving or a server stop runs onCancel instead, so anything held for the
 * answer can be given back.
 */
public final class ChatPrompt implements Listener {
    private record Question(Consumer<String> answer, Runnable onCancel) {}

    private final Map<UUID, Question> waiting = new ConcurrentHashMap<>();

    public void ask(Player player, String question, Consumer<String> answer) {
        ask(player, question, answer, () -> {});
    }

    public void ask(Player player, String question, Consumer<String> answer, Runnable onCancel) {
        Question previous = waiting.put(player.getUniqueId(), new Question(answer, onCancel));
        if (previous != null) previous.onCancel().run();
        player.sendMessage(Text.of(question, Text.ACCENT, " Type it in chat, or ", Text.GRAY, "cancel", Text.WHITE, ".", Text.GRAY));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!waiting.containsKey(player.getUniqueId())) return;
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        SMPCore.later(() -> {
            Question question = waiting.remove(player.getUniqueId());
            if (question == null) return;
            if (text.equalsIgnoreCase("cancel")) {
                question.onCancel().run();
                player.sendMessage(Text.of("Cancelled.", Text.GRAY));
            } else {
                question.answer().accept(text);
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Question question = waiting.remove(event.getPlayer().getUniqueId());
        if (question != null) question.onCancel().run();
    }

    /** Cancels every open question, for a server stop. */
    public void cancelAll() {
        waiting.values().forEach(question -> question.onCancel().run());
        waiting.clear();
    }
}
