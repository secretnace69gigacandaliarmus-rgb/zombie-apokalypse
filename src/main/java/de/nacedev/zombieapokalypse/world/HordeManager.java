package de.nacedev.zombieapokalypse.world;

import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Verwaltet die Zombie-Trupps einer Dimension und verbreitet Alarm, wenn jemand einen Spieler sieht.
 */
public final class HordeManager {
    private static final Map<ResourceKey<Level>, HordeManager> MANAGERS = new HashMap<>();

    final Int2ObjectOpenHashMap<Squad> squads = new Int2ObjectOpenHashMap<>();
    private int nextId = 1;

    public static HordeManager get(ServerLevel level) {
        return MANAGERS.computeIfAbsent(level.dimension(), k -> new HordeManager());
    }

    public static void clearAll() {
        MANAGERS.clear();
    }

    @Nullable
    public Squad squad(int id) {
        return squads.get(id);
    }

    public int squadCount() {
        return squads.size();
    }

    /** Sucht einen Trupp in der Naehe oder gruendet einen neuen. */
    public Squad join(ZombieBrain b, long now) {
        BlockPos pos = b.mob.blockPosition();
        Squad best = null;
        double bestD = 40.0 * 40.0;
        for (Squad s : squads.values()) {
            if (s.size() >= Squad.MAX_SIZE) continue;
            double d = s.center.distSqr(pos);
            if (d < bestD) {
                bestD = d;
                best = s;
            }
        }
        if (best == null) {
            best = new Squad(nextId++, pos);
            squads.put(best.id, best);
        }
        best.report(b, now);
        return best;
    }

    public void tick(long now) {
        if (now % 100 != 0) return;
        squads.values().forEach(s -> s.prune(now));
        squads.values().removeIf(s -> s.size() == 0);
    }

    public static void tickAll(Iterable<ServerLevel> levels) {
        for (ServerLevel l : levels) {
            HordeManager m = MANAGERS.get(l.dimension());
            if (m != null) m.tick(l.getGameTime());
        }
    }

    /**
     * Ein Zombie hat ein Ziel entdeckt: Zombies in der Naehe und der eigene Trupp werden alarmiert.
     */
    public static void alert(ZombieBrain from, LivingEntity target) {
        long now = from.now();
        if (now - from.lastAlertTick < 60) return;
        from.lastAlertTick = now;
        double r = (16 + 2.5 * from.level()) * (from.targetWeak() ? 1.6 : 1.0);
        for (ZombieBrain o : SmartZombies.brainsIn(from.level, from.mob.getBoundingBox().inflate(r, r * 0.6, r))) {
            if (o != from) o.offerTarget(target, target.blockPosition(), now - 10);
        }
        Squad sq = from.squad();
        if (sq != null) {
            sq.targetId = target.getUUID();
            sq.targetPos = target.blockPosition();
            sq.targetTick = now;
        }
        from.mob.playAmbientSound();
        NoiseTracker.noise(from.level, from.mob.blockPosition(), 20f, null, NoiseTracker.Kind.ALERT);
    }
}
