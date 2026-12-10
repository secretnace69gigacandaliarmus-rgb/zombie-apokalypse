package de.nacedev.zombieapokalypse.ai.nav;

import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.Switches;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.path.BlockInfo;
import de.nacedev.zombieapokalypse.ai.path.TacticalPathfinder.MoveType;
import de.nacedev.zombieapokalypse.ai.path.TacticalPathfinder.Step;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Fuehrt einen einzelnen Schritt des taktischen Weges aus: abbauen, Block setzen, laufen,
 * springen, Saeule bauen, klettern, schwimmen.
 */
final class StepExecutor {
    private final ZombieBrain b;
    private Step step;
    private MoveType prevType;
    private int ticks;
    private int phase;
    private boolean placed;
    private int jumpWait;
    private int switchWait;

    StepExecutor(ZombieBrain b) {
        this.b = b;
    }

    void begin(Step s) {
        prevType = step != null ? step.type : null;
        step = s;
        ticks = 0;
        phase = 0;
        placed = false;
        jumpWait = 0;
        switchWait = 0;
    }

    void reset() {
        step = null;
        prevType = null;
    }

    @Nullable
    MoveType type() {
        return step == null ? null : step.type;
    }

    @Nullable
    Step step() {
        return step;
    }

    /** Mitten im Klettern/Saeulenbau nicht abbrechen. */
    boolean canInterrupt() {
        return step == null || (b.mob.onGround() && step.type != MoveType.PILLAR);
    }

    /** 1 = fertig, 0 = laeuft, -1 = fehlgeschlagen. */
    int tick(double speed) {
        if (step == null) return -1;
        Zombie mob = b.mob;
        ServerLevel level = b.level;
        ticks++;
        if (ticks > 120 + step.expectedTicks * 3) return -1;
        if (ticks % 10 == 0 && distTo(step.from) > 3.2 && distTo(step.pos) > 3.2) return -1;

        // Senkrechte Zuege: erst in die Mitte stellen
        boolean vertical = step.type == MoveType.PILLAR || step.type == MoveType.DIG_DOWN;
        if (vertical && phase == 0) {
            Vec3 c = Vec3.atBottomCenterOf(step.from);
            if (hdist(c) > 0.2 && ticks < 25 && mob.onGround()) {
                mob.getMoveControl().setWantedPosition(c.x, mob.getY(), c.z, 0.5);
                return 0;
            }
            phase = 1;
        }

        // Bloecke abbauen
        for (BlockPos p : step.breaks) {
            BlockState s = level.getBlockState(p);
            int f = BlockInfo.flags(s);
            if ((f & BlockInfo.PASSABLE) != 0 && (f & BlockInfo.SLOW) == 0) continue;
            if ((f & BlockInfo.LAVA) != 0) return -1;
            if ((f & BlockInfo.OPENABLE) != 0) {
                b.openDoor(p, s);
                continue;
            }
            if ((f & BlockInfo.METAL_DOOR) != 0 && b.has(Skill.PRESS_BUTTONS)) {
                int r = metalDoor(p, s);
                if (r == 1) continue;
                if (r == 0) return 0;
                if (r < -1) return -1;
                // r == -1: kein Schalter -> wie einen normalen Block abbauen (wenn erlaubt)
                if (!b.has(Skill.DIG)) return -1;
            }
            if (!b.breaker.inReach(p)) {
                Vec3 c = Vec3.atBottomCenterOf(step.from);
                mob.getMoveControl().setWantedPosition(c.x, c.y, c.z, 0.7);
                return ticks > 50 ? -1 : 0;
            }
            hold();
            int r = b.breaker.tick(p);
            if (r < 0) return -1;
            if (r == 0) {
                b.setIntent(Intent.DIG_TO);
                return 0;
            }
        }
        openIfDoor(step.pos);
        openIfDoor(step.pos.above());

        // Bruecke / Treppenstufe setzen
        if (step.place != null && step.type != MoveType.PILLAR && !placed) {
            BlockState s = level.getBlockState(step.place);
            if (s.canBeReplaced()) {
                if (!b.placeBuildingBlock(step.place)) return -1;
                b.setIntent(step.type == MoveType.BRIDGE ? Intent.BRIDGE : Intent.BUILD_UP);
            }
            placed = true;
        }
        return move(speed);
    }

    private int move(double speed) {
        Zombie mob = b.mob;
        BlockPos to = step.pos;
        Vec3 c = Vec3.atBottomCenterOf(to);
        switch (step.type) {
            case WALK, BRIDGE, DESCEND, FALL -> {
                boolean fromCling = prevType == MoveType.CLIMB_UP || prevType == MoveType.CLIMB_DOWN;
                if (fromCling && !mob.onGround() && ticks < 16) mantle(c);
                double sp = step.type == MoveType.WALK && step.breaks.isEmpty() ? speed : Math.min(speed, 1.0);
                walk(c, sp);
                if (step.type == MoveType.WALK && step.breaks.isEmpty() && b.mob.isSprinting() != (sp > 1.05)) {
                    mob.setSprinting(sp > 1.05);
                }
                if (atColumn(to) && Math.abs(mob.getY() - to.getY()) < 0.7) {
                    if (step.type != MoveType.FALL || mob.onGround() || mob.isInWater()) return 1;
                }
                if (step.type == MoveType.FALL && mob.onGround() && mob.getY() < to.getY() - 1.0) return 1;
            }
            case ASCEND -> {
                walk(new Vec3(c.x, to.getY(), c.z), 0.9);
                if (mob.onGround() && (mob.horizontalCollision || hdist(c) < 0.95)) mob.getJumpControl().jump();
                if (atColumn(to) && mob.getY() >= to.getY() - 0.45 && mob.onGround()) return 1;
                b.setIntent(Intent.BUILD_UP);
            }
            case PARKOUR -> {
                Vec3 fromC = Vec3.atBottomCenterOf(step.from);
                Vec3 dir = c.subtract(fromC);
                dir = new Vec3(dir.x, 0, dir.z).normalize();
                mob.setSprinting(true);
                mob.getMoveControl().setWantedPosition(c.x + dir.x, c.y, c.z + dir.z, 1.3);
                double along = (mob.getX() - fromC.x) * dir.x + (mob.getZ() - fromC.z) * dir.z;
                if (mob.onGround() && along > 0.2 && phase < 2) {
                    mob.getJumpControl().jump();
                    phase = 2;
                }
                if (atColumn(to) && mob.onGround() && Math.abs(mob.getY() - to.getY()) < 0.6) {
                    mob.setSprinting(false);
                    return 1;
                }
                if (phase == 2 && mob.onGround() && mob.getY() < to.getY() - 1.5) return -1;
            }
            case PILLAR -> {
                Vec3 fc = Vec3.atBottomCenterOf(step.from);
                mob.getMoveControl().setWantedPosition(fc.x, to.getY(), fc.z, 0.4);
                b.setIntent(Intent.BUILD_UP);
                if (!placed) {
                    if (phase < 3) {
                        if (mob.onGround()) {
                            mob.getJumpControl().jump();
                            phase = 3;
                            jumpWait = 0;
                        }
                        return 0;
                    }
                    jumpWait++;
                    if (mob.getY() >= step.from.getY() + 0.98) {
                        if (b.level.getBlockState(step.from).canBeReplaced()) {
                            if (!b.placeBuildingBlock(step.from)) return jumpWait > 20 ? -1 : 0;
                        }
                        placed = true;
                    } else if (jumpWait > 14 && mob.onGround()) {
                        phase = 1;
                    }
                    return 0;
                }
                if (mob.onGround() && mob.getY() >= to.getY() - 0.1) return 1;
            }
            case DIG_DOWN -> {
                mob.getMoveControl().setWantedPosition(c.x, to.getY(), c.z, 0.4);
                if (mob.onGround() && mob.getY() <= to.getY() + 0.2 && atColumn(to)) return 1;
                if (mob.onGround() && mob.getY() < to.getY() - 0.5) return 1;
            }
            case CLIMB_UP -> {
                b.setIntent(Intent.CLIMB);
                Vec3 cc = Vec3.atBottomCenterOf(step.from);
                Direction w = step.wall;
                if (w != null) {
                    mob.getMoveControl().setWantedPosition(cc.x + w.getStepX() * 0.6, to.getY() + 1, cc.z + w.getStepZ() * 0.6, 0.5);
                } else {
                    mob.getMoveControl().setWantedPosition(cc.x, to.getY() + 1, cc.z, 0.5);
                }
                Vec3 dm = mob.getDeltaMovement();
                double hx = (cc.x - mob.getX()) * 0.15;
                double hz = (cc.z - mob.getZ()) * 0.15;
                if (w != null) {
                    hx += w.getStepX() * 0.03;
                    hz += w.getStepZ() * 0.03;
                }
                mob.setDeltaMovement(dm.x * 0.5 + hx, Math.max(dm.y, b.climbSpeed()), dm.z * 0.5 + hz);
                mob.resetFallDistance();
                if (mob.getY() >= to.getY() - 0.02) {
                    b.statClimbs++;
                    b.clingFor(15);
                    return 1;
                }
            }
            case CLIMB_DOWN -> {
                Vec3 cc = Vec3.atBottomCenterOf(step.from);
                Vec3 dm = mob.getDeltaMovement();
                mob.setDeltaMovement((cc.x - mob.getX()) * 0.2, -0.15, (cc.z - mob.getZ()) * 0.2);
                mob.resetFallDistance();
                if (mob.getY() <= to.getY() + 0.05 || (mob.onGround() && mob.getY() <= step.from.getY() - 0.5)) return 1;
                if (dm.y > 0.5) return -1;
            }
            case SWIM -> {
                mob.getMoveControl().setWantedPosition(c.x, to.getY(), c.z, 1.0);
                if (to.getY() >= step.from.getY()) mob.getJumpControl().jump();
                if (atColumn(to) && Math.abs(mob.getY() - to.getY()) < 0.8) return 1;
            }
        }
        return 0;
    }

    /**
     * Eisentuer: Knopf/Hebel daneben druecken und warten, bis sie aufgeht.
     * 1 = offen, 0 = warten, -1 = kein Schalter (abbauen), -2 = aufgeben.
     */
    private int metalDoor(BlockPos p, BlockState s) {
        if (Switches.isOpen(s)) {
            switchWait = 0;
            return 1;
        }
        ServerLevel level = b.level;
        BlockPos lower = Switches.lowerHalf(p, s);
        if (Switches.knownNoSwitch(level, lower)) return -1;
        // Erst an den Startpunkt vor der Tuer stellen
        Vec3 c = Vec3.atBottomCenterOf(step.from);
        if (hdist(c) > 0.7 && switchWait == 0 && ticks < 40) {
            b.mob.getMoveControl().setWantedPosition(c.x, c.y, c.z, 0.7);
            return 0;
        }
        b.setIntent(Intent.PRESS_BUTTON);
        if (switchWait == 0 || switchWait % 20 == 0) {
            int r = Switches.pressFor(b, lower);
            if (r == Switches.NONE) {
                Switches.markNoSwitch(level, lower);
                switchWait = 0;
                return -1;
            }
            if (r == Switches.TOO_FAR) {
                BlockPos sw = Switches.visibleSwitch(b, lower);
                if (sw != null) {
                    Vec3 t = Vec3.atBottomCenterOf(sw);
                    b.mob.getMoveControl().setWantedPosition(t.x, b.mob.getY(), t.z, 0.7);
                }
            }
        }
        switchWait++;
        if (switchWait > 70) {
            Switches.markNoSwitch(level, lower);
            switchWait = 0;
            return -2;
        }
        return 0;
    }

    /** Ueber eine Kante ziehen (nach dem Klettern). */
    private void mantle(Vec3 target) {
        Zombie mob = b.mob;
        Vec3 d = target.subtract(mob.position());
        Vec3 h = new Vec3(d.x, 0, d.z);
        if (h.lengthSqr() > 1e-4) h = h.normalize().scale(0.12);
        Vec3 dm = mob.getDeltaMovement();
        mob.setDeltaMovement(h.x, Math.max(dm.y, 0.06), h.z);
        mob.resetFallDistance();
    }

    private void walk(Vec3 c, double speed) {
        Zombie mob = b.mob;
        mob.getMoveControl().setWantedPosition(c.x, c.y, c.z, speed);
        mob.getLookControl().setLookAt(c.x, c.y + 1.4, c.z);
    }

    /** Beim Abbauen stehen bleiben (beim Klettern an der Wand festhalten). */
    private void hold() {
        Zombie mob = b.mob;
        Vec3 c = Vec3.atBottomCenterOf(step.from);
        mob.getMoveControl().setWantedPosition(c.x, mob.getY(), c.z, 0.3);
        if (!mob.onGround() && !mob.isInWater() && (step.type == MoveType.CLIMB_UP || prevType == MoveType.CLIMB_UP)) {
            Vec3 dm = mob.getDeltaMovement();
            mob.setDeltaMovement(dm.x * 0.5, 0.0, dm.z * 0.5);
            mob.resetFallDistance();
        }
    }

    private void openIfDoor(BlockPos p) {
        BlockState s = b.level.getBlockState(p);
        if ((BlockInfo.flags(s) & BlockInfo.OPENABLE) != 0) b.openDoor(p, s);
    }

    private boolean atColumn(BlockPos p) {
        return Mth.floor(b.mob.getX()) == p.getX() && Mth.floor(b.mob.getZ()) == p.getZ();
    }

    private double hdist(Vec3 c) {
        double dx = b.mob.getX() - c.x, dz = b.mob.getZ() - c.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private double distTo(BlockPos p) {
        return Math.sqrt(b.mob.distanceToSqr(Vec3.atBottomCenterOf(p)));
    }
}
