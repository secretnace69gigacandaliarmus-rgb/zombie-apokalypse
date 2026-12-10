package de.nacedev.zombieapokalypse.ai.path;

import de.nacedev.zombieapokalypse.ModTags;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.WitherRoseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Schnelle, gecachte Einordnung von Bloecken fuer die Wegsuche.
 */
public final class BlockInfo {
    private BlockInfo() {}

    public static final int PASSABLE = 1;      // keine Kollision
    public static final int WATER = 1 << 1;
    public static final int LAVA = 1 << 2;
    public static final int DANGER = 1 << 3;   // Feuer, Kaktus, Magma ...
    public static final int FLOOR = 1 << 4;    // man kann darauf stehen
    public static final int REPLACEABLE = 1 << 5;
    public static final int OPENABLE = 1 << 6; // Holztuer / Zauntor
    public static final int CLIMBABLE = 1 << 7;// Leiter, Ranken
    public static final int FALLING = 1 << 8;  // Sand, Kies
    public static final int PROOF = 1 << 9;    // unzerstoerbar oder geschuetzt
    public static final int SOLID = 1 << 10;   // voller Block (zum Klettern)
    public static final int TALL = 1 << 11;    // Zaun, Mauer (1,5 hoch)
    public static final int SLOW = 1 << 12;    // Spinnennetz
    public static final int METAL_DOOR = 1 << 13; // Eisentuer (Knopf/Hebel noetig)

    private static final int UNKNOWN = Integer.MIN_VALUE;
    private static final Reference2IntOpenHashMap<BlockState> CACHE = new Reference2IntOpenHashMap<>();

    static {
        CACHE.defaultReturnValue(UNKNOWN);
    }

    public static int flags(BlockState s) {
        int f = CACHE.getInt(s);
        if (f == UNKNOWN) {
            f = compute(s);
            CACHE.put(s, f);
        }
        return f;
    }

    public static void clearCache() {
        CACHE.clear();
    }

    private static int compute(BlockState s) {
        int f = 0;
        try {
            FluidState fluid = s.getFluidState();
            boolean lava = fluid.is(FluidTags.LAVA);
            boolean water = fluid.is(FluidTags.WATER);
            if (lava) f |= LAVA | DANGER;
            if (water) f |= WATER;
            Block b = s.getBlock();
            if (b instanceof BaseFireBlock || b instanceof MagmaBlock || b instanceof CactusBlock
                    || b instanceof SweetBerryBushBlock || b instanceof WitherRoseBlock || b instanceof PowderSnowBlock
                    || b instanceof PointedDripstoneBlock) {
                f |= DANGER;
            }
            if (b instanceof CampfireBlock && s.hasProperty(CampfireBlock.LIT) && s.getValue(CampfireBlock.LIT)) {
                f |= DANGER;
            }
            if (b instanceof WebBlock) f |= SLOW;

            VoxelShape shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            boolean empty = shape.isEmpty();
            double maxY = empty ? 0.0 : shape.max(Direction.Axis.Y);
            if (!lava && (empty || maxY <= 0.25)) {
                f |= PASSABLE;
            }
            if (!empty) {
                if (maxY > 1.0) {
                    f |= TALL;
                } else if (maxY > 0.25 || s.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP)) {
                    f |= FLOOR;
                }
                if (s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) f |= SOLID;
            }
            if (!lava && s.canBeReplaced()) f |= REPLACEABLE;
            if (s.is(BlockTags.WOODEN_DOORS) || s.is(BlockTags.FENCE_GATES)) f |= OPENABLE;
            else if (b instanceof DoorBlock) f |= METAL_DOOR;
            if (s.is(BlockTags.CLIMBABLE)) f |= CLIMBABLE;
            if (b instanceof FallingBlock) f |= FALLING;
            if (s.is(ModTags.ZOMBIE_PROOF) || s.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0) f |= PROOF;
        } catch (Throwable t) {
            f = SOLID | FLOOR | PROOF;
        }
        return f;
    }

    public static boolean passable(BlockState s) {
        int f = flags(s);
        return (f & PASSABLE) != 0 && (f & DANGER) == 0;
    }

    public static boolean isWater(BlockState s) {
        return (flags(s) & WATER) != 0;
    }

    public static boolean isFloor(BlockState s) {
        int f = flags(s);
        return (f & FLOOR) != 0 && (f & DANGER) == 0;
    }

    public static boolean isSolid(BlockState s) {
        return (flags(s) & SOLID) != 0;
    }

    public static boolean isProof(BlockState s) {
        return (flags(s) & PROOF) != 0;
    }
}
