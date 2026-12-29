package tools.archers.smpcore.cupid;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class CupidShapeTest {
    private static final List<CupidShape.Pose> POSES = List.of(
        new CupidShape.Pose(CupidModel.WINGS_OPEN, 1f, false), new CupidShape.Pose(CupidModel.WINGS_BACK, CupidModel.BEAT, false),
        new CupidShape.Pose(CupidModel.WINGS_OPEN, 1f, true), new CupidShape.Pose(CupidModel.WINGS_BACK, CupidModel.BEAT, true));

    @Test
    void modelStaysBehindThePlayerAndCloseToTheirBack() {
        assertTrue(CupidShape.parts().size() <= 130, "each part is an entity: " + CupidShape.parts().size());
        for (var pose : POSES) for (var p : CupidShape.parts()) {
            var at = CupidShape.place(p, pose);
            var center = at.rotation().transform(new org.joml.Vector3f(at.scale()).mul(0.5f)).add(at.translation());
            if (p.group() != CupidShape.Group.HALO && !pose.sneaking()) assertTrue(center.z < -0.15f, p + " pokes through the player");
            assertTrue(center.length() < 1.7f, p + " floats too far away");
            assertTrue(Math.abs(at.rotation().lengthSquared() - 1f) < 1e-3f);
        }
    }

    @Test
    void pixelArtIsFullyCoveredOnce() {
        String[] art = {".##o", "###o", "#+.."};
        int area = CupidShape.runs(art).stream().mapToInt(r -> r.width() * r.height()).sum();
        assertEquals(9, area);
    }

    /** The preview renderer reads these files; it draws exactly what the server spawns. */
    @Test
    void exportForPreview() throws Exception {
        String[] names = {"open", "back", "sneak-open", "sneak-back"};
        for (int i = 0; i < names.length; i++) {
            StringBuilder json = new StringBuilder("[");
            for (var p : CupidShape.parts()) {
                var at = CupidShape.place(p, POSES.get(i));
                var t = at.translation();
                var q = at.rotation();
                var s = at.scale();
                if (json.length() > 1) json.append(',');
                json.append(String.format(Locale.ROOT,
                    "{\"block\":\"%s\",\"group\":\"%s\",\"t\":[%f,%f,%f],\"q\":[%f,%f,%f,%f],\"s\":[%f,%f,%f]}",
                    p.block(), p.group(), t.x, t.y, t.z, q.x, q.y, q.z, q.w, s.x, s.y, s.z));
            }
            Files.writeString(Path.of("build", "cupid-" + names[i] + ".json"), json.append(']').toString());
        }
    }
}
