package de.nacedev.zombieapokalypse.world;

import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Role;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ein Zombie-Trupp: gemeinsames Ziel, Rollenverteilung, Ausruestung teilen, gemeinsam durchs Portal.
 */
public final class Squad {
    public static final int MAX_SIZE = 8;

    public final int id;
    public BlockPos center;
    public UUID leader;
    final Map<UUID, Member> members = new LinkedHashMap<>();

    public UUID targetId;
    public BlockPos targetPos;
    public long targetTick = -100000;

    public BlockPos portalPos;
    public ResourceKey<Level> portalDim;
    public long portalTick = -100000;

    public static final class Member {
        public final ZombieBrain brain;
        public long tick;
        public Role role;
        public double gearScore;

        Member(ZombieBrain brain) {
            this.brain = brain;
        }
    }

    Squad(int id, BlockPos center) {
        this.id = id;
        this.center = center.immutable();
    }

    public int size() {
        return members.size();
    }

    public void report(ZombieBrain b, long now) {
        Member m = members.computeIfAbsent(b.mob.getUUID(), k -> new Member(b));
        if (m.brain != b) {
            members.put(b.mob.getUUID(), m = new Member(b));
        }
        m.tick = now;
        m.role = b.role;
        m.gearScore = Gear.gearScore(b.mob);
        if (leader == null) leader = b.mob.getUUID();
        if (b.mob.getUUID().equals(leader)) center = b.mob.blockPosition();
    }

    public void remove(UUID id) {
        members.remove(id);
        if (id.equals(leader)) leader = null;
    }

    void prune(long now) {
        members.values().removeIf(m -> now - m.tick > 300 || !m.brain.mob.isAlive() || m.brain.mob.isRemoved());
        if (leader == null || !members.containsKey(leader)) {
            leader = members.isEmpty() ? null : members.keySet().iterator().next();
        }
        Member l = leader == null ? null : members.get(leader);
        if (l != null) center = l.brain.mob.blockPosition();
    }

    public List<ZombieBrain> brains() {
        List<ZombieBrain> out = new ArrayList<>(members.size());
        for (Member m : members.values()) {
            if (m.brain.mob.isAlive() && !m.brain.mob.isRemoved() && m.brain.isActive()) out.add(m.brain);
        }
        return out;
    }

    @Nullable
    public ZombieBrain leaderBrain() {
        Member m = leader == null ? null : members.get(leader);
        return m == null ? null : m.brain;
    }

    @Nullable
    public ZombieBrain withRole(Role r, @Nullable ZombieBrain except) {
        for (Member m : members.values()) {
            if (m.role == r && m.brain != except && m.brain.isActive()) return m.brain;
        }
        return null;
    }

    public int countRole(Role r) {
        int n = 0;
        for (Member m : members.values()) if (m.role == r) n++;
        return n;
    }

    /** Welche Rolle der Trupp gerade am dringendsten braucht (abhaengig vom Gelernten). */
    public Role suggestRole(EnumMap<Adapt, Double> adapt, boolean levelAllowsTnt) {
        EnumMap<Role, Double> w = new EnumMap<>(Role.class);
        w.put(Role.MINER, 1.0 * (1 + 1.6 * adapt.getOrDefault(Adapt.UNDERGROUND, 0.0)));
        w.put(Role.BUILDER, 0.9 * (1 + 1.6 * adapt.getOrDefault(Adapt.HEIGHT, 0.0) + 0.8 * adapt.getOrDefault(Adapt.NETHER, 0.0) + 0.6 * adapt.getOrDefault(Adapt.WATER, 0.0)));
        w.put(Role.HUNTER, 1.1 * (1 + 1.3 * adapt.getOrDefault(Adapt.FLEE, 0.0) + 0.5 * adapt.getOrDefault(Adapt.RANGED, 0.0)));
        w.put(Role.DEMOLISHER, (levelAllowsTnt ? 0.55 : 0.25) * (1 + 2.0 * adapt.getOrDefault(Adapt.BASE, 0.0)));
        w.put(Role.SMITH, countRole(Role.SMITH) > 0 ? 0.0 : 0.5);
        w.put(Role.GUARD, 0.6 * (1 + 1.4 * adapt.getOrDefault(Adapt.MELEE, 0.0) + 1.0 * adapt.getOrDefault(Adapt.RANGED, 0.0)));
        Role best = Role.HUNTER;
        double bestScore = -1;
        for (Role r : Role.values()) {
            double s = w.get(r) / (countRole(r) + 1.0);
            if (s > bestScore) {
                bestScore = s;
                best = r;
            }
        }
        return best;
    }
}
