package de.nacedev.zombieapokalypse.world;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

/**
 * Orte, an denen Zombies in Fallen gestorben sind (Lava, Sturz, Kaktus, Ertrinken ...).
 * Die Wegsuche meidet sie fuer eine Weile.
 */
public final class DangerMemory {
    private DangerMemory() {}

    private static final Map<ResourceKey<Level>, Long2LongOpenHashMap> MAP = new HashMap<>();
    private static final long DURATION = 20L * 60 * 15;

    public static void mark(ServerLevel level, BlockPos pos, int radius) {
        Long2LongOpenHashMap m = MAP.computeIfAbsent(level.dimension(), k -> new Long2LongOpenHashMap());
        long now = level.getGameTime();
        long until = now + DURATION;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    m.put(BlockPos.asLong(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz), until);
                }
            }
        }
        if (m.size() > 8192) {
            m.long2LongEntrySet().removeIf(e -> e.getLongValue() < now);
        }
    }

    public static double cost(ServerLevel level, int x, int y, int z) {
        Long2LongOpenHashMap m = MAP.get(level.dimension());
        if (m == null || m.isEmpty()) return 0;
        long until = m.get(BlockPos.asLong(x, y, z));
        return until > level.getGameTime() ? 40.0 : 0.0;
    }

    public static void clear() {
        MAP.clear();
    }
}
