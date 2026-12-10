package de.nacedev.zombieapokalypse.ai;

import de.nacedev.zombieapokalypse.ai.path.BlockInfo;
import de.nacedev.zombieapokalypse.ai.path.BreakCalc;
import de.nacedev.zombieapokalypse.world.OreMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Bloecke abbauen wie ein Spieler: Werkzeug waehlen, Risse anzeigen, Klopf-Geraeusche, Drops einsammeln.
 */
public final class BlockBreaker {
    private final ZombieBrain b;
    private BlockPos pos;
    private int progress;
    private int needed;
    private int lastStage = -1;
    private boolean failed;

    public BlockBreaker(ZombieBrain b) {
        this.b = b;
    }

    public boolean isBusy() {
        return pos != null;
    }

    public boolean inReach(BlockPos p) {
        return inReach(p, 4.2);
    }

    public boolean inReach(BlockPos p, double reach) {
        return b.mob.getEyePosition().distanceToSqr(Vec3.atCenterOf(p)) <= reach * reach;
    }

    /**
     * Arbeitet am Block. 1 = weg/abgebaut, 0 = laeuft noch, -1 = geht nicht.
     */
    public int tick(BlockPos p) {
        ServerLevel level = b.level;
        Zombie mob = b.mob;
        BlockState state = level.getBlockState(p);
        if (BlockInfo.passable(state) && (BlockInfo.flags(state) & BlockInfo.SLOW) == 0) {
            if (p.equals(pos)) reset();
            return 1;
        }
        if (pos == null || !p.equals(pos)) {
            start(p, state);
        }
        if (failed) return -1;
        progress++;
        mob.getLookControl().setLookAt(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
        if (progress % 5 == 1) {
            mob.swing(InteractionHand.MAIN_HAND);
            SoundType st = state.getSoundType();
            level.playSound(null, p, st.getHitSound(), SoundSource.HOSTILE, (st.getVolume() + 1f) / 6f, st.getPitch() * 0.6f);
        }
        int stage = Math.min(9, progress * 10 / Math.max(1, needed));
        if (stage != lastStage) {
            level.destroyBlockProgress(mob.getId(), p, stage);
            lastStage = stage;
        }
        if (progress >= needed) {
            finish(p, state);
            return 1;
        }
        return 0;
    }

    private void start(BlockPos p, BlockState state) {
        reset();
        pos = p.immutable();
        if (!b.canBreak(p, state)) {
            failed = true;
            return;
        }
        ItemStack tool = Gear.holdBestTool(b, state);
        int t = BreakCalc.ticks(state, tool, b.digSpeed());
        if (t < 0) {
            failed = true;
            return;
        }
        needed = Math.max(1, t);
    }

    private void finish(BlockPos p, BlockState state) {
        ServerLevel level = b.level;
        Zombie mob = b.mob;
        ItemStack tool = mob.getMainHandItem();
        List<ItemStack> drops = List.of();
        if (BreakCalc.canHarvest(state, tool)) {
            BlockEntity be = state.hasBlockEntity() ? level.getBlockEntity(p) : null;
            drops = Block.getDrops(state, level, p, be, mob, tool);
        }
        level.destroyBlock(p, false, mob);
        level.destroyBlockProgress(mob.getId(), p, -1);
        for (ItemStack d : drops) {
            ItemStack left = b.inv.add(d);
            if (!left.isEmpty()) {
                ItemStack junk = b.inv.dropJunk();
                if (!junk.isEmpty()) Block.popResource(level, p, junk);
                left = b.inv.add(left);
                if (!left.isEmpty()) Block.popResource(level, p, left);
            }
        }
        if (!tool.isEmpty() && tool.isDamageableItem()) {
            tool.hurtAndBreak(1, mob, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
        }
        OreMemory.onRemoved(level, p);
        b.statBroken++;
        pos = null;
        progress = 0;
        needed = 0;
        lastStage = -1;
    }

    public void reset() {
        if (pos != null && lastStage >= 0 && b.level != null) {
            b.level.destroyBlockProgress(b.mob.getId(), pos, -1);
        }
        pos = null;
        progress = 0;
        needed = 0;
        lastStage = -1;
        failed = false;
    }
}
