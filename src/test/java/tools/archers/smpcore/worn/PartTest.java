package tools.archers.smpcore.worn;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import tools.archers.smpcore.worn.Part.Move;

class PartTest {
    private static final List<Part> CUPID = Part.read(PartTest.class.getResourceAsStream("/models/cupid.json"));

    private static Vector3f middle(Part part, boolean sneaking, float pitch) {
        var at = part.place(Move.NONE, sneaking, pitch);
        return at.getLeftRotation().transform(new Vector3f(at.getScale()).mul(0.5f)).add(at.getTranslation());
    }

    @Test
    void standingPartsAreWhereTheFileHasThem() {
        for (Part part : CUPID) assertTrue(middle(part, false, 0).add(0, 1.8f, 0).distance(part.at()) < 1e-4, part.toString());
    }

    /** A small part, given by how far below the neck and ahead of it it sits. */
    private static Part part(boolean onHead, float below, float ahead) {
        return new Part("stone", null, null, "", onHead, -1, new Vector3f(0, Part.NECK - below, ahead), new Quaternionf(), new Vector3f(0.1f));
    }

    @Test
    void sneakingSinksTheHeadAndLeansTheBody() {
        assertTrue(middle(part(true, 0, 0.3f), true, 0).add(0, 1.5f, 0).distance(0, Part.NECK - 0.371f, 0.3f) < 0.001);
        assertTrue(middle(part(false, 0, 0), true, 0).add(0, 1.5f, 0).distance(0, Part.NECK - 0.3125f, 0) < 0.001);
        assertTrue(middle(part(false, 0.7f, 0), true, 0).z < -0.3f, "the hips go back");
    }

    @Test
    void theHeadTiltsAboutTheNeck() {
        Vector3f down = middle(part(true, 0, 0.3f), false, 90).add(0, 1.8f, 0);
        assertTrue(down.distance(0, Part.NECK - 0.3f, 0) < 1e-4, down.toString());
    }

    /** The wearer sees glasses from outside, and nothing of them through their own eyes. */
    @Test
    void panelsFaceAwayFromTheEyes() {
        Part plate = new Part("stone", null, 0xFF0000, "", true, -1, new Vector3f(0, 1.7f, 0.35f), new Quaternionf(), new Vector3f(1, 0.4f, 0.08f));
        List<Part> panels = Part.panels(List.of(plate));
        assertTrue(panels.stream().anyMatch(panel -> facing(panel).z > 0.99f), "the front is there");
        for (int pitch = -90; pitch <= 90; pitch += 5) {
            Vector3f eye = new Vector3f(0, 1.62f - 1.407f, 0).rotateX((float) Math.toRadians(-pitch)).add(0, 1.407f, 0);
            for (Part panel : panels) assertTrue(new Vector3f(eye).sub(panel.at()).dot(facing(panel)) < 0, "a face shows at pitch " + pitch);
        }
    }

    private static Vector3f facing(Part panel) {
        return panel.turn().transform(new Vector3f(0, 0, 1));
    }
}
