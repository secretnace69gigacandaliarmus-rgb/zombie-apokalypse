package de.nacedev.zombieapokalypse.world;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Gemeinsames Wissen der Zombies ueber Rohstoffe in der Umgebung (Erze, Holz, Sand, Kies, Lava, Obsidian).
 * Wird nach und nach im Hintergrund gescannt (nur geladene Chunks).
 */
public final class OreMemory {

    public enum Cat { COAL, IRON, GOLD, DIAMOND, OBSIDIAN, LAVA, GRAVEL, SAND, LOG }

    private static final Map<ResourceKey<Level>, OreMemory> BY_DIM = new HashMap<>();
    private static final Reference2ObjectOpenHashMap<BlockState, Object> CLASS_CACHE = new Reference2ObjectOpenHashMap<>();
    private static final Object NONE = new Object();

    private final EnumMap<Cat, LongOpenHashSet> found = new EnumMap<>(Cat.class);
    private final Long2LongOpenHashMap scanned = new Long2LongOpenHashMap();
    private final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
    private final LongOpenHashSet queued = new LongOpenHashSet();

    private OreMemory() {
        for (Cat c : Cat.values()) found.put(c, new LongOpenHashSet());
    }

    public static OreMemory get(ServerLevel level) {
        return BY_DIM.computeIfAbsent(level.dimension(), k -> new OreMemory());
    }

    public static void clear() {
        BY_DIM.clear();
        CLASS_CACHE.clear();
    }

    public static void clearClassCache() {
        CLASS_CACHE.clear();
    }

    @Nullable
    public static Cat classify(BlockState s) {
        Object c = CLASS_CACHE.get(s);
        if (c == null) {
            Cat v = compute(s);
            CLASS_CACHE.put(s, v == null ? NONE : v);
            return v;
        }
        return c == NONE ? null : (Cat) c;
    }

    @Nullable
    private static Cat compute(BlockState s) {
        if (s.is(BlockTags.COAL_ORES)) return Cat.COAL;
        if (s.is(BlockTags.IRON_ORES)) return Cat.IRON;
        if (s.is(BlockTags.GOLD_ORES)) return Cat.GOLD;
        if (s.is(BlockTags.DIAMOND_ORES)) return Cat.DIAMOND;
        if (s.is(Blocks.OBSIDIAN)) return Cat.OBSIDIAN;
        if (s.getBlock() instanceof LiquidBlock && s.getFluidState().is(FluidTags.LAVA)) return Cat.LAVA;
        if (s.is(Blocks.GRAVEL)) return Cat.GRAVEL;
        if (s.is(BlockTags.SAND)) return Cat.SAND;
        if (s.is(BlockTags.LOGS)) return Cat.LOG;
        return null;
    }

    private static int cap(Cat c) {
        return switch (c) {
            case LOG, SAND, GRAVEL -> 384;
            case LAVA -> 256;
            default -> 1024;
        };
    }

    /** Bittet darum, die Umgebung (in Abschnitten) zu durchsuchen. */
    public void request(BlockPos center, int radiusSections, long now) {
        int cx = SectionPos.blockToSectionCoord(center.getX());
        int cy = SectionPos.blockToSectionCoord(center.getY());
        int cz = SectionPos.blockToSectionCoord(center.getZ());
        for (int dx = -radiusSections; dx <= radiusSections; dx++) {
            for (int dz = -radiusSections; dz <= radiusSections; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    long key = SectionPos.asLong(cx + dx, cy + dy, cz + dz);
                    long last = scanned.get(key);
                    if ((last != 0 && now - last < 20L * 120) || queued.contains(key)) continue;
                    if (queued.size() > 2048) return;
                    queue.enqueue(key);
                    queued.add(key);
                }
            }
        }
    }

    public static void tickAll(MinecraftServer server, int budget) {
        if (budget <= 0) return;
        for (ServerLevel level : server.getAllLevels()) {
            OreMemory m = BY_DIM.get(level.dimension());
            if (m != null) m.tick(level, budget);
        }
    }

    private void tick(ServerLevel level, int budget) {
        long now = level.getGameTime();
        for (int i = 0; i < budget && !queue.isEmpty(); i++) {
            long key = queue.dequeueLong();
            queued.remove(key);
            scan(level, key, now);
        }
    }

    private void scan(ServerLevel level, long key, long now) {
        int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key);
        scanned.put(key, now);
        LevelChunk chunk = level.getChunkSource().getChunkNow(sx, sz);
        if (chunk == null) return;
        int idx = chunk.getSectionIndexFromSectionY(sy);
        LevelChunkSection[] sections = chunk.getSections();
        if (idx < 0 || idx >= sections.length) return;
        LevelChunkSection section = sections[idx];
        if (section == null || section.hasOnlyAir()) return;
        if (!section.maybeHas(s -> classify(s) != null)) return;
        int bx = sx << 4, by = sy << 4, bz = sz << 4;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState s = section.getBlockState(x, y, z);
                    Cat c = classify(s);
                    if (c == null) continue;
                    if (c == Cat.LAVA && !s.getFluidState().isSource()) continue;
                    LongOpenHashSet set = found.get(c);
                    if (set.size() < cap(c)) set.add(BlockPos.asLong(bx + x, by + y, bz + z));
                }
            }
        }
        if (scanned.size() > 20000) scanned.long2LongEntrySet().removeIf(e -> now - e.getLongValue() > 20L * 600);
    }

    /** Naechster bekannter Fund dieser Art (wird vorher noch einmal geprueft). */
    @Nullable
    public BlockPos nearest(ServerLevel level, Cat c, BlockPos from, int maxDist) {
        LongOpenHashSet set = found.get(c);
        for (int attempt = 0; attempt < 8 && !set.isEmpty(); attempt++) {
            long best = 0;
            boolean any = false;
            double bestD = (double) maxDist * maxDist;
            LongIterator it = set.iterator();
            while (it.hasNext()) {
                long l = it.nextLong();
                double dx = BlockPos.getX(l) - from.getX();
                double dy = (BlockPos.getY(l) - from.getY()) * 1.4;
                double dz = BlockPos.getZ(l) - from.getZ();
                double d = dx * dx + dy * dy + dz * dz;
                if (d < bestD) {
                    bestD = d;
                    best = l;
                    any = true;
                }
            }
            if (!any) return null;
            BlockPos p = BlockPos.of(best);
            if (!level.isLoaded(p)) return p;
            BlockState s = level.getBlockState(p);
            if (classify(s) == c && (c != Cat.LAVA || s.getFluidState().isSource())) return p;
            set.remove(best);
        }
        return null;
    }

    public int count(Cat c) {
        return found.get(c).size();
    }

    public static void onRemoved(ServerLevel level, BlockPos pos) {
        OreMemory m = BY_DIM.get(level.dimension());
        if (m == null) return;
        long l = pos.asLong();
        for (LongOpenHashSet set : m.found.values()) set.remove(l);
    }
}
