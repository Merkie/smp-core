package tools.archers.smpcore.worn;

import java.util.List;
import org.bukkit.entity.Player;

/** A model that players wear: its parts, who has it on, and how it moves. {@link WornModels} puts it on them. */
public abstract class WornModel {
    private final List<Part> parts;
    private final List<Part> panels;

    protected WornModel(List<Part> parts) {
        this.parts = parts;
        panels = Part.panels(parts);
    }

    public final List<Part> parts() {
        return parts;
    }

    /** What the wearer sees of it. */
    final List<Part> panels() {
        return panels;
    }

    protected abstract boolean wornBy(Player player);

    /** Called every tick for everybody who wears it. */
    protected void animate(Worn worn) {}
}
