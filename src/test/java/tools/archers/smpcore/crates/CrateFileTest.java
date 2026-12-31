package tools.archers.smpcore.crates;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.archers.smpcore.Database;

public class CrateFileTest {
    /** The crates.yml that comes with the plugin, which must have nothing wrong with it. */
    public static List<CrateType> shipped() {
        List<String> problems = new ArrayList<>();
        var crates = CrateFile.read(YamlConfiguration.loadConfiguration(new InputStreamReader(
            CrateFileTest.class.getResourceAsStream("/crates.yml"), StandardCharsets.UTF_8)), problems);
        assertEquals(List.of(), problems);
        return crates;
    }

    private static List<String> problems(String yaml) throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString(yaml);
        List<String> problems = new ArrayList<>();
        CrateFile.read(config, problems);
        return problems;
    }

    @Test
    void shippedCratesAreBagelSmpsFourChoiceCrates() {
        var crates = shipped();
        assertEquals(List.of("common", "prime", "gold", "amethyst"), crates.stream().map(c -> c.id).toList());
        assertEquals(List.of("Common Crate", "Prime Crate", "Gold Crate", "Amethyst Crate"), crates.stream().map(CrateType::crateName).toList());
        assertEquals(List.of(7, 7, 9, 9), crates.stream().map(c -> c.rewards().size()).toList());
        assertTrue(crates.stream().allMatch(c -> c.mode == CrateType.Mode.CHOOSE));
        assertEquals(0x6E3AAD, crates.getLast().color.value());
        assertEquals("Zombified Piglin Spawner", crates.get(2).rewards().get(6).label());
        assertEquals("Amethyst Tree Chopper", crates.getLast().rewards().getFirst().label());
    }

    @Test
    void saysWhereAndWhatIsWrong() throws Exception {
        assertEquals(List.of("crates.yml has no list of crates (crates:)."), problems("crate: {}"));
        assertEquals(List.of(
            "a: a crate has no \"colour\". It can have name, color, block, mode and rewards.",
            "a: it needs a color like \"#FFC53D\", in quotes.",
            "a: mode is choose (the player picks) or random, not dice.",
            "a, reward 1: there is no item called diamond_swrod.",
            "a, reward 2: \"enchant\" doesn't go with item.",
            "a, reward 3: it gives money and shards at once. Use one of item, amethyst, spawners, custom, money, shards or experience.",
            "a, reward 4: spawners is a list, like [creeper, pig].",
            "a, reward 5: weight is a whole number from 1 to 1000000, not 0.",
            "a: it has no rewards."), problems("""
            crates:
              a:
                colour: red
                mode: dice
                rewards:
                  - {item: diamond_swrod}
                  - {item: diamond_sword, enchant: {sharpness: 5}}
                  - {money: 5, shards: 5}
                  - {spawners: pig}
                  - {money: 5k, weight: 0}
            """));
    }

    @Test
    void rollsByWeightAndLeavesOutItemsThatNoPluginProvides() throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString("""
            crates:
              a:
                color: "#FFFFFF"
                mode: random
                rewards:
                  - {money: 1, weight: 3}
                  - {shards: 1, weight: 1}
                  - {custom: "test:none", weight: 100}
            """);
        var crate = CrateFile.read(config, new ArrayList<>()).getFirst();
        assertEquals(2, crate.rewards().size());
        assertEquals(List.of("test:none"), crate.missing());
        var random = new SplittableRandom(1);
        int money = 0;
        for (int i = 0; i < 10_000; i++) if (crate.roll(random).money() > 0) money++;
        assertEquals(0.75, money / 10_000.0, 0.02);
    }

    @Test
    void renamingAddsToKeysThatExist(@TempDir Path folder) throws Exception {
        CrateType.use(shipped());
        CrateType gold = CrateType.named("gold"), common = CrateType.named("common");
        UUID both = UUID.randomUUID(), one = UUID.randomUUID();
        try (var db = new Database(folder.resolve("rename.db").toFile())) {
            var crates = new Crates(db);
            db.update("INSERT INTO crate_keys VALUES (?, 'old', 3), (?, 'old', 2), (?, 'gold', 5)", both, one, both);
            crates.setKeys(one, common, 7);
            assertEquals(2, crates.rename("old", gold));
            assertEquals(8, crates.keys(both, gold));
            assertEquals(2, crates.keys(one, gold));
            assertEquals(7, crates.keys(one, common));
            assertEquals(0, crates.rename("old", gold));
            assertEquals(8, crates.keys(both, gold));
        }
    }

    @Test
    void menusAreCentered() {
        assertEquals(List.of(10, 11, 12, 13, 14, 15, 16), slots(7, 9));
        assertEquals(List.of(9, 10, 11, 12, 13, 14, 15, 16, 17), slots(9, 9));
        assertEquals(List.of(12, 14), slots(2, 9));
        assertEquals(List.of(9, 10, 11, 12, 13, 14, 15, 16, 17, 22), slots(10, 9));
        assertEquals(List.of(10, 12, 14, 16), slots(4, 0));
        assertEquals(List.of(9, 11, 13, 15, 17), slots(5, 0));
        assertEquals(List.of(11, 12, 13, 14, 15, 20, 21, 22, 23, 24), slots(10, CrateMenu.width(10)));
        assertEquals(List.of(10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25), slots(14, CrateMenu.width(14)));
        assertEquals(List.of(5, 7, 7, 9, 9), List.of(CrateMenu.width(1), CrateMenu.width(7), CrateMenu.width(17), CrateMenu.width(29), CrateMenu.width(36)));
        assertEquals("33.3%", CrateMenu.chance(1, 3));
        assertEquals("10%", CrateMenu.chance(1, 10));
        assertEquals("0.25%", CrateMenu.chance(1, 400));
    }

    private static List<Integer> slots(int count, int width) {
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < count; i++) slots.add(CrateMenu.slot(i, count, width));
        return slots;
    }
}
