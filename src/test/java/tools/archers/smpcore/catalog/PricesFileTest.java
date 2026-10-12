package tools.archers.smpcore.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** The bundled prices.yml: every entry well formed. (Item ids are checked against the server when it loads.) */
class PricesFileTest {
    @Test
    void everyEntryIsWellFormed() {
        YamlConfiguration prices = YamlConfiguration.loadConfiguration(
            new InputStreamReader(getClass().getResourceAsStream("/prices.yml"), StandardCharsets.UTF_8));
        assertEquals(1348, prices.getKeys(false).size());
        for (String key : prices.getKeys(false)) {
            ConfigurationSection entry = prices.getConfigurationSection(key);
            assertTrue(key.matches("[a-z0-9_]+(\\[[a-z0-9_]+(=\\d+)?])?"), key);
            assertTrue(entry.getDouble("price") >= 0, key); // BagelSMP lists a few books at $0
            SellCategory.valueOf(entry.getString("category").toUpperCase());
            Group.parse(entry.getString("group"));
        }
        assertEquals(120.0, prices.getDouble("diamond.price"));
    }

    @Test
    void namesReadNaturally() {
        assertEquals("Stone Sword", Catalog.name("stone_sword"));
        assertEquals("Sharpness V Book", Catalog.name("enchanted_book[sharpness=5]"));
        assertEquals("Splash Potion of Healing (Strong)", Catalog.name("splash_potion[strong_healing]"));
    }
}
