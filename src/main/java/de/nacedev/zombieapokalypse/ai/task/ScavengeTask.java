package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;

import javax.annotation.Nullable;

/**
 * Nuetzliche Gegenstaende vom Boden aufsammeln - auch deine verschossenen Pfeile.
 */
public final class ScavengeTask extends Task {
    private final Entity item;

    public ScavengeTask(ZombieBrain b, Entity item) {
        super(b);
        this.item = item;
    }

    @Nullable
    public static Task maybe(ZombieBrain b) {
        if (!b.has(Skill.PICKUP) || b.inv.isFull()) return null;
        Entity best = null;
        double bd = Double.MAX_VALUE;
        for (ItemEntity e : b.level.getEntitiesOfClass(ItemEntity.class, b.mob.getBoundingBox().inflate(10, 4, 10),
                e -> e.isAlive() && !e.hasPickUpDelay() && b.wantsItem(e.getItem()))) {
            double d = e.distanceToSqr(b.mob);
            if (d < bd) {
                bd = d;
                best = e;
            }
        }
        if (best == null && b.has(Skill.BOWS)) {
            for (AbstractArrow a : b.level.getEntitiesOfClass(AbstractArrow.class, b.mob.getBoundingBox().inflate(10, 4, 10),
                    a -> a.isAlive() && a.pickup == AbstractArrow.Pickup.ALLOWED && a.getDeltaMovement().lengthSqr() < 0.01)) {
                double d = a.distanceToSqr(b.mob);
                if (d < bd) {
                    bd = d;
                    best = a;
                }
            }
        }
        return best == null ? null : new ScavengeTask(b, best);
    }

    @Override
    public Kind kind() {
        return Kind.SCAVENGE;
    }

    @Override
    protected Status tick() {
        if (!item.isAlive()) return Status.SUCCESS;
        if (ticks > 300) return Status.FAILED;
        b.setIntent(Intent.SCAVENGE);
        if (b.mob.distanceToSqr(item) < 2.2) {
            if (item instanceof ItemEntity ie) b.pickup(ie);
            else if (item instanceof AbstractArrow a) b.pickupArrow(a);
            return Status.SUCCESS;
        }
        b.nav.moveTo(item.blockPosition(), 0, b.walkSpeed() * 1.1, false, Navigator.KIND_STAND);
        Navigator.Status st = b.nav.tick();
        if (st == Navigator.Status.NO_PATH) return Status.FAILED;
        if (st == Navigator.Status.ARRIVED) {
            b.mob.getMoveControl().setWantedPosition(item.getX(), item.getY(), item.getZ(), 1.0);
        }
        return Status.RUNNING;
    }
}
