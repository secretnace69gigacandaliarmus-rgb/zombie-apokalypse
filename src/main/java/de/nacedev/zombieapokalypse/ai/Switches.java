package de.nacedev.zombieapokalypse.ai;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Eisentueren: Die Zombies haben gelernt, dass man dafuer einen Knopf oder Hebel benutzt.
 */
public final class Switches {
    private Switches() {}

    /** Tueren, bei denen von aussen kein Knopf/Hebel erreichbar war (Schluessel: Position der unteren Haelfte). */
    private static final Long2LongOpenHashMap NO_SWITCH = new Long2LongOpenHashMap();

    public static final int PRESSED = 1;
    public static final int TOO_FAR = 0;
    public static final int NONE = -1;

    public static boolean isMetalDoor(BlockState s) {
        return s.getBlock() instanceof DoorBlock && !s.is(BlockTags.WOODEN_DOORS);
    }

    public static boolean isSwitch(BlockState s) {
        return s.getBlock() instanceof ButtonBlock || s.getBlock() instanceof LeverBlock;
    }

    public static boolean isOpen(BlockState s) {
        return s.hasProperty(BlockStateProperties.OPEN) && s.getValue(BlockStateProperties.OPEN);
    }

    public static BlockPos lowerHalf(BlockPos p, BlockState s) {
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return p.below();
        }
        return p;
    }

    private static long key(ServerLevel level, BlockPos door) {
        return door.asLong() ^ ((long) level.dimension().location().hashCode() << 40);
    }

    public static void markNoSwitch(ServerLevel level, BlockPos door) {
        long now = level.getGameTime();
        if (NO_SWITCH.size() > 512) NO_SWITCH.long2LongEntrySet().removeIf(e -> e.getLongValue() < now);
        NO_SWITCH.put(key(level, door), now + 20L * 60 * 3);
    }

    public static boolean knownNoSwitch(ServerLevel level, BlockPos door) {
        if (NO_SWITCH.isEmpty()) return false;
        long until = NO_SWITCH.get(key(level, door));
        return until > level.getGameTime();
    }

    public static void clear() {
        NO_SWITCH.clear();
    }

    /**
     * Sucht einen Knopf oder Hebel neben der Tuer, den der Zombie sehen kann, und drueckt ihn.
     * @return PRESSED, TOO_FAR (es gibt einen, aber zu weit weg) oder NONE.
     */
    public static int pressFor(ZombieBrain b, BlockPos door) {
        ServerLevel level = b.level;
        Vec3 eye = b.mob.getEyePosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        boolean anyVisible = false;
        for (BlockPos p : BlockPos.betweenClosed(door.offset(-2, -1, -2), door.offset(2, 2, 2))) {
            BlockState s = level.getBlockState(p);
            if (!isSwitch(s)) continue;
            boolean powered = s.hasProperty(BlockStateProperties.POWERED) && s.getValue(BlockStateProperties.POWERED);
            if (s.getBlock() instanceof LeverBlock && powered) continue;
            if (!visible(b, p)) continue;
            anyVisible = true;
            if (powered) return PRESSED; // Knopf ist schon gedrueckt: gleich geht die Tuer auf
            double d = eye.distanceToSqr(Vec3.atCenterOf(p));
            if (d < bestD) {
                bestD = d;
                best = p.immutable();
            }
        }
        if (best == null) return anyVisible ? TOO_FAR : NONE;
        if (bestD > 4.5 * 4.5) return TOO_FAR;
        press(b, best);
        return PRESSED;
    }

    /** Position eines sichtbaren Schalters neben der Tuer (zum Hinlaufen). */
    @Nullable
    public static BlockPos visibleSwitch(ZombieBrain b, BlockPos door) {
        for (BlockPos p : BlockPos.betweenClosed(door.offset(-2, -1, -2), door.offset(2, 2, 2))) {
            if (isSwitch(b.level.getBlockState(p)) && visible(b, p)) return p.immutable();
        }
        return null;
    }

    private static void press(ZombieBrain b, BlockPos p) {
        ServerLevel level = b.level;
        BlockState s = level.getBlockState(p);
        b.mob.getLookControl().setLookAt(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
        b.mob.swing(InteractionHand.MAIN_HAND);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false);
        s.use(level, null, InteractionHand.MAIN_HAND, hit);
        b.statButtons++;
        b.setIntent(Intent.PRESS_BUTTON);
    }

    /** Kann der Zombie den Schalter sehen (nicht durch die Wand druecken)? */
    private static boolean visible(ZombieBrain b, BlockPos p) {
        Vec3 eye = b.mob.getEyePosition();
        BlockHitResult r = b.level.clip(new ClipContext(eye, Vec3.atCenterOf(p), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, b.mob));
        return r.getType() == HitResult.Type.MISS || r.getBlockPos().equals(p);
    }
}
