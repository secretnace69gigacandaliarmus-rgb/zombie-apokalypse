package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Role;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import de.nacedev.zombieapokalypse.economy.ZombieInventory;
import de.nacedev.zombieapokalypse.world.Squad;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Ausruestung oder Rohstoffe an einen Kameraden uebergeben (Schmied ruestet das Team aus,
 * Graeber bringen dem Schmied Eisen und Diamanten).
 */
public final class DeliverTask extends Task {
    private final ZombieBrain to;
    private final Predicate<ItemStack> what;
    private final int maxCount;

    public DeliverTask(ZombieBrain b, ZombieBrain to, Predicate<ItemStack> what, int maxCount) {
        super(b);
        this.to = to;
        this.what = what;
        this.maxCount = maxCount;
    }

    @Nullable
    public static Task maybe(ZombieBrain b) {
        if (!b.has(Skill.TEAM_GEAR)) return null;
        Squad sq = b.squad();
        // Kameraden: der eigene Trupp und alle schlauen Zombies in der Naehe
        List<ZombieBrain> mates = new ArrayList<>();
        if (sq != null) mates.addAll(sq.brains());
        for (ZombieBrain o : SmartZombies.brainsIn(b.level, b.mob.getBoundingBox().inflate(24, 8, 24))) {
            if (!mates.contains(o)) mates.add(o);
        }
        if (mates.size() < 2) return null;
        // 1) Ueberzaehlige Ausruestung an den, der sie am meisten braucht
        for (int i = 0; i < ZombieInventory.SIZE; i++) {
            ItemStack s = b.inv.items.get(i);
            if (s.isEmpty() || !Gear.isGear(s) || !Gear.isSpare(b, s)) continue;
            ZombieBrain best = null;
            double bestGain = 0;
            for (ZombieBrain o : mates) {
                if (o == b || o.mob.distanceToSqr(b.mob) > 40 * 40 || o.hasTarget()) continue;
                // Nutzen geteilt durch Entfernung: lieber dem Kameraden direkt daneben
                double gain = Gear.upgradeValue(o, s) / (1.0 + o.mob.distanceTo(b.mob) / 8.0);
                if (gain > bestGain) {
                    bestGain = gain;
                    best = o;
                }
            }
            if (best != null) {
                final ItemStack ref = s;
                return new DeliverTask(b, best, x -> x == ref, 1);
            }
        }
        // 2) Rohstoffe zum Schmied
        if (sq != null && b.role != Role.SMITH) {
            ZombieBrain smith = sq.withRole(Role.SMITH, b);
            if (smith != null && smith.mob.distanceToSqr(b.mob) < 48 * 48 && !smith.hasTarget()) {
                int iron = b.inv.count(Items.IRON_INGOT) + b.inv.count(Gear::isIronSmeltable);
                int dia = b.inv.count(Items.DIAMOND);
                boolean done = Gear.isWellEquipped(b) || b.role == Role.MINER;
                if (done && (iron >= 6 || dia >= 3)) {
                    return new DeliverTask(b, smith, x -> x.is(Items.IRON_INGOT) || Gear.isIronSmeltable(x) || x.is(Items.DIAMOND) || x.is(Items.COAL), 64 * 4);
                }
            }
        }
        return null;
    }

    @Override
    public Kind kind() {
        return Kind.DELIVER;
    }

    @Override
    protected Status tick() {
        if (ticks > 600 || !to.mob.isAlive() || !to.isActive()) return Status.FAILED;
        b.setIntent(Intent.DELIVER);
        if (b.mob.distanceToSqr(to.mob) > 2.6 * 2.6) {
            b.nav.chase(to.mob, b.walkSpeed() * 1.1, false);
            Navigator.Status st = b.nav.tick();
            if (st == Navigator.Status.NO_PATH && ticks > 160) return Status.FAILED;
            return Status.RUNNING;
        }
        b.nav.stop();
        b.mob.getLookControl().setLookAt(to.mob, 30f, 30f);
        int moved = 0;
        for (int i = 0; i < ZombieInventory.SIZE && moved < maxCount; i++) {
            ItemStack s = b.inv.items.get(i);
            if (s.isEmpty() || !what.test(s)) continue;
            int n = Math.min(s.getCount(), maxCount - moved);
            ItemStack give = s.split(n);
            if (s.isEmpty()) b.inv.items.set(i, ItemStack.EMPTY);
            ItemStack left = to.inv.add(give);
            if (!left.isEmpty()) {
                b.inv.add(left);
                break;
            }
            moved += n;
        }
        if (moved == 0) return Status.FAILED;
        b.statDelivered += moved;
        Gear.equipBest(to);
        b.mob.swing(InteractionHand.MAIN_HAND);
        to.mob.swing(InteractionHand.OFF_HAND);
        b.level.playSound(null, to.mob.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.HOSTILE, 0.6f, 0.8f);
        b.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, to.mob.getX(), to.mob.getY() + 1.8, to.mob.getZ(), 6, 0.3, 0.3, 0.3, 0.0);
        return Status.SUCCESS;
    }
}
