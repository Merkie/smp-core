package tools.archers.smpcore.cupid;

import java.util.ArrayList;
import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The Cupid model as plain geometry: two feathered wings, a big bow with a heart arrow, a heart on
 * the bow and a small halo, all block displays riding the wearer. Coordinates are the display's
 * own frame at the player's passenger point (the top of their hitbox): +Y up, +Z the way the
 * player faces, so the back is -Z and +X is the player's left. No server calls here, so tests and
 * the preview renderer read the same parts the server spawns.
 */
public final class CupidShape {
    public enum Group { LEFT_WING, RIGHT_WING, BOW, HEART, HEART_TRIM, HALO }

    /** One cuboid at rest: a block stretched to {@code size}, turned by {@code rotation} about its center. */
    public record Part(Group group, String block, Vector3f center, Quaternionf rotation, Vector3f size) {}

    /** Where a part goes in one pose, ready for Display#setTransformation. */
    public record Placement(Vector3f translation, Quaternionf rotation, Vector3f scale) {}

    /** How the model is held: wings swung back by {@code flap} degrees, heart grown by {@code beat}, back leaning when sneaking. */
    public record Pose(float flap, float beat, boolean sneaking) {}

    private static final String FEATHER = "snow_block";
    private static final String FEATHER_SHADE = "white_concrete";
    private static final String FEATHER_TIP = "pink_wool";
    private static final String LIMB = "pink_concrete";
    private static final String GOLD = "gold_block";
    private static final String STRING = "snow_block";
    private static final String SHAFT = "stripped_birch_wood";
    public static final String HEART = "red_concrete";

    /** The neck, which the body turns about when a player sneaks. */
    private static final Vector3f NECK = new Vector3f(0f, -0.394f, 0f);
    private static final float SNEAK_LEAN = 0.5f;

    private CupidShape() {}

    public static List<Part> parts() {
        return Built.PARTS;
    }

    /** Built on first use, once every constant below is set. */
    private static final class Built {
        static final List<Part> PARTS = build();
    }

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        wings(parts);
        bow(parts);
        heart(parts);
        halo(parts);
        return List.copyOf(parts);
    }

    public static Placement place(Part part, Pose pose) {
        Vector3f center = new Vector3f(part.center());
        Quaternionf rotation = new Quaternionf(part.rotation());
        Vector3f size = new Vector3f(part.size());
        switch (part.group()) {
            case LEFT_WING -> turn(center, rotation, HINGE, new Quaternionf().rotateY(rad(pose.flap())));
            case RIGHT_WING -> turn(center, rotation, new Vector3f(-HINGE.x, HINGE.y, HINGE.z), new Quaternionf().rotateY(rad(-pose.flap())));
            case HEART, HEART_TRIM -> {
                center.sub(HEART_CENTER).mul(pose.beat()).add(HEART_CENTER);
                size.mul(pose.beat());
            }
            default -> {}
        }
        if (pose.sneaking()) {
            // The head dips without leaning, so the halo only follows it down
            if (part.group() == Group.HALO) center.add(0f, -0.03f, 0f);
            else turn(center, rotation, NECK, new Quaternionf().rotateX(SNEAK_LEAN));
        }
        Vector3f translation = new Vector3f(center).sub(rotation.transform(new Vector3f(size).mul(0.5f)));
        return new Placement(translation, rotation, size);
    }

    private static void turn(Vector3f center, Quaternionf rotation, Vector3f pivot, Quaternionf by) {
        center.sub(pivot);
        by.transform(center);
        center.add(pivot);
        rotation.premul(by);
    }

    // --- Wings: pixel art, drawn for the left wing with the hinge at the left edge

    private static final Vector3f HINGE = new Vector3f(0.09f, -0.56f, -0.215f);
    private static final float WING_PIXEL = 0.078f;
    private static final int HINGE_ROW = 7;
    // # feather, + shaded gap between feathers, o pink tip
    private static final String[] WING_ROWS = {
        ".........###..",
        ".......######.",
        ".....########o",
        "...#########oo",
        "..##########+.",
        ".##########+oo",
        "##########+oo.",
        "#########+##o.",
        "########+#oo..",
        ".######+##o...",
        "..####+#oo....",
        "...##+#oo.....",
        ".....oo.......",
    };

    private static void wings(List<Part> parts) {
        List<Part> left = new ArrayList<>();
        pixels(left, Group.LEFT_WING, WING_ROWS, 0.05f);
        for (Part p : left) {
            parts.add(p);
            Vector3f c = p.center();
            parts.add(new Part(Group.RIGHT_WING, p.block(), new Vector3f(-c.x, c.y, c.z), new Quaternionf(p.rotation()), new Vector3f(p.size())));
        }
    }

    private static void pixels(List<Part> out, Group group, String[] rows, float thickness) {
        for (Run r : runs(rows)) {
            String block = switch (r.pixel()) {
                case '+' -> FEATHER_SHADE;
                case 'o' -> FEATHER_TIP;
                default -> FEATHER;
            };
            float x = HINGE.x + (r.col() + r.width() / 2f) * WING_PIXEL;
            float y = HINGE.y + (HINGE_ROW - r.row() - r.height() / 2f) * WING_PIXEL;
            // Gaps sit a little deeper so the feathers read as separate
            float t = r.pixel() == '+' ? thickness * 0.7f : thickness;
            out.add(new Part(group, block, new Vector3f(x, y, HINGE.z), new Quaternionf(),
                new Vector3f(r.width() * WING_PIXEL, r.height() * WING_PIXEL, t)));
        }
    }

    record Run(char pixel, int row, int col, int width, int height) {}

    /** Splits pixel art into few same-colored rectangles: each one is an entity. */
    static List<Run> runs(String[] rows) {
        boolean[][] used = new boolean[rows.length][];
        for (int r = 0; r < rows.length; r++) used[r] = new boolean[rows[r].length()];
        List<Run> out = new ArrayList<>();
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) {
                char pixel = rows[r].charAt(c);
                if (pixel == '.' || used[r][c]) continue;
                int width = 1;
                while (free(rows, used, r, c + width, pixel)) width++;
                int height = 1;
                while (rowFree(rows, used, r + height, c, width, pixel)) height++;
                for (int y = r; y < r + height; y++) for (int x = c; x < c + width; x++) used[y][x] = true;
                out.add(new Run(pixel, r, c, width, height));
            }
        }
        return out;
    }

    private static boolean free(String[] rows, boolean[][] used, int r, int c, char pixel) {
        return r < rows.length && c < rows[r].length() && !used[r][c] && rows[r].charAt(c) == pixel;
    }

    private static boolean rowFree(String[] rows, boolean[][] used, int r, int c, int width, char pixel) {
        for (int x = c; x < c + width; x++) if (!free(rows, used, r, x, pixel)) return false;
        return true;
    }

    // --- Bow: a recurve across the back with gold grip and tips, a string, and a heart arrow

    private static final Vector3f BOW_CENTER = new Vector3f(0f, -0.72f, -0.38f);
    private static final float BOW_TILT = 52f;
    // One limb from the grip to the tip: x along the bow, y the way it bends
    private static final float[][] LIMB_POINTS = {{0f, 0.12f}, {0.2f, 0.16f}, {0.42f, 0.11f}, {0.6f, -0.02f}, {0.72f, -0.14f}, {0.82f, -0.12f}};
    private static final float[] LIMB_WIDTH = {0.12f, 0.115f, 0.1f, 0.085f, 0.07f};

    private static void bow(List<Part> parts) {
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < LIMB_WIDTH.length; i++) {
                Vector3f from = new Vector3f(side * LIMB_POINTS[i][0], LIMB_POINTS[i][1], 0f);
                Vector3f to = new Vector3f(side * LIMB_POINTS[i + 1][0], LIMB_POINTS[i + 1][1], 0f);
                bar(parts, LIMB, from, to, LIMB_WIDTH[i], 0.09f - i * 0.003f, 0.03f);
            }
            float[] tip = LIMB_POINTS[LIMB_POINTS.length - 1];
            onBow(parts, GOLD, new Vector3f(side * tip[0], tip[1], 0f), 45f, new Vector3f(0.1f, 0.1f, 0.1f));
            float[] band = LIMB_POINTS[2];
            onBow(parts, GOLD, new Vector3f(side * band[0], band[1], 0f), side * -28f, new Vector3f(0.05f, 0.14f, 0.12f));
        }
        float nock = LIMB_POINTS[4][1];
        bar(parts, STRING, new Vector3f(-0.72f, nock, 0f), new Vector3f(0.72f, nock, 0f), 0.022f, 0.022f, 0f);
        // The arrow lies across the bow behind the heart
        bar(parts, SHAFT, new Vector3f(0f, -0.42f, -0.03f), new Vector3f(0f, 0.52f, -0.03f), 0.04f, 0.04f, 0f);
        onBow(parts, FEATHER_TIP, new Vector3f(-0.04f, -0.36f, -0.03f), 35f, new Vector3f(0.05f, 0.16f, 0.03f));
        onBow(parts, FEATHER_TIP, new Vector3f(0.04f, -0.36f, -0.03f), -35f, new Vector3f(0.05f, 0.16f, 0.03f));
        // Arrowhead: two crossed bars make a small heart with its point leading
        onBow(parts, HEART, new Vector3f(-0.035f, 0.52f, -0.035f), -45f, new Vector3f(0.09f, 0.17f, 0.06f));
        onBow(parts, HEART, new Vector3f(0.035f, 0.52f, -0.036f), 45f, new Vector3f(0.09f, 0.17f, 0.06f));
    }

    private static void bar(List<Part> parts, String block, Vector3f from, Vector3f to, float width, float depth, float overlap) {
        float angle = (float) Math.toDegrees(Math.atan2(to.y - from.y, to.x - from.x));
        onBow(parts, block, new Vector3f(from).add(to).mul(0.5f), angle, new Vector3f(from.distance(to) + overlap, width, depth));
    }

    private static void onBow(List<Part> parts, String block, Vector3f point, float angle, Vector3f size) {
        Quaternionf tilt = new Quaternionf().rotateZ(rad(BOW_TILT));
        Vector3f center = tilt.transform(new Vector3f(point)).add(BOW_CENTER);
        parts.add(new Part(Group.BOW, block, center, new Quaternionf(tilt).rotateZ(rad(angle)), size));
    }

    // --- Heart: pixel art over the bow's grip with a white outline, the part that beats and blinks

    private static final Vector3f HEART_CENTER = new Vector3f(0f, -0.68f, -0.48f);
    private static final float HEART_PIXEL = 0.062f;
    private static final String[] HEART_ROWS = {
        ".##.##.",
        "#######",
        "#######",
        ".#####.",
        "..###..",
        "...#...",
    };

    private static void heart(List<Part> parts) {
        for (Run r : runs(HEART_ROWS)) {
            Vector3f center = heartPoint(r.col() + r.width() / 2f, r.row() + r.height() / 2f, 0f);
            Vector3f size = new Vector3f(r.width() * HEART_PIXEL, r.height() * HEART_PIXEL, 0.08f);
            parts.add(new Part(Group.HEART, HEART, center, new Quaternionf(), size));
            parts.add(new Part(Group.HEART_TRIM, FEATHER, new Vector3f(center).add(0f, 0f, 0.015f), new Quaternionf(),
                new Vector3f(size).add(0.05f, 0.05f, -0.03f)));
        }
        // From behind, the viewer's left is the player's left (+X)
        parts.add(new Part(Group.HEART_TRIM, FEATHER, heartPoint(5.5f, 1.5f, -0.042f), new Quaternionf(), new Vector3f(HEART_PIXEL, HEART_PIXEL, 0.01f)));
    }

    private static Vector3f heartPoint(float col, float row, float depth) {
        return new Vector3f((col - 3.5f) * HEART_PIXEL, (3f - row) * HEART_PIXEL, depth).add(HEART_CENTER);
    }

    // --- Halo: a gold ring floating just over the head

    private static final int HALO_SIDES = 8;

    private static void halo(List<Part> parts) {
        float radius = 0.23f;
        float side = (float) (2 * radius * Math.tan(Math.PI / HALO_SIDES)) + 0.03f;
        for (int i = 0; i < HALO_SIDES; i++) {
            Quaternionf turn = new Quaternionf().rotateY(rad(360f * i / HALO_SIDES));
            Vector3f center = turn.transform(new Vector3f(0f, 0f, radius)).add(0f, 0.2f, 0f);
            parts.add(new Part(Group.HALO, GOLD, center, turn, new Vector3f(side, 0.04f, 0.045f)));
        }
    }

    private static float rad(float degrees) {
        return (float) Math.toRadians(degrees);
    }
}
