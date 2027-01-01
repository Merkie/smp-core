package tools.archers.smpcore.teams;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** A team: its leader and members (with join times). Read from chat threads, so members is concurrent. */
public final class Team {
    final long id;
    final long created;
    volatile String name;
    volatile UUID owner;
    final Map<UUID, Long> members = new ConcurrentHashMap<>();

    Team(long id, String name, UUID owner, long created) {
        this.id = id;
        this.name = name;
        this.owner = owner;
        this.created = created;
    }

    public long id() { return id; }
    public String name() { return name; }
    public UUID owner() { return owner; }
    public long created() { return created; }

    public boolean has(UUID uuid) {
        return members.containsKey(uuid);
    }

    public int size() {
        return members.size();
    }

    /** Members, leader first, then by join time. */
    public List<Map.Entry<UUID, Long>> roster() {
        return members.entrySet().stream()
            .sorted(Comparator.comparing((Map.Entry<UUID, Long> e) -> !e.getKey().equals(owner)).thenComparing(Map.Entry::getValue))
            .toList();
    }
}
