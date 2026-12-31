package tools.archers.smpcore;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class NamesTest {
    @Test
    void shardsAreWrittenAsOnBagelSmp() {
        Names names = Names.load(new YamlConfiguration());
        assertEquals("Earn one shard per minute", "Earn " + names.countInText(1) + " per minute");
        assertEquals("3 shards", names.countInText(3));
        assertEquals("You don't have enough shards.", "You don't have enough " + names.inText() + ".");
        assertEquals("25 Shards", names.count(25));
        assertEquals("shards", names.command());
    }

    @Test
    void anotherNameIsWrittenAsInTheSettings() throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString("names: {shard: Star, shards: Stars}");
        Names names = Names.load(config);
        assertEquals("1 Star", names.countInText(1));
        assertEquals("3 Stars", names.countInText(3));
        assertEquals("0 Stars", names.count(0));
        assertEquals("Stars", names.inText());
        assertEquals("stars", names.command());
        assertEquals("Star Shop", names.fill("{shard} Shop"));
    }
}
