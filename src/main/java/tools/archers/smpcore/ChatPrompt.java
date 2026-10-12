package tools.archers.smpcore;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import tools.archers.smpcore.menu.Menu;

/**
 * Takes the player's next chat message as an answer, for text too long for a sign line (about 15
 * characters), such as the sidebar's address. The message isn't shown in chat. "cancel" cancels.
 */
public final class ChatPrompt implements Listener {
    private record Question(Consumer<String> answer, Runnable onCancel) {}

    private final Map<UUID, Question> waiting = new ConcurrentHashMap<>();

    public void ask(Player player, Component question, Consumer<String> answer, Runnable onCancel) {
        waiting.put(player.getUniqueId(), new Question(answer, onCancel));
        Menu.close(player);
        player.sendMessage(question);
        player.sendMessage(Text.of("Type it in chat, or type ", Text.GRAY, "cancel", Text.accent(), " to keep it as it is.", Text.GRAY));
    }

    // LOWEST, so no other plugin formats or sends the answer
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Question question = waiting.remove(event.getPlayer().getUniqueId());
        if (question == null) return;
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        SMPCore.later(() -> {
            if (text.isEmpty() || text.equalsIgnoreCase("cancel")) question.onCancel().run();
            else question.answer().accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        waiting.remove(event.getPlayer().getUniqueId());
    }
}
