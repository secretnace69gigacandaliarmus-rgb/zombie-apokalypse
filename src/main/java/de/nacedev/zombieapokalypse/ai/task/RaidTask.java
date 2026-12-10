package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ModTags;
import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Truhen und Faesser pluendern: Erze, Barren, Diamanten, Waffen, Ruestung, TNT, Perlen, Essen ...
 */
public final class RaidTask extends Task {
    private static final Map<ResourceKey<Level>, Long2LongOpenHashMap> RAIDED = new HashMap<>();

    private final BlockPos chest;
    private int phase;
    private int timer;
    private int taken;

    public RaidTask(ZombieBrain b, BlockPos chest) {
        super(b);
        this.chest = chest;
    }

    public static void clear() {
        RAIDED.clear();
    }

    private static boolean recentlyRaided(ZombieBrain b, BlockPos p) {
        Long2LongOpenHashMap m = RAIDED.get(b.level.dimension());
        if (m == null) return false;
        long t = m.get(p.asLong());
        return t != 0 && b.now() - t < 20L * 60 * 5;
    }

    private static void markRaided(ZombieBrain b, BlockPos p) {
        Long2LongOpenHashMap m = RAIDED.computeIfAbsent(b.level.dimension(), k -> new Long2LongOpenHashMap());
        m.put(p.asLong(), b.now());
        if (m.size() > 4096) m.clear();
    }

    @Nullable
    public static Task maybe(ZombieBrain b) {
        if (!b.has(Skill.LOOT_CHESTS) || !b.canGrief() || b.inv.freeSlots() < 3) return null;
        if (b.mob.getRandom().nextInt(3) != 0) return null;
        BlockPos c = b.mob.blockPosition();
        BlockPos best = null;
        double bd = 18 * 18;
        int cx = c.getX() >> 4, cz = c.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                LevelChunk chunk = b.level.getChunkSource().getChunkNow(cx + dx, cz + dz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity)) continue;
                    BlockPos p = be.getBlockPos();
                    double d = p.distSqr(c);
                    if (d < bd && Math.abs(p.getY() - c.getY()) < 12 && !recentlyRaided(b, p)) {
                        bd = d;
                        best = p;
                    }
                }
            }
        }
        return best == null ? null : new RaidTask(b, best.immutable());
    }

    @Override
    public Kind kind() {
        return Kind.RAID;
    }

    @Override
    protected Status tick() {
        if (ticks > 900) return Status.FAILED;
        b.setIntent(Intent.RAID);
        BlockEntity be = b.level.getBlockEntity(chest);
        if (!(be instanceof Container container)) return Status.FAILED;
        if (b.mob.getEyePosition().distanceTo(Vec3.atCenterOf(chest)) > 2.8) {
            b.nav.moveTo(chest, 1, b.walkSpeed(), b.has(Skill.DIG), Navigator.KIND_TOUCH);
            Navigator.Status st = b.nav.tick();
            if (st == Navigator.Status.NO_PATH && ticks > 240) {
                markRaided(b, chest);
                return Status.FAILED;
            }
            return Status.RUNNING;
        }
        b.nav.stop();
        b.mob.getLookControl().setLookAt(chest.getX() + 0.5, chest.getY() + 0.5, chest.getZ() + 0.5);
        BlockState state = b.level.getBlockState(chest);
        if (phase == 0) {
            if (be instanceof RandomizableContainerBlockEntity r) r.unpackLootTable(null);
            setOpen(state, true);
            timer = 30;
            phase = 1;
            return Status.RUNNING;
        }
        if (--timer % 5 == 0) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack s = container.getItem(i);
                if (s.isEmpty() || !useful(s) || !b.inv.canFit(s)) continue;
                ItemStack got = container.removeItem(i, s.getCount());
                Gear.stash(b, got);
                container.setChanged();
                b.mob.swing(InteractionHand.MAIN_HAND);
                taken++;
                break;
            }
        }
        if (timer <= 0) {
            setOpen(b.level.getBlockState(chest), false);
            markRaided(b, chest);
            Gear.equipBest(b);
            return taken > 0 ? Status.SUCCESS : Status.FAILED;
        }
        return Status.RUNNING;
    }

    private boolean useful(ItemStack s) {
        if (s.is(ModTags.LOOT)) return true;
        if (Gear.isGear(s)) return Gear.upgradeValue(b, s) > 0 || b.has(Skill.TEAM_GEAR);
        return false;
    }

    private void setOpen(BlockState state, boolean open) {
        if (state.getBlock() instanceof ChestBlock) {
            b.level.blockEvent(chest, state.getBlock(), 1, open ? 1 : 0);
            b.level.playSound(null, chest, open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5f, 0.9f);
        } else if (state.getBlock() instanceof BarrelBlock && state.hasProperty(BarrelBlock.OPEN)) {
            b.level.setBlock(chest, state.setValue(BarrelBlock.OPEN, open), 3);
            b.level.playSound(null, chest, open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.5f, 0.9f);
        }
    }

    @Override
    public void stop() {
        if (phase == 1 && b.level != null) {
            BlockState state = b.level.getBlockState(chest);
            setOpen(state, false);
        }
    }
}
