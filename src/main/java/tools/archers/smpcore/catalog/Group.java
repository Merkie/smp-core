package tools.archers.smpcore.catalog;

import java.util.Locale;

/** The filter groups shared by /worth, /ah, /orders and /sellhistory. */
public enum Group {
    ALL("All"),
    BLOCKS("Blocks"),
    TOOLS("Tools"),
    FOOD("Food"),
    COMBAT("Combat"),
    POTIONS("Potions"),
    BOOKS("Books"),
    INGREDIENTS("Ingredients"),
    UTILITIES("Utilities");

    public final String label;

    Group(String label) {
        this.label = label;
    }

    public static Group parse(String id) {
        return valueOf(id.toUpperCase(Locale.ROOT));
    }

    public boolean includes(Group group) {
        return this == ALL || this == group;
    }
}
