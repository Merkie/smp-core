package tools.archers.smpcore;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.junit.jupiter.api.Test;

class TextTest {
    /** All but the last three as BagelSMP wrote them in its chat and menus. */
    @Test
    void pluralsReadLikeBagelSmps() {
        for (String name : List.of("Nether Warts", "Blaze Powders", "End Stones", "Blackstones", "Red Sands", "Redstone Torches", "Glass Bottles"))
            assertEquals(name, Text.plural(name.endsWith("ches") ? name.substring(0, name.length() - 2) : name.substring(0, name.length() - 1)));
        for (String name : List.of("Cactus", "Clay", "Cobblestone", "Sand", "Stone", "Sugar Cane", "Wheat")) assertEquals(name, Text.plural(name));
        assertEquals("Potions of Healing", Text.plural("Potion of Healing"));
        assertEquals("Poppies", Text.plural("Poppy"));
        assertEquals("Potatoes", Text.plural("Potato"));
    }

    @Test
    void gradientMatchesBagelSmpsSidebarTitle() {
        // BagelSMP's sidebar title, letter by letter, as its server sent it
        Component title = Text.gradient("Bagel SMP", TextColor.fromHexString("#FFB347"), TextColor.fromHexString("#FFCC33"));
        List<String> colors = title.children().stream().map(c -> c.color().asHexString().toUpperCase()).toList();
        assertEquals(List.of("#FFB347", "#FFB645", "#FFB942", "#FFBC40", "#FFC03D", "#FFC33B", "#FFC638", "#FFC936", "#FFCC33"), colors);
    }
}
