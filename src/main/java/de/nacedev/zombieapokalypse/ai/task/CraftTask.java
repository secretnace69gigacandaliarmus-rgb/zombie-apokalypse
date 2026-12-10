package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.economy.EconomyPlanner;
import de.nacedev.zombieapokalypse.economy.ZombieRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Craften: Werkbank aufstellen (oder eine vorhandene benutzen), mehrere Rezepte hintereinander,
 * danach die eigene Werkbank wieder einpacken.
 */
public final class CraftTask extends Task {
    private ZombieRecipes.Recipe recipe;
    private BlockPos table;
    private boolean ownTable;
    private boolean virtual;
    private int craftTimer;
    private int crafted;

    public CraftTask(ZombieBrain b, ZombieRecipes.Recipe recipe) {
        super(b);
        this.recipe = recipe;
    }

    @Override
    public Kind kind() {
        return Kind.CRAFT;
    }

    @Override
    public void start() {
        b.setIntent(Intent.CRAFT);
    }

    @Override
    protected Status tick() {
        if (ticks > 700) return crafted > 0 ? Status.SUCCESS : Status.FAILED;
        b.setIntent(Intent.CRAFT);
        if (!recipe.canCraft(b.inv)) return crafted > 0 ? Status.SUCCESS : Status.FAILED;

        if (recipe.table() && table == null && !virtual) {
            table = b.findWorkstation(true);
            if (table == null) {
                if (!b.inv.has(Items.CRAFTING_TABLE)) return Status.FAILED;
                BlockPos spot = Config.PLACE_WORKSTATIONS.get() ? b.findPlaceSpot() : null;
                if (spot != null && b.placeBlock(spot, Blocks.CRAFTING_TABLE.defaultBlockState())) {
                    b.inv.remove(Items.CRAFTING_TABLE, 1);
                    table = spot;
                    ownTable = true;
                    b.noteWorkstation(spot, true);
                } else {
                    virtual = true;
                }
            }
        }
        if (table != null && !virtual) {
            if (!b.level.getBlockState(table).is(Blocks.CRAFTING_TABLE)) {
                table = null;
                ownTable = false;
                return Status.RUNNING;
            }
            if (b.mob.position().distanceTo(Vec3.atCenterOf(table)) > 3.2) {
                b.nav.moveTo(table, 1, b.walkSpeed(), false, Navigator.KIND_STAND);
                Navigator.Status st = b.nav.tick();
                if (st == Navigator.Status.NO_PATH && ticks > 120) virtual = true;
                return Status.RUNNING;
            }
            b.nav.stop();
            b.mob.getLookControl().setLookAt(table.getX() + 0.5, table.getY() + 0.8, table.getZ() + 0.5);
        } else {
            b.nav.stop();
        }

        craftTimer++;
        if (craftTimer % 6 == 0) {
            b.mob.swing(InteractionHand.MAIN_HAND);
            BlockPos at = table != null ? table : b.mob.blockPosition();
            b.level.playSound(null, at, SoundEvents.WOOD_HIT, SoundSource.HOSTILE, 0.6f, 0.9f + b.mob.getRandom().nextFloat() * 0.2f);
        }
        int duration = recipe.table() ? Math.max(10, 26 - b.level()) : 10;
        if (craftTimer >= duration) {
            craftTimer = 0;
            ItemStack out = recipe.craft(b.inv);
            crafted++;
            b.statCrafted++;
            Vec3 at = table != null ? Vec3.atCenterOf(table).add(0, 0.6, 0) : b.mob.position().add(0, 1.2, 0);
            b.level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, out), at.x, at.y, at.z, 6, 0.2, 0.15, 0.2, 0.05);
            b.level.playSound(null, BlockPos.containing(at), SoundEvents.VILLAGER_WORK_TOOLSMITH, SoundSource.HOSTILE, 0.7f, 0.8f);
            Gear.stash(b, out);
            Gear.equipBest(b);
            ZombieRecipes.Recipe next = EconomyPlanner.nextImmediateCraft(b);
            if (next != null && crafted < 10 && (!next.table() || table != null || virtual || b.inv.has(Items.CRAFTING_TABLE))) {
                recipe = next;
                if (next.table() && table == null && !virtual) virtual = false;
                return Status.RUNNING;
            }
            return Status.SUCCESS;
        }
        return Status.RUNNING;
    }

    @Override
    public void stop() {
        if (ownTable && table != null && b.level.getBlockState(table).is(Blocks.CRAFTING_TABLE)) {
            b.level.destroyBlock(table, false, b.mob);
            b.inv.add(new ItemStack(Items.CRAFTING_TABLE));
            b.noteWorkstation(null, true);
        }
        ownTable = false;
        table = null;
    }
}
