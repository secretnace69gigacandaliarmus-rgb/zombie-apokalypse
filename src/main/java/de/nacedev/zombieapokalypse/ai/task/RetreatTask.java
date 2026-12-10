package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.world.Squad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

/**
 * Bei wenig Leben: zurueckziehen (zum Trupp), essen, dann wieder angreifen.
 */
public final class RetreatTask extends Task {
    private int eatTimer;

    public RetreatTask(ZombieBrain b) {
        super(b);
    }

    @Override
    public Kind kind() {
        return Kind.RETREAT;
    }

    @Override
    protected Status tick() {
        Zombie mob = b.mob;
        if (ticks > 320 || mob.getHealth() > mob.getMaxHealth() * 0.75f || !b.hasFood()) return Status.SUCCESS;
        b.setIntent(Intent.RETREAT);
        LivingEntity t = b.target();
        if (t != null && mob.distanceTo(t) < 11) {
            Vec3 dest;
            Squad sq = b.squad();
            ZombieBrain leader = sq != null ? sq.leaderBrain() : null;
            if (leader != null && leader != b && leader.mob.distanceToSqr(t) > mob.distanceToSqr(t)) {
                dest = leader.mob.position();
            } else {
                Vec3 away = mob.position().subtract(t.position());
                away = new Vec3(away.x, 0, away.z);
                if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
                dest = mob.position().add(away.normalize().scale(9));
            }
            b.nav.moveTo(BlockPos.containing(dest), 2, b.chaseSpeed(), false, Navigator.KIND_STAND);
            b.nav.tick();
            if (++eatTimer % 40 == 0) b.eatSomething();
        } else {
            b.nav.stop();
            if (t != null) mob.getLookControl().setLookAt(t, 30f, 30f);
            if (++eatTimer % 24 == 0) b.eatSomething();
        }
        return Status.RUNNING;
    }
}
