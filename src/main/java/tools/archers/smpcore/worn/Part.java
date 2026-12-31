package tools.archers.smpcore.worn;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One cuboid of a worn model: a block, or an item, stretched to {@code size} and turned about its own middle. With neither,
 * it is a panel: a flat face of one color, drawn from the front only (see {@link #panels}).
 * Coordinates are blocks around a standing player who looks ahead: the origin is between the feet, +Y is up,
 * +Z ahead and +X the player's left. The eyes are at 1.62, the head turns about 1.41.
 *
 * @param onHead whether it turns with the head instead of the body
 * @param color what the wearer sees of it, 0xRRGGBB, or null for nothing
 * @param light 0 to 15 to shine by itself, or -1 for the light around the player
 */
public record Part(String block, String item, Integer color, String group, boolean onHead, int light, Vector3f at, Quaternionf turn, Vector3f size) {
    /** Where the head and body are joined. The game draws a player at 15/16 of the model's size. */
    static final float NECK = 1.501f * 0.9375f;
    private static final float PIXEL = 0.9375f / 16;
    /** When sneaking the whole model sinks by 2/16 of a block, the head by 4.2 pixels more and the body by 3.2, leaning by half a radian. */
    private static final float SNEAKING_HEAD = NECK - 0.125f - 4.2f * PIXEL;
    private static final float SNEAKING_BODY = NECK - 0.125f - 3.2f * PIXEL;
    private static final float SNEAKING_LEAN = 0.5f;
    /** Riders sit on top of the player's hitbox. */
    private static final float SEAT = 1.8f, SNEAKING_SEAT = 1.5f;

    /** How a group of parts is moved from where the file has it: turned and grown about a point. */
    public record Move(Vector3f about, Quaternionf turn, float grow) {
        public static final Move NONE = new Move(new Vector3f(), new Quaternionf(), 1);

        public static Move turn(Vector3f about, float x, float y, float z) {
            return new Move(about, rotation(x, y, z), 1);
        }

        Move towards(Move to, float share) {
            return new Move(to.about, new Quaternionf(turn).slerp(to.turn, share), grow + (to.grow - grow) * share);
        }
    }

    /**
     * Reads {@code {"parts": [{"block": "gold_block", "at": [x, y, z], "size": [x, y, z], "rotate": [x, y, z]}]}}. Optional: "item"
     * instead of "block", "group", "rotate" (degrees about x, then y, then z), "on": "head", "light", and "color": "#RRGGBB".
     */
    public static List<Part> read(InputStream file) {
        try (var reader = new InputStreamReader(file, StandardCharsets.UTF_8)) {
            List<Part> parts = new ArrayList<>();
            for (JsonElement element : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("parts")) {
                JsonObject part = element.getAsJsonObject();
                Vector3f turn = part.has("rotate") ? vector(part.getAsJsonArray("rotate")) : new Vector3f();
                parts.add(new Part(text(part, "block"), text(part, "item"), part.has("color") ? Integer.valueOf(text(part, "color").substring(1), 16) : null, part.has("group") ? text(part, "group") : "", "head".equals(text(part, "on")),
                    part.has("light") ? part.get("light").getAsInt() : -1, vector(part.getAsJsonArray("at")), rotation(turn.x, turn.y, turn.z), vector(part.getAsJsonArray("size"))));
            }
            return List.copyOf(parts);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String text(JsonObject part, String key) {
        return part.has(key) ? part.get(key).getAsString() : null;
    }

    private static Vector3f vector(JsonArray three) {
        return new Vector3f(three.get(0).getAsFloat(), three.get(1).getAsFloat(), three.get(2).getAsFloat());
    }

    private static Quaternionf rotation(float x, float y, float z) {
        return new Quaternionf().rotationZYX((float) Math.toRadians(z), (float) Math.toRadians(y), (float) Math.toRadians(x));
    }

    /**
     * The transformation of a display that rides the player and faces the way the body or head does.
     *
     * @param pitch how far the head looks down, in degrees. The display itself can't tilt: it would turn about the player's top, not the neck
     */
    public Transformation place(Move move, boolean sneaking, float pitch) {
        Vector3f middle = new Vector3f(at);
        Quaternionf rotation = new Quaternionf(turn);
        turn(middle.sub(move.about).mul(move.grow).add(move.about), rotation, move.about, move.turn);
        Quaternionf lean = new Quaternionf().rotateX(onHead ? (float) Math.toRadians(pitch) : sneaking ? SNEAKING_LEAN : 0);
        turn(middle, rotation, new Vector3f(0, NECK, 0), lean);
        middle.y += sneaking ? (onHead ? SNEAKING_HEAD : SNEAKING_BODY) - NECK - SNEAKING_SEAT : -SEAT;
        Vector3f scale = new Vector3f(size).mul(move.grow);
        // Blocks are drawn from their corner, items around their middle. A panel is the background behind a space: 5 by 10 pixels
        // of 1/40 block, from its bottom edge and half a pixel to the side
        if (block != null) middle.sub(rotation.transform(new Vector3f(scale).mul(0.5f)));
        else if (item == null) {
            scale.set(scale.x / 0.125f, scale.y / 0.25f, 1);
            middle.sub(rotation.transform(new Vector3f(0.0125f * scale.x, 0.125f * scale.y, 0)));
        }
        return new Transformation(middle, rotation, scale, new Quaternionf());
    }

    // --- What the wearer sees

    private static final float EYES = 1.62f, SNEAKING_EYES = 1.27f;
    /** The camera needs a moment to come down with a sneaking player. Whoever looks up higher than this may see a face for a tick. */
    private static final float EYES_LATE = 0.3f;
    private static final int LATE_FROM_PITCH = -40;
    private static final float CLEAR = 0.03f;

    /**
     * What the wearer may see of a model: the front face of every part that has a color. In third person the camera is always
     * straight ahead or straight behind, and a panel shows from its front only. So it never covers the wearer's own view.
     */
    static List<Part> panels(List<Part> parts) {
        List<Part> panels = new ArrayList<>();
        for (Part part : parts) {
            if (part.color == null) continue;
            Vector3f way = part.turn.transform(new Vector3f(0, 0, 1));
            Vector3f middle = new Vector3f(way).mul(part.size.z / 2).add(part.at);
            if (seenByEyes(middle, way, part.onHead)) continue;
            panels.add(new Part(null, null, part.color, part.group, part.onHead, part.light, middle, part.turn, new Vector3f(part.size.x, part.size.y, 0)));
        }
        return List.copyOf(panels);
    }

    /** Whether a face that looks this way could ever show in the wearer's own view. */
    private static boolean seenByEyes(Vector3f middle, Vector3f way, boolean onHead) {
        List<Vector3f> eyes = new ArrayList<>();
        if (onHead) {
            // Wherever the head turns, and however late the panel follows it, the eyes stay this far from the neck
            if (toward(new Vector3f(0, NECK, 0), middle, way) > NECK - EYES - CLEAR) return true;
            for (int pitch = LATE_FROM_PITCH; pitch <= 90; pitch += 10)
                eyes.add(new Vector3f(0, EYES - NECK + EYES_LATE, 0).rotateX((float) Math.toRadians(-pitch)).add(0, NECK, 0));
        } else {
            for (float late : new float[] {0, EYES_LATE}) {
                eyes.add(new Vector3f(0, EYES + late, 0));
                eyes.add(new Vector3f(0, SNEAKING_EYES - SNEAKING_BODY + late, 0).rotateX(-SNEAKING_LEAN).add(0, NECK, 0));
            }
        }
        return eyes.stream().anyMatch(eye -> toward(eye, middle, way) > -CLEAR);
    }

    /** How far a point is in front of a face, or behind it if below 0. */
    private static float toward(Vector3f point, Vector3f middle, Vector3f way) {
        return point.sub(middle).dot(way);
    }

    private static void turn(Vector3f point, Quaternionf rotation, Vector3f about, Quaternionf by) {
        by.transform(point.sub(about)).add(about);
        rotation.premul(by);
    }
}
