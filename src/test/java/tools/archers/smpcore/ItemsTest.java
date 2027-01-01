package tools.archers.smpcore;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;

class ItemsTest {
    @Test
    void sizeIsWhatTheDataUnpacksTo() throws IOException {
        byte[] packed = gzip(new byte[10_000]); // zeros pack to almost nothing
        assertTrue(packed.length < 100);
        assertTrue(Items.isLargerThan(packed, 9_999));
        assertFalse(Items.isLargerThan(packed, 10_000));
        assertFalse(Items.isLargerThan(packed, 20_000));
    }

    private static byte[] gzip(byte[] data) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var zip = new GZIPOutputStream(out)) {
            zip.write(data);
        }
        return out.toByteArray();
    }
}
