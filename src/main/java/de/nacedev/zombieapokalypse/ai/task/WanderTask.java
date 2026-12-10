package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.world.ApocalypseData;
import de.nacedev.zombieapokalypse.world.PlayerProfile;
import de.nacedev.zombieapokalypse.world.Squad;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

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
        // Belagerung: zu deinem Zuhause ziehen, sobald sie wissen, wo es ist
        if (b.has(Skill.HOME_SIEGE) && mob.getRandom().nextFloat() < (b.level.isDay() ? 0.15f : 0.35f)) {
            BlockPos home = nearestHome();
            if (home != null && home.distSqr(mob.blockPosition()) > 10 * 10) {
                Vec3 dir = Vec3.atBottomCenterOf(home).subtract(mob.position());
                double len = Math.min(20, dir.length());
                Vec3 g = mob.position().add(dir.normalize().scale(len)).add(mob.getRandom().nextGaussian() * 3, 0, mob.getRandom().nextGaussian() * 3);
                goal = BlockPos.containing(g);
                speed = 1.0;
                b.setIntent(Intent.SIEGE);
                return;
            }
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

    /** Das naechste bekannte Zuhause eines Spielers, der gerade in dieser Dimension online ist. */
    @Nullable
    private BlockPos nearestHome() {
        ApocalypseData data = ApocalypseData.get(b.level.getServer());
        BlockPos best = null;
        double bd = 160.0 * 160.0;
        for (ServerPlayer p : b.level.players()) {
            if (p.isCreative() || p.isSpectator()) continue;
            PlayerProfile prof = data.peekProfile(p.getUUID());
            if (prof == null) continue;
            BlockPos h = prof.home(b.level.dimension());
            if (h == null) continue;
            double d = h.distSqr(b.mob.blockPosition());
            if (d < bd) {
                bd = d;
                best = h;
            }
        }
        return best;
    }
}
