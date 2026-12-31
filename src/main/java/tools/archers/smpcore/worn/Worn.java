package tools.archers.smpcore.worn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import tools.archers.smpcore.worn.Part.Move;

/** A model on one player: a display for each part, all riding them. The parts are for others to see, the panels for the wearer. */
public final class Worn {
    /** How far ahead the body's direction is sent, which is also how long a display takes to get there. */
    static final int AHEAD = 2;
    /** The wearer's own game turns the player at once, so their copy hurries after it. */
    private static final int OWN_TICKS = 1;

    private record Piece(Part part, Display display, boolean own) {}

    /** A group on its way from one place to another. */
    private record Motion(Move from, Move to, int start, int end) {
        Move at(int age) {
            return age >= end ? to : from.towards(to, (float) (age - start) / (end - start));
        }
    }

    final WornModel model;
    private final Player player;
    private final List<Piece> pieces = new ArrayList<>();
    private final Map<String, Motion> motions = new HashMap<>();
    /** Groups whose displays haven't been told where they are going. */
    private final Set<String> untold = new HashSet<>();
    private boolean sneaking;
    private float pitch;
    private float ownPitch;
    private int age;

    Worn(Plugin plugin, WornModel model, Player player, float body) {
        this.model = model;
        this.player = player;
        sneaking = player.getPose() == Pose.SNEAKING;
        pitch = ownPitch = ClientBody.sent(player.getPitch());
        for (Part part : model.parts()) {
            Display display = part.block() != null
                ? spawn(part, body, BlockDisplay.class, false, d -> d.setBlock(Bukkit.createBlockData(part.block())))
                : spawn(part, body, ItemDisplay.class, false, d -> d.setItemStack(new ItemStack(Material.matchMaterial(part.item()))));
            player.hideEntity(plugin, display);
            pieces.add(new Piece(part, display, false));
        }
        for (Part panel : model.panels()) {
            Display display = spawn(panel, body, TextDisplay.class, true, d -> {
                d.setVisibleByDefault(false);
                d.text(Component.space());
                d.setBackgroundColor(Color.fromRGB(panel.color()));
            });
            player.showEntity(plugin, display);
            pieces.add(new Piece(panel, display, true));
        }
        for (Piece piece : pieces) player.addPassenger(piece.display);
    }

    private <D extends Display> D spawn(Part part, float body, Class<D> type, boolean own, Consumer<D> look) {
        Location at = player.getLocation();
        at.setYaw(part.onHead() ? player.getYaw() : body);
        at.setPitch(0);
        return player.getWorld().spawn(at, type, display -> {
            look.accept(display);
            display.setPersistent(false);
            display.setTransformation(part.place(Move.NONE, sneaking, pitch));
            // For others, the head's parts take exactly as long to turn as the head
            display.setTeleportDuration(own ? OWN_TICKS : part.onHead() ? ClientBody.GLIDE_TICKS : AHEAD);
            if (part.light() >= 0) display.setBrightness(new Display.Brightness(part.light(), part.light()));
        });
    }

    public Player player() {
        return player;
    }

    /** Ticks since it was put on. */
    public int age() {
        return age;
    }

    /** Moves a group to a new place, over some ticks. */
    public void move(String group, int ticks, Move to) {
        Motion now = motions.get(group);
        motions.put(group, new Motion(now == null ? Move.NONE : now.at(age), to, age, age + ticks));
        untold.add(group);
    }

    /** Makes a group out of another block. */
    public void block(String group, BlockData block) {
        for (Piece piece : pieces) if (piece.part.group().equals(group) && piece.display instanceof BlockDisplay display) display.setBlock(block);
    }

    /**
     * @param sends whether the server tells others about the player in this tick. The model's news goes out only then, so that both arrive together
     * @param swings whether an arm swings, which others hear at once and which twists the body quickly
     * @param body which way others will see the body in a few ticks
     * @param ownBody which way the wearer sees it
     */
    void tick(boolean sends, boolean swings, float body, float ownBody) {
        model.animate(this);
        boolean sneaks = player.getPose() == Pose.SNEAKING;
        if (sneaks != sneaking) {
            // The body leans from one tick to the next, and riders come down in one tick too. Anything that was moving goes on after that
            sneaking = sneaks;
            place(piece -> true, 1);
            motions.forEach((group, motion) -> { if (motion.end > age + 1) untold.add(group); });
        } else {
            Set<String> tell = Set.copyOf(untold);
            untold.clear();
            for (String group : tell) place(piece -> piece.part.group().equals(group), Math.max(1, motions.get(group).end - age));
        }
        float looks = ClientBody.sent(player.getPitch());
        if (looks != ownPitch) {
            ownPitch = looks;
            place(piece -> piece.own && piece.part.onHead(), OWN_TICKS);
        }
        if (sends && looks != pitch) {
            pitch = looks;
            place(piece -> !piece.own && piece.part.onHead(), ClientBody.GLIDE_TICKS);
        }
        for (Piece piece : pieces) {
            boolean onHead = piece.part.onHead();
            if (piece.own || sends || swings && !onHead) piece.display.setRotation(onHead ? player.getYaw() : piece.own ? ownBody : body, 0);
        }
        age++;
    }

    private void place(Predicate<Piece> which, int ticks) {
        for (Piece piece : pieces) {
            if (!which.test(piece)) continue;
            Motion motion = motions.get(piece.part.group());
            piece.display.setInterpolationDelay(0);
            piece.display.setInterpolationDuration(ticks);
            piece.display.setTransformation(piece.part.place(motion == null ? Move.NONE : motion.at(age + ticks), sneaking, piece.own ? ownPitch : pitch));
        }
    }

    /** What others see. */
    Stream<Display> displays() {
        return pieces.stream().filter(piece -> !piece.own).map(Piece::display);
    }

    boolean intact() {
        return pieces.stream().allMatch(piece -> piece.display.isValid() && player.equals(piece.display.getVehicle()));
    }

    void remove() {
        pieces.forEach(piece -> piece.display.remove());
    }
}
