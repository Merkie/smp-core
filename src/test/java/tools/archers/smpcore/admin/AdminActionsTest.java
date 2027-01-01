package tools.archers.smpcore.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.InputStreamReader;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import tools.archers.smpcore.admin.AdminActions.Change;
import tools.archers.smpcore.admin.AdminActions.Op;

class AdminActionsTest {
    @Test
    void givesTakesAndSets() {
        assertEquals(new Change(100, 150), AdminActions.change(100, Op.GIVE, 50));
        assertEquals(new Change(100, 50), AdminActions.change(100, Op.TAKE, 50));
        assertEquals(new Change(100, 0), AdminActions.change(100, Op.TAKE, Long.MAX_VALUE));
        assertEquals(new Change(100, 0), AdminActions.change(100, Op.SET, 0));
        assertEquals(new Change(0, Long.MAX_VALUE), AdminActions.change(0, Op.GIVE, Long.MAX_VALUE));
    }

    @Test
    void refusesWhatMakesNoSense() {
        assertThrows(ArithmeticException.class, () -> AdminActions.change(1, Op.GIVE, Long.MAX_VALUE));
        for (Op op : Op.values()) assertThrows(IllegalArgumentException.class, () -> AdminActions.change(100, op, -1));
        assertThrows(IllegalArgumentException.class, () -> AdminActions.change(100, Op.GIVE, 0));
        assertThrows(IllegalArgumentException.class, () -> Op.parse("steal"));
    }

    @Test
    void refusesNumbersThatNoListingHas() {
        assertEquals(1, AdminActions.number(1));
        for (long id : new long[] {0, -1, Long.MIN_VALUE}) assertThrows(IllegalArgumentException.class, () -> AdminActions.number(id));
    }

    @Test
    void pluginYmlHasEveryPart() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/'); // the names have dots
        yaml.load(new InputStreamReader(getClass().getResourceAsStream("/plugin.yml")));
        Set<String> parts = Set.of(Access.MONEY, Access.SHARDS, Access.KEYS, Access.PLUS, Access.ITEMS, Access.HOMES, Access.TEAMS, Access.MARKET);
        assertEquals(parts, yaml.getConfigurationSection("permissions/smpcore.admin/children").getKeys(false));
        for (String part : parts) assertEquals("op", yaml.getString("permissions/" + part + "/default"));
    }
}
