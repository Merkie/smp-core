package tools.archers.smpcore.ui;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import tools.archers.smpcore.SMPCore;
import tools.archers.smpcore.Text;
import tools.archers.smpcore.admin.Access;
import tools.archers.smpcore.menu.Menu;

/** Reusable builders for vanilla Minecraft Dialog screens (Paper 1.21.6+). */
public final class Dialogs {
    private static final ClickCallback.Options ONCE = ClickCallback.Options.builder()
        .uses(1)
        .lifetime(Duration.ofMinutes(10))
        .build();

    private Dialogs() {}

    /** Opens a dialog safely, deferring a tick if the player currently has a chest Menu open. */
    public static void show(Player player, Dialog dialog) {
        if (!player.isOnline()) return;
        if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
            SMPCore.later(() -> {
                if (!player.isOnline()) return;
                if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) player.closeInventory();
                player.showDialog(dialog);
            });
            return;
        }
        player.showDialog(dialog);
    }

    public static Dialog multiAction(Component title, List<DialogBody> body, List<DialogInput> inputs,
                                     List<ActionButton> buttons, ActionButton exitButton, int columns) {
        return Dialog.create(builder -> builder.empty()
            .base(DialogBase.builder(title)
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(body)
                .inputs(inputs)
                .build())
            .type(DialogType.multiAction(buttons, exitButton, Math.max(1, columns))));
    }

    public static ActionButton button(Component label, Component tooltip, int width, BiConsumer<Player, DialogResponseView> onClick) {
        return ActionButton.create(label, tooltip, width, DialogAction.customClick((view, audience) -> {
            if (audience instanceof Player player && player.isOnline()) onClick.accept(player, view);
        }, ONCE));
    }

    /** Button whose callback re-checks smpcore.admin before executing any action. */
    public static ActionButton adminButton(Component label, Component tooltip, int width, BiConsumer<Player, DialogResponseView> onClick) {
        return button(label, tooltip, width, (player, view) -> {
            if (!player.hasPermission(Access.ALL)) {
                player.sendMessage(Text.error("You don't have permission to do that."));
                return;
            }
            try {
                onClick.accept(player, view);
            } catch (IllegalArgumentException | ArithmeticException e) {
                player.sendMessage(Text.error(e.getMessage() == null ? "That value is too large." : e.getMessage()));
            }
        });
    }

    public static ActionButton closeButton(String label) {
        return ActionButton.create(Text.of(label, Text.OFF), null, 150, null);
    }

    public static DialogBody text(Component message) {
        return DialogBody.plainMessage(message, 320);
    }

    public static DialogBody item(ItemStack stack, Component description) {
        var builder = DialogBody.item(stack).showDecorations(true).showTooltip(true);
        if (description != null) builder.description(DialogBody.plainMessage(description, 260));
        return builder.build();
    }

    public static DialogInput textInput(String key, String label, String initial, int maxLength, int width) {
        return DialogInput.text(key, Component.text(label))
            .initial(initial == null ? "" : initial)
            .maxLength(Math.max(1, maxLength))
            .width(Math.max(60, width))
            .build();
    }

    public static DialogInput boolInput(String key, String label, boolean initial) {
        return DialogInput.bool(key, Component.text(label))
            .initial(initial)
            .build();
    }

    public static DialogInput rangeInput(String key, String label, float min, float max, float initial, float step, int width) {
        float clamped = Math.max(min, Math.min(max, initial));
        return DialogInput.numberRange(key, Component.text(label), min, max)
            .initial(clamped)
            .step(step)
            .width(Math.max(80, width))
            .build();
    }

    public record Choice(String id, Component label) {
        public static Choice of(String id, String label) { return new Choice(id, Component.text(label)); }
    }

    public static DialogInput selectInput(String key, String label, List<Choice> choices, String currentId, int width) {
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>(choices.size());
        boolean matched = false;
        for (Choice c : choices) {
            boolean init = c.id().equalsIgnoreCase(currentId);
            matched |= init;
            entries.add(SingleOptionDialogInput.OptionEntry.create(c.id(), c.label(), init));
        }
        if (!matched && !entries.isEmpty()) {
            Choice first = choices.getFirst();
            entries.set(0, SingleOptionDialogInput.OptionEntry.create(first.id(), first.label(), true));
        }
        return DialogInput.singleOption(key, Component.text(label), entries)
            .width(Math.max(80, width))
            .build();
    }

    public static String textValue(DialogResponseView view, String key, String fallback) {
        String value = view.getText(key);
        return value == null ? fallback : value.trim();
    }

    public static boolean boolValue(DialogResponseView view, String key, boolean fallback) {
        Boolean value = view.getBoolean(key);
        return value == null ? fallback : value;
    }

    public static float floatValue(DialogResponseView view, String key, float fallback) {
        Float value = view.getFloat(key);
        return value == null ? fallback : value;
    }
}
