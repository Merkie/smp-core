package tools.archers.smpcore;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.junit.jupiter.api.Test;

class TextTest {
    @Test
    void gradientMatchesBagelSmpsSidebarTitle() {
        // BagelSMP's sidebar title, letter by letter, as its server sent it
        Component title = Text.gradient("Bagel SMP", TextColor.fromHexString("#FFB347"), TextColor.fromHexString("#FFCC33"));
        List<String> colors = title.children().stream().map(c -> c.color().asHexString().toUpperCase()).toList();
        assertEquals(List.of("#FFB347", "#FFB645", "#FFB942", "#FFBC40", "#FFC03D", "#FFC33B", "#FFC638", "#FFC936", "#FFCC33"), colors);
    }
}
