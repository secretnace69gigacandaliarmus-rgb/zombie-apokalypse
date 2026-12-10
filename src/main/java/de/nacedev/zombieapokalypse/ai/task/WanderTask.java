package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.world.Squad;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

/**
 * Herumstreifen: beim Trupp bleiben, langsam in Richtung der Spieler ziehen, sonst zufaellig laufen.
 */
public final class WanderTask extends Task {
    private BlockPos goal;
    private int repick;
    private final int duration;
    private double speed = 0.9;

    public WanderTask(ZombieBrain b) {
        super(b);
        this.duration = 140 + b.mob.getRandom().nextInt(120);
    }

    @Override
    public Kind kind() {
        return Kind.WANDER;
    }

    @Override
    protected Status tick() {
        if (ticks > duration) return Status.SUCCESS;
        if (goal == null || --repick <= 0) pickGoal();
        if (goal == null) {
            b.setIntent(Intent.IDLE);
            return Status.RUNNING;
        }
        b.nav.moveTo(goal, 2, speed, false, Navigator.KIND_STAND);
        Navigator.Status st = b.nav.tick();
        if (st == Navigator.Status.ARRIVED || st == Navigator.Status.NO_PATH) {
            goal = null;
            repick = 20 + b.mob.getRandom().nextInt(60);
        }
        return Status.RUNNING;
    }

    private void pickGoal() {
        Zombie mob = b.mob;
        repick = 100 + mob.getRandom().nextInt(60);
        Squad sq = b.squad();
        ZombieBrain leader = sq != null ? sq.leaderBrain() : null;
        if (leader != null && leader != b && leader.mob.distanceToSqr(mob) > 16 * 16 && leader.mob.distanceToSqr(mob) < 96 * 96) {
            goal = leader.mob.blockPosition();
            speed = 1.0;
            b.setIntent(Intent.FOLLOW);
            return;
        }
        if (b.has(Skill.TRACKING) && mob.getRandom().nextFloat() < 0.55f) {
            ServerPlayer near = null;
            double bd = 96 * 96;
            for (ServerPlayer p : b.level.players()) {
                if (p.isCreative() || p.isSpectator()) continue;
                double d = p.distanceToSqr(mob);
                if (d < bd) {
                    bd = d;
                    near = p;
                }
            }
            if (near != null) {
                Vec3 dir = near.position().subtract(mob.position());
                double len = Math.min(16, dir.length());
                Vec3 g = mob.position().add(dir.normalize().scale(len)).add(mob.getRandom().nextGaussian() * 4, 0, mob.getRandom().nextGaussian() * 4);
                goal = BlockPos.containing(g);
                speed = 0.9;
                b.setIntent(Intent.WANDER);
                return;
            }
        }
        Vec3 r = DefaultRandomPos.getPos(mob, 10, 6);
        goal = r == null ? null : BlockPos.containing(r);
        speed = 0.85;
        b.setIntent(Intent.WANDER);
    }
}
