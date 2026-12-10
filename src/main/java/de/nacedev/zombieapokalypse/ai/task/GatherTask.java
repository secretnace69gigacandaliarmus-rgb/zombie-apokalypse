package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.economy.EconomyPlanner;
import de.nacedev.zombieapokalypse.world.OreMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.FluidState;

import javax.annotation.Nullable;
import java.util.ArrayDeque;

/**
 * Rohstoffe abbauen: Erze (ganze Adern), Baeume faellen, Sand, Kies, Obsidian - oder einen Eimer Wasser holen.
 */
public final class GatherTask extends Task {
    private final EconomyPlanner.Res res;
    private final OreMemory.Cat cat;
    private BlockPos target;
    private final int want;
    private int got;
    private final ArrayDeque<BlockPos> vein = new ArrayDeque<>();
    private int failTicks;

    public EconomyPlanner.Res res() {
        return res;
    }

    public GatherTask(ZombieBrain b, EconomyPlanner.Res res, @Nullable OreMemory.Cat cat, BlockPos target, int want) {
        super(b);
        this.res = res;
        this.cat = cat;
        this.target = target;
        this.want = want;
    }

    /** Wasser in den Eimer fuellen. */
    @Nullable
    public static GatherTask water(ZombieBrain b) {
        BlockPos c = b.mob.blockPosition();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-10, -4, -10), c.offset(10, 3, 10))) {
            FluidState fs = b.level.getFluidState(p);
            if (fs.is(FluidTags.WATER) && fs.isSource()) {
                double d = p.distSqr(c);
                if (d < bd) {
                    bd = d;
                    best = p.immutable();
                }
            }
        }
        if (best == null) {
            b.block(EconomyPlanner.Res.WATER, 20 * 60);
            return null;
        }
        return new GatherTask(b, EconomyPlanner.Res.WATER, null, best, 1);
    }

    @Override
    public Kind kind() {
        return Kind.GATHER;
    }

    @Override
    public void start() {
        b.setIntent(intentFor());
    }

    private Intent intentFor() {
        if (cat == OreMemory.Cat.LOG) return Intent.CHOP_WOOD;
        if (res == EconomyPlanner.Res.WATER || cat == OreMemory.Cat.SAND || cat == OreMemory.Cat.GRAVEL) return Intent.GATHER;
        return Intent.MINE_ORE;
    }

    @Override
    protected Status tick() {
        if (ticks > 1800) return got > 0 ? Status.SUCCESS : Status.FAILED;
        b.setIntent(intentFor());
        if (res == EconomyPlanner.Res.WATER) return tickWater();

        if (target == null) {
            target = vein.poll();
            if (target == null) return got > 0 ? Status.SUCCESS : Status.FAILED;
        }
        if (OreMemory.classify(b.level.getBlockState(target)) != cat) {
            target = null;
            return Status.RUNNING;
        }
        if (b.breaker.inReach(target, 2.9)) {
            b.mob.getNavigation().stop();
            int r = b.breaker.tick(target);
            if (r < 0) {
                b.block(res, 20 * 30);
                target = null;
                return vein.isEmpty() ? (got > 0 ? Status.SUCCESS : Status.FAILED) : Status.RUNNING;
            }
            if (r > 0) {
                got++;
                queueVein(target);
                target = null;
                if (got >= want && vein.isEmpty()) return Status.SUCCESS;
                if (got >= want + 6) return Status.SUCCESS;
            }
            return Status.RUNNING;
        }
        b.nav.moveTo(target, 0, b.walkSpeed(), b.has(Skill.DIG) || b.has(Skill.BUILD), Navigator.KIND_TOUCH);
        Navigator.Status st = b.nav.tick();
        if (st == Navigator.Status.NO_PATH) {
            failTicks += 10;
            if (failTicks > 160) {
                b.block(res, 20 * 30);
                OreMemory.onRemoved(b.level, target);
                return got > 0 ? Status.SUCCESS : Status.FAILED;
            }
        }
        return Status.RUNNING;
    }

    private void queueVein(BlockPos p) {
        for (BlockPos n : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
            if (vein.size() > 16) return;
            if (n.equals(p)) continue;
            if (OreMemory.classify(b.level.getBlockState(n)) == cat && !vein.contains(n)) vein.add(n.immutable());
        }
    }

    private Status tickWater() {
        if (!b.inv.has(Items.BUCKET)) return Status.FAILED;
        FluidState fs = b.level.getFluidState(target);
        if (!fs.is(FluidTags.WATER)) return Status.FAILED;
        if (b.breaker.inReach(target, 3.0)) {
            b.mob.getNavigation().stop();
            b.mob.getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
            b.inv.remove(Items.BUCKET, 1);
            b.inv.add(new ItemStack(Items.WATER_BUCKET));
            b.mob.swing(InteractionHand.MAIN_HAND);
            b.level.playSound(null, target, SoundEvents.BUCKET_FILL, SoundSource.HOSTILE, 1f, 1f);
            return Status.SUCCESS;
        }
        b.nav.moveTo(target, 1, b.walkSpeed(), false, Navigator.KIND_STAND);
        Navigator.Status st = b.nav.tick();
        if (st == Navigator.Status.NO_PATH && ticks > 200) return Status.FAILED;
        return Status.RUNNING;
    }
}
