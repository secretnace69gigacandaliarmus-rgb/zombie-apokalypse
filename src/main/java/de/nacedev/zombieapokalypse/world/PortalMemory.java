package de.nacedev.zombieapokalypse.world;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Merkt sich, durch welches Portal ein Spieler zuletzt gegangen ist.
 */
public final class PortalMemory {
    private PortalMemory() {}

    public record Entry(ResourceKey<Level> fromDim, BlockPos pos, ResourceKey<Level> toDim, long tick) {}

    private static final Map<UUID, Entry> LAST = new HashMap<>();

    public static void record(UUID player, ResourceKey<Level> fromDim, BlockPos pos, ResourceKey<Level> toDim, long tick) {
        LAST.put(player, new Entry(fromDim, pos.immutable(), toDim, tick));
    }

    @Nullable
    public static Entry last(UUID player) {
        return LAST.get(player);
    }

    public static void clear() {
        LAST.clear();
    }
}
