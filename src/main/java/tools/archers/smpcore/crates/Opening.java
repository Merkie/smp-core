package tools.archers.smpcore.crates;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** One crate being opened: the key is spent, the reward is chosen and saved, and the player doesn't have it yet. */
public final class Opening {
    final long id;
    final List<ItemStack> items;
    BukkitTask limit;
    boolean over;
    private final Player player;
    private final CrateType crate;
    private final Location at;
    private final Reward reward;

    Opening(long id, Player player, CrateType crate, Location at, Reward reward, List<ItemStack> items) {
        this.id = id;
        this.player = player;
        this.crate = crate;
        this.at = at == null ? null : at.clone();
        this.reward = reward;
        this.items = items;
    }

    public Player player() {
        return player;
    }

    public CrateType crate() {
        return crate;
    }

    /** Where the crate stands, or null if it was opened from the /crates menu. */
    public Location at() {
        return at == null ? null : at.clone();
    }

    public Reward reward() {
        return reward;
    }

    /** What to show: the very items the player will get, or the reward's icon for money, shards and experience. */
    public List<ItemStack> items() {
        return items.isEmpty() ? reward.preview() : items.stream().map(ItemStack::clone).toList();
    }

    /** Whether the reward was handed over, or waits for a player who left. The animation can stop then. */
    public boolean over() {
        return over;
    }

    /** Gives the player the reward, with SMPCore's message and sound. Does nothing the second time. */
    public void finish() {
        tools.archers.smpcore.SMPCore.get().crates().finish(this, true);
    }
}
