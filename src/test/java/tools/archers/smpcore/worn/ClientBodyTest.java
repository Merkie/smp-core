package tools.archers.smpcore.worn;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/** The directions here are what a real client shows (docs/worn-models.md). */
class ClientBodyTest {
    /** Somebody at 0, 0 looking south, whose position is told every second tick. */
    private static ClientBody walk(double stepX, double stepZ, float look, int ticks) {
        ClientBody body = new ClientBody(3, 0, 0, 0, 0);
        for (int t = 0; t < ticks; t++) {
            if (t % 2 == 0) body.hear(stepX * t, 0, stepZ * t, look);
            body.tick();
        }
        return body;
    }

    @Test
    void facesTheWayItWalks() {
        assertEquals(0, walk(0, 0.2, 0, 60).yaw(), 1);
        // Walking to the south-west while looking south
        assertEquals(45, walk(-0.15, 0.15, 0, 60).yaw(), 3);
    }

    @Test
    void turnsAtMostFiftyDegreesFromTheHead() {
        assertEquals(50, walk(-0.2, 0, 0, 60).yaw(), 0.1);
        assertEquals(40, walk(0, 0, 90, 10).yaw(), 0.1);
    }

    @Test
    void walksBackwardsWithoutTurningAround() {
        assertEquals(0, walk(0, -0.2, 0, 60).yaw(), 1);
    }

    @Test
    void swingTwistsTheBodyAndEndsStraight() {
        ClientBody body = new ClientBody(3, 0, 0, 0, 0);
        body.swing(6, false);
        float most = 0;
        for (int t = 0; t < 7; t++) {
            body.tick();
            most = Math.max(most, Math.abs(body.yaw()));
        }
        assertEquals(11, most, 1);
        assertEquals(0, body.yaw(), 0.01);
        assertFalse(body.swinging());
    }

    @Test
    void looksAheadWithoutChangingAnything() {
        ClientBody body = new ClientBody(3, 0, 0, 0, 0);
        body.hear(1, 0, 0, 40);
        float ahead = body.yawIn(2);
        body.tick();
        body.tick();
        assertEquals(body.yaw(), ahead);
    }
}
