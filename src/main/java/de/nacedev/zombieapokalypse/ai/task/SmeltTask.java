package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ModTags;
import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.economy.EconomyPlanner;
import de.nacedev.zombieapokalypse.economy.ZombieInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;

import java.util.Optional;

/**
 * Erze schmelzen: Ofen aufstellen (brennt sichtbar), warten, Barren herausnehmen, Ofen wieder einpacken.
 */
public final class SmeltTask extends Task {
    private BlockPos furnace;
    private boolean virtual;
    private int timer;
    private int total;

    public SmeltTask(ZombieBrain b) {
        super(b);
    }

    @Override
    public Kind kind() {
        return Kind.SMELT;
    }

    @Override
    public void start() {
        b.setIntent(Intent.SMELT);
    }

    @Override
    protected Status tick() {
        if (ticks > 3000) return Status.FAILED;
        b.setIntent(Intent.SMELT);
        if (furnace == null && !virtual) {
            if (!b.inv.has(Items.FURNACE)) return Status.FAILED;
            int smeltables = b.inv.count(s -> s.is(ModTags.SMELTABLES));
            int fuel = (int) Math.floor(EconomyPlanner.fuelUnits(b.inv));
            total = Math.min(Math.min(smeltables, fuel), 16);
            if (total <= 0) return Status.FAILED;
            BlockPos spot = Config.PLACE_WORKSTATIONS.get() ? b.findPlaceSpot() : null;
            Direction face = Direction.NORTH;
            if (spot != null) {
                Vec3 d = b.mob.position().subtract(Vec3.atCenterOf(spot));
                face = Direction.getNearest(d.x, 0, d.z);
            }
            BlockState st = Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, face).setValue(AbstractFurnaceBlock.LIT, true);
            if (spot != null && b.placeBlock(spot, st)) {
                b.inv.remove(Items.FURNACE, 1);
                b.noteWorkstation(spot, false);
                furnace = spot;
            } else {
                virtual = true;
            }
            double perItem = Config.SMELT_SECONDS_PER_ITEM.get() * 20.0 * Math.max(0.5, 1.2 - 0.06 * b.level());
            timer = (int) Math.max(40, total * perItem);
        }
        b.nav.stop();
        Vec3 at = furnace != null ? Vec3.atCenterOf(furnace) : b.mob.position().add(0, 0.8, 0);
        b.mob.getLookControl().setLookAt(at.x, at.y, at.z);
        if (timer % 20 == 0) {
            b.level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.6, at.z, 3, 0.15, 0.1, 0.15, 0.01);
            if (virtual) b.level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 2, 0.1, 0.1, 0.1, 0.01);
        }
        if (timer % 40 == 0) b.mob.swing(InteractionHand.MAIN_HAND);
        if (--timer > 0) return Status.RUNNING;

        int done = 0;
        for (int i = 0; i < total; i++) {
            int idx = b.inv.indexOf(s -> s.is(ModTags.SMELTABLES));
            if (idx < 0) break;
            ItemStack in = b.inv.items.get(idx);
            Optional<SmeltingRecipe> r = b.level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SimpleContainer(in.copyWithCount(1)), b.level);
            if (r.isEmpty()) {
                b.inv.takeStack(idx);
                continue;
            }
            ItemStack out = r.get().getResultItem(b.level.registryAccess()).copy();
            in.shrink(1);
            if (in.isEmpty()) b.inv.items.set(idx, ItemStack.EMPTY);
            Gear.stash(b, out);
            done++;
        }
        consumeFuel(done);
        b.statSmelted += done;
        if (done > 0) b.level.playSound(null, BlockPos.containing(at), SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.HOSTILE, 1f, 1f);
        return done > 0 ? Status.SUCCESS : Status.FAILED;
    }

    private void consumeFuel(int items) {
        double need = items;
        int guard = 0;
        while (need > 0.001 && guard++ < 64) {
            int best = -1;
            int bestBurn = 0;
            for (int i = 0; i < ZombieInventory.SIZE; i++) {
                ItemStack s = b.inv.items.get(i);
                if (s.isEmpty() || s.is(Items.CRAFTING_TABLE) || s.is(Items.STICK)) continue;
                int burn = ForgeHooks.getBurnTime(s, RecipeType.SMELTING);
                if (burn > bestBurn) {
                    bestBurn = burn;
                    best = i;
                }
            }
            if (best < 0) return;
            ItemStack s = b.inv.items.get(best);
            s.shrink(1);
            if (s.isEmpty()) b.inv.items.set(best, ItemStack.EMPTY);
            need -= bestBurn / 200.0;
        }
    }

    @Override
    public void stop() {
        if (furnace != null && b.level.getBlockState(furnace).is(Blocks.FURNACE)) {
            b.level.destroyBlock(furnace, false, b.mob);
            b.inv.add(new ItemStack(Items.FURNACE));
            b.noteWorkstation(null, false);
        }
        furnace = null;
    }
}
