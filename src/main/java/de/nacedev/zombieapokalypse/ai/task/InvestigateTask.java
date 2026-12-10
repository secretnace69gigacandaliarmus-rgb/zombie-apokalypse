package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import net.minecraft.core.BlockPos;

/**
 * Einem Geraeusch nachgehen (Graben, Kampf, Schritte, Explosion) - notfalls hingraben.
 */
public final class InvestigateTask extends Task {
    private final BlockPos pos;
    private int lookTimer;

    public InvestigateTask(ZombieBrain b, BlockPos pos) {
        super(b);
        this.pos = pos;
    }

    @Override
    public Kind kind() {
        return Kind.INVESTIGATE;
    }

    @Override
    protected Status tick() {
        if (pos == null) return Status.FAILED;
        if (b.hasTarget() && b.target() != null) return Status.SUCCESS;
        if (ticks > 700) return Status.FAILED;
        b.setIntent(Intent.INVESTIGATE);
        boolean underground = !b.level.canSeeSky(pos.above());
        boolean tactical = b.has(Skill.DIG) && underground && b.level() >= 3;
        double speed = b.level() >= 5 ? b.chaseSpeed() * 0.9 : b.walkSpeed();
        b.nav.moveTo(pos, 2, speed, tactical, Navigator.KIND_STAND);
        Navigator.Status st = b.nav.tick();
        if (st == Navigator.Status.ARRIVED || (st == Navigator.Status.NO_PATH && ticks > 120)) {
            b.nav.stop();
            lookTimer++;
            if (lookTimer % 15 == 1) {
                b.mob.getLookControl().setLookAt(b.mob.getX() + b.mob.getRandom().nextGaussian() * 5,
                        b.mob.getEyeY() + b.mob.getRandom().nextGaussian(), b.mob.getZ() + b.mob.getRandom().nextGaussian() * 5);
            }
            if (lookTimer > 50) return Status.SUCCESS;
        }
        return Status.RUNNING;
    }
}
