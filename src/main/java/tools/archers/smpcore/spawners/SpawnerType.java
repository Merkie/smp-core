package tools.archers.smpcore.spawners;

import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.EntityType;
import tools.archers.smpcore.Text;

/**
 * What a shop spawner makes: a mob's drops, or a block. Exactly one of the two is set. Its key, the
 * mob's or block's id ("skeleton", "oak_log"), is what shop.yml, spawners.yml, commands, spawner
 * items and the spawners table's mob column hold.
 */
public record SpawnerType(EntityType mob, Material block) {
    public static SpawnerType of(EntityType mob) {
        return new SpawnerType(mob, null);
    }

    /** The mob, or else the block, with this id; null if there's neither. */
    public static SpawnerType parse(String id) {
        if (id == null || id.isBlank()) return null;
        String key = id.trim().toLowerCase(Locale.ROOT).replace("minecraft:", "");
        try {
            EntityType mob = EntityType.valueOf(key.toUpperCase(Locale.ROOT));
            if (mob.isAlive() && mob.isSpawnable()) return of(mob);
        } catch (IllegalArgumentException ignored) {
            // not a mob
        }
        Material block = Material.matchMaterial(key);
        if (block == null || block == Material.AIR) return null;
        // Block and item types come from the server's registries, which unit tests don't have
        if (Bukkit.getServer() != null && !(block.isBlock() && block.isItem())) return null;
        return new SpawnerType(null, block);
    }

    public boolean isBlock() {
        return block != null;
    }

    public String key() {
        return (isBlock() ? block.getKey() : mob.getKey()).getKey();
    }

    /** "Skeleton", "Zombified Piglin", "Oak Log". */
    public String displayName() {
        return Text.titleCase(key());
    }

    /** Shows the mob or block turning inside the cage. */
    public void show(CreatureSpawner cage) {
        if (isBlock()) cage.setSpawnedEntity(Bukkit.getEntityFactory().createEntitySnapshot("{id:\"minecraft:falling_block\",BlockState:{Name:\"" + block.getKey() + "\"}}"));
        else cage.setSpawnedType(mob);
    }
}
