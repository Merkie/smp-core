package tools.archers.smpcore.admin;

import static org.junit.jupiter.api.Assertions.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ConfigOptionsTest {
    @Test
    void everyShippedOptionIsEditableAndDefaultsValidate() throws Exception {
        var config = YamlConfiguration.loadConfiguration(new InputStreamReader(getClass().getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        var leaves = config.getKeys(true).stream().filter(k -> !config.isConfigurationSection(k)).sorted().toList();
        assertEquals(leaves, ConfigOptions.ALL.stream().map(ConfigOptions.Option::path).sorted().toList());
        ConfigOptions.validate(config);
        assertEquals(0.1, config.getDouble("sell-multiplier.step"));
        assertEquals(10000, config.getInt("rtp.radius"));
    }

    @Test
    void rejectsValuesThatBreakEconomyTimersOrMenuLayouts() {
        assertThrows(IllegalArgumentException.class, () -> ConfigOptions.find("auction.tax-percent").orElseThrow().parse("101"));
        assertThrows(IllegalArgumentException.class, () -> ConfigOptions.find("homes.limit").orElseThrow().parse("9"));
        assertThrows(IllegalArgumentException.class, () -> ConfigOptions.find("names.shard-color").orElseThrow().parse("8FD8FF"));
        assertThrows(IllegalArgumentException.class, () -> ConfigOptions.find("names.shards").orElseThrow().parse(""));
        assertThrows(IllegalArgumentException.class, () -> ConfigOptions.find("names.shard-icon").orElseThrow().parse("star"));
        assertThrows(IllegalArgumentException.class, () -> ConfigOptions.find("teleport-delay-seconds").orElseThrow().parse("2147483647"));
        assertThrows(IllegalArgumentException.class, () -> ConfigOptions.find("sell-multiplier.thresholds").orElseThrow().parse("25k,10k"));
        assertEquals(List.of(25000L,150000L), ConfigOptions.find("sell-multiplier.thresholds").orElseThrow().parse("25k,150k"));
        assertEquals(-1200L, ConfigOptions.find("rtp.center-x").orElseThrow().parse("-1.2k"));
    }

    @Test
    void readsAListOfWorlds() {
        var blocked = ConfigOptions.find("homes.blocked-worlds").orElseThrow();
        assertEquals(List.of("world", "my arena"), blocked.parse("world, my arena,,world"));
        assertEquals(List.of(), blocked.parse("none"));
    }
}
