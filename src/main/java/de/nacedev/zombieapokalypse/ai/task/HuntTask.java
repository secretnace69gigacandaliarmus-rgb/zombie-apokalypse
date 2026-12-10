package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.Combat;
import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.ai.path.TacticalPathfinder;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import de.nacedev.zombieapokalypse.util.Msg;
import de.nacedev.zombieapokalypse.world.Adapt;
import de.nacedev.zombieapokalypse.world.HordeManager;
import de.nacedev.zombieapokalypse.world.Learning;
import de.nacedev.zombieapokalypse.world.NoiseTracker;
import de.nacedev.zombieapokalypse.world.Squad;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Jagd auf ein Ziel: verfolgen (mit Sprint, Abfangen, Flankieren, Zickzack), kaempfen,
 * sich hingraben/hinbauen/hochklettern, Fernkampf, auf Verstaerkung warten oder die Wand sprengen.
 */
public final class HuntTask extends Task {
    private Task sub;
    private int strategyCooldown = 40;
    private int stalkTicks;
    private int lostTicks;
    private long lastDigWarn = -10000;

    public HuntTask(ZombieBrain b) {
        super(b);
    }

    @Override
    public Kind kind() {
        return Kind.HUNT;
    }

    @Override
    public void stop() {
        if (sub != null) sub.stop();
        sub = null;
        b.undermine.stop();
        b.setSneaking(false);
        if (b.mob.isSprinting()) b.mob.setSprinting(false);
    }

    @Override
    protected Status tick() {
        LivingEntity t = b.target();
        if (t == null) return Status.FAILED;
        Zombie mob = b.mob;

        if (sub != null) {
            b.setSneaking(false);
            Status s = sub.run();
            if (s == Status.RUNNING) return Status.RUNNING;
            sub.stop();
            sub = null;
            strategyCooldown = 80;
            b.nav.stop();
        }
        if (strategyCooldown > 0) strategyCooldown--;
        if (mob.getTarget() != t) mob.setTarget(t);
        if (!b.isResourceHunt()) mob.setAggressive(true);

        double dist = mob.distanceTo(t);
        boolean see = b.isTargetVisible() || (dist < 6 && mob.getSensing().hasLineOfSight(t));

        // Creeper: zuschlagen und weg, bevor er explodiert
        if (t instanceof Creeper c && (c.getSwellDir() > 0 || c.isIgnited())) {
            b.flee(c.position(), 30);
            return Status.RUNNING;
        }
        b.setIntent(t instanceof Creeper ? Intent.HUNT_CREEPER : Intent.CHASE);

        // Lautlos anschleichen, solange der Spieler nicht hinsieht
        boolean sneak = b.has(Skill.SILENT) && t instanceof Player sp0 && dist > 4.5 && !Combat.lookingAt(sp0, mob, 0.6);
        b.setSneaking(sneak);

        // Ziel nicht mehr wahrgenommen: letzte Position / Faehrte
        if (!b.targetFresh(40)) {
            b.undermine.stop();
            return track();
        }
        lostTicks = 0;

        // Wenig Leben / isst gerade: Blut wittern, alle greifen sofort an
        boolean weak = b.targetWeak();
        if (weak && see && t instanceof ServerPlayer wp) {
            Learning.bloodScent(wp);
            HordeManager.alert(b, t);
        }

        if (!weak && t instanceof Player p && shouldStalk(p, dist)) {
            stalk(p, dist);
            return Status.RUNNING;
        }
        stalkTicks = Math.max(0, stalkTicks - 1);

        b.combat.update(t, dist, see);
        if (b.isClinging() && dist < 3.2) b.clingFor(10);

        // Schon dabei, den Turm einzureissen: weitermachen
        if (b.undermine.isBusy() && b.undermine.tick(t)) return Status.RUNNING;

        Vec3 flank = flankOffset(t, dist);
        Vec3 dodge = b.combat.dodgeTarget(t, dist);
        if (dodge != null && see && dist < 18) {
            mob.getNavigation().stop();
            mob.getMoveControl().setWantedPosition(dodge.x, mob.getY(), dodge.z, b.chaseSpeed());
            if (b.has(Skill.SPRINT) && !mob.isSprinting()) mob.setSprinting(true);
            return Status.RUNNING;
        }
        if (b.combat.directApproach(t, dist, see, flank)) {
            b.setIntent(b.combat.isBreakingShield() ? Intent.BREAK_SHIELD : Intent.ATTACK);
            return Status.RUNNING;
        }

        // Steht das Ziel auf einer schmalen Saeule? Block unter den Fuessen wegschlagen
        if (b.undermine.tick(t)) return Status.RUNNING;

        boolean unreachable = b.nav.isUnreachable();
        if (b.combat.ranged(t, dist, see, unreachable)) {
            b.setIntent(Intent.SNIPE);
            return Status.RUNNING;
        }

        if (unreachable && strategyCooldown == 0) {
            Task s = chooseStrategy(t);
            strategyCooldown = 100;
            if (s != null) {
                sub = s;
                sub.start();
                return Status.RUNNING;
            }
        }

        boolean tactical = b.has(Skill.DIG) || b.has(Skill.BUILD) || b.has(Skill.CLIMB) || b.has(Skill.PRESS_BUTTONS);
        BlockPos predicted = intercept(t, dist);
        if (predicted != null) {
            b.nav.moveTo(predicted, 1, b.chaseSpeed(), tactical, Navigator.KIND_STAND);
        } else if (flank != null && dist > 3.5 && dist < 12) {
            b.nav.moveTo(BlockPos.containing(flank), 1, b.chaseSpeed(), tactical, Navigator.KIND_STAND);
        } else {
            b.nav.chase(t, b.chaseSpeed(), tactical);
        }
        Navigator.Status st = b.nav.tick();
        describeMove(t);
        if (b.isSneaking() && b.intent() == Intent.CHASE) b.setIntent(Intent.SNEAK);
        if (st == Navigator.Status.ARRIVED && dist > 2.5) b.nav.stop();
        return Status.RUNNING;
    }

    /** Ziel verloren: zur letzten bekannten Position, dann der Faehrte nach. */
    private Status track() {
        BlockPos goal = b.lastKnownPos();
        if (goal == null || b.targetLost(b.now())) return Status.FAILED;
        b.setIntent(Intent.TRACK);
        boolean tactical = b.has(Skill.DIG) || b.has(Skill.BUILD) || b.has(Skill.PRESS_BUTTONS);
        b.nav.moveTo(goal, 1, b.walkSpeed() * 1.15, tactical, Navigator.KIND_STAND);
        Navigator.Status st = b.nav.tick();
        if (st == Navigator.Status.ARRIVED || (st == Navigator.Status.NO_PATH && b.nav.isUnreachable())) {
            if (!b.followTrail()) {
                lostTicks++;
                if (lostTicks % 20 == 1) {
                    b.mob.getLookControl().setLookAt(b.mob.getX() + b.mob.getRandom().nextGaussian() * 4, b.mob.getEyeY(), b.mob.getZ() + b.mob.getRandom().nextGaussian() * 4);
                }
                if (lostTicks > 80) return Status.FAILED;
            }
        }
        describeMove(null);
        return Status.RUNNING;
    }

    private void describeMove(@Nullable LivingEntity t) {
        TacticalPathfinder.Step s = b.nav.currentStep();
        if (s == null) return;
        switch (s.type) {
            case PILLAR, ASCEND -> b.setIntent(s.place != null || s.type == TacticalPathfinder.MoveType.PILLAR ? Intent.BUILD_UP : Intent.CHASE);
            case BRIDGE -> b.setIntent(Intent.BRIDGE);
            case CLIMB_UP -> b.setIntent(Intent.CLIMB);
            default -> {
                if (!s.breaks.isEmpty()) b.setIntent(Intent.DIG_TO);
            }
        }
        // Spieler unter der Erde hoert das Graben
        if (t instanceof ServerPlayer p && !s.breaks.isEmpty() && b.now() - lastDigWarn > 600 && b.mob.distanceTo(p) < 14
                && !b.mob.getSensing().hasLineOfSight(p)) {
            lastDigWarn = b.now();
            Msg.actionBar(p, Component.translatable("msg.zombieapokalypse.digging_near").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
    }

    // ------------------------------------------------------------------ Taktik

    /** Gegen starke Spieler nicht allein angreifen, sondern auf Verstaerkung warten. */
    private boolean shouldStalk(Player p, double dist) {
        if (b.targetWeak()) return false;
        if (!b.has(Skill.FLANK) || stalkTicks > 400 || dist > 22 || dist < 3.0) return false;
        Zombie mob = b.mob;
        double threat = p.getArmorValue() + Gear.weaponDamage(p.getMainHandItem()) * 1.5 + (p.getHealth() > 14 ? 3 : 0);
        double power = mob.getArmorValue() + Gear.weaponDamage(mob.getMainHandItem()) + 4;
        double ratio = 1.6 - 0.6 * b.adapt(Adapt.MELEE);
        if (threat < power * ratio) return false;
        int allies = 0;
        for (ZombieBrain o : SmartZombies.brainsIn(b.level, mob.getBoundingBox().inflate(10))) {
            if (o != b && o.isHunting(p)) allies++;
        }
        return allies < 2;
    }

    private void stalk(Player p, double dist) {
        Zombie mob = b.mob;
        stalkTicks += 2;
        b.setIntent(Intent.STALK);
        mob.getLookControl().setLookAt(p, 30f, 30f);
        if (dist < 7) {
            Vec3 away = mob.position().subtract(p.position()).normalize().scale(5).add(mob.position());
            b.nav.moveTo(BlockPos.containing(away), 1, b.chaseSpeed(), false, Navigator.KIND_STAND);
            b.nav.tick();
        } else if (dist > 12) {
            b.nav.chase(p, b.walkSpeed(), true);
            b.nav.tick();
        } else {
            b.nav.stop();
            if (mob.isSprinting()) mob.setSprinting(false);
        }
        if (stalkTicks % 60 == 2) HordeManager.alert(b, p);
    }

    /** Wo wird der fliehende Spieler gleich sein? */
    @Nullable
    private BlockPos intercept(LivingEntity t, double dist) {
        if (!b.has(Skill.INTERCEPT) || !(t instanceof Player p) || dist < 8 || dist > 40 || !b.isTargetVisible()) return null;
        if (!p.isSprinting() && b.adapt(Adapt.FLEE) < 0.3) return null;
        Vec3 v = NoiseTracker.velocity(p.getUUID(), b.now());
        if (v.horizontalDistance() < 0.12) return null;
        double zombieSpeed = 0.25;
        double lead = Math.min(40, dist / zombieSpeed) * 0.6;
        Vec3 pred = p.position().add(v.x * lead, 0, v.z * lead);
        BlockPos bp = BlockPos.containing(pred);
        if (!b.level.isLoaded(bp)) return null;
        return bp;
    }

    /** Im Trupp von verschiedenen Seiten angreifen. */
    @Nullable
    private Vec3 flankOffset(LivingEntity t, double dist) {
        if (!b.has(Skill.FLANK) || dist < 2.5 || dist > 14) return null;
        if (!(t instanceof Player tp)) return null;
        Squad sq = b.squad();
        if (sq == null || sq.size() < 2) return null;
        List<ZombieBrain> mates = sq.brains();
        int idx = 0;
        int count = 0;
        for (ZombieBrain o : mates) {
            if (o == b || o.isHunting(tp)) {
                if (o == b) idx = count;
                count++;
            }
        }
        if (count < 2) return null;
        Vec3 base = b.mob.position().subtract(t.position());
        double baseAngle = Math.atan2(base.z, base.x);
        double angle = baseAngle + (idx - (count - 1) / 2.0) * (Math.PI / Math.max(2, count));
        double r = Math.min(3.0, dist * 0.6);
        return t.position().add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
    }

    @Nullable
    private Task chooseStrategy(LivingEntity t) {
        if (b.has(Skill.TNT) && b.inv.has(Items.TNT) && BreachTask.worthIt(b, t)) return new BreachTask(b, t);
        if (b.has(Skill.BUILD) && b.inv.buildingBlocks() < 10 && t.getY() > b.mob.getY() + 2.5) {
            return new GatherBlocksTask(b, 24, false);
        }
        // Sprengmeister im Trupp um Hilfe bitten
        Squad sq = b.squad();
        if (sq != null && b.has(Skill.TNT)) {
            for (ZombieBrain o : sq.brains()) {
                if (o != b && o.inv.has(Items.TNT) && o.mob.distanceToSqr(b.mob) < 40 * 40) {
                    o.offerTarget(t, t.blockPosition(), b.now());
                    break;
                }
            }
        }
        return null;
    }
}
