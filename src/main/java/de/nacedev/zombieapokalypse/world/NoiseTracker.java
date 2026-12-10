package de.nacedev.zombieapokalypse.world;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Geraeusche (Graben, Bauen, Kaempfen, Schritte, Explosionen) und Faehrten der Spieler.
 * Damit hoeren Zombies dich unter der Erde graben und folgen deiner Spur durch Hoehlen.
 */
public final class NoiseTracker {
    private NoiseTracker() {}

    public enum Kind { MINING, BUILDING, COMBAT, FOOTSTEPS, EXPLOSION, DOOR, SHOT, ALERT }

    public record Noise(ResourceKey<Level> dim, BlockPos pos, float radius, @Nullable UUID source, long tick, Kind kind) {}

    public record TrailPoint(ResourceKey<Level> dim, BlockPos pos, long tick) {}

    private static final ArrayDeque<Noise> NOISES = new ArrayDeque<>();
    private static final Map<UUID, ArrayDeque<TrailPoint>> TRAILS = new HashMap<>();
    private static final Map<UUID, Vec3[]> MOTION = new HashMap<>();
    private static final Map<UUID, Long> HUNTED = new HashMap<>();

    public static void noise(Level level, BlockPos pos, float radius, @Nullable Player source, Kind kind) {
        if (level.isClientSide) return;
        long now = level.getGameTime();
        NOISES.addLast(new Noise(level.dimension(), pos.immutable(), radius, source == null ? null : source.getUUID(), now, kind));
        while (NOISES.size() > 512) NOISES.pollFirst();
        while (!NOISES.isEmpty() && now - NOISES.peekFirst().tick() > 300) NOISES.pollFirst();
    }

    /** Das "interessanteste" hoerbare Geraeusch seit {@code since}. */
    @Nullable
    public static Noise hear(ServerLevel level, Vec3 at, double hearingMul, long since) {
        Noise best = null;
        double bestScore = 0;
        ResourceKey<Level> dim = level.dimension();
        for (Noise n : NOISES) {
            if (n.tick() < since || !n.dim().equals(dim)) continue;
            double r = n.radius() * hearingMul;
            double d2 = n.pos().distToCenterSqr(at.x, at.y, at.z);
            if (d2 > r * r) continue;
            double score = 1.0 - Math.sqrt(d2) / r + (n.source() != null ? 0.5 : 0.0) + (n.tick() - since) * 0.001;
            if (score > bestScore) {
                bestScore = score;
                best = n;
            }
        }
        return best;
    }

    public static void playerTick(ServerPlayer p) {
        long now = p.level().getGameTime();
        Vec3[] ring = MOTION.computeIfAbsent(p.getUUID(), k -> new Vec3[10]);
        ring[(int) (now % 10)] = p.position();
        if (now % 20 == 0) {
            ArrayDeque<TrailPoint> t = TRAILS.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
            BlockPos bp = p.blockPosition();
            TrailPoint last = t.peekLast();
            if (last == null || !last.pos().equals(bp) || !last.dim().equals(p.level().dimension())) {
                t.addLast(new TrailPoint(p.level().dimension(), bp, now));
            }
            while (t.size() > 400) t.pollFirst();
        }
        if (now % 10 == 0 && !p.isSpectator() && !p.isCreative()) {
            Vec3 v = velocity(p.getUUID(), now);
            if (v.horizontalDistance() > 0.05 && !p.isShiftKeyDown()) {
                noise(p.level(), p.blockPosition(), p.isSprinting() ? 12f : 6f, p, Kind.FOOTSTEPS);
            }
        }
    }

    /** Geschwindigkeit eines Spielers in Bloecken pro Tick (aus den letzten 5 Ticks). */
    public static Vec3 velocity(UUID id, long now) {
        Vec3[] ring = MOTION.get(id);
        if (ring == null) return Vec3.ZERO;
        Vec3 a = ring[(int) (now % 10)];
        Vec3 b = ring[(int) ((now + 5) % 10)];
        if (a == null || b == null) return Vec3.ZERO;
        Vec3 v = a.subtract(b).scale(0.2);
        return v.lengthSqr() > 4.0 ? Vec3.ZERO : v;
    }

    /** Der erste Spurpunkt des Spielers nach {@code afterTick} in dieser Dimension. */
    @Nullable
    public static TrailPoint trailAfter(UUID player, ResourceKey<Level> dim, long afterTick) {
        ArrayDeque<TrailPoint> t = TRAILS.get(player);
        if (t == null) return null;
        for (TrailPoint p : t) {
            if (p.tick() > afterTick && p.dim().equals(dim)) return p;
        }
        return null;
    }

    /** Der zu {@code near} naechste Spurpunkt (zum Wiederfinden der Faehrte). */
    @Nullable
    public static TrailPoint nearestTrail(UUID player, ResourceKey<Level> dim, BlockPos near, double maxDist) {
        ArrayDeque<TrailPoint> t = TRAILS.get(player);
        if (t == null) return null;
        TrailPoint best = null;
        double bestD = maxDist * maxDist;
        Iterator<TrailPoint> it = t.descendingIterator();
        while (it.hasNext()) {
            TrailPoint p = it.next();
            if (!p.dim().equals(dim)) continue;
            double d = p.pos().distSqr(near);
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    public static void markHunted(UUID player, long now) {
        HUNTED.put(player, now);
    }

    public static boolean isHunted(UUID player, long now) {
        Long t = HUNTED.get(player);
        return t != null && now - t < 200;
    }

    public static void forget(UUID player) {
        MOTION.remove(player);
        HUNTED.remove(player);
    }

    public static void clear() {
        NOISES.clear();
        TRAILS.clear();
        MOTION.clear();
        HUNTED.clear();
    }
}
