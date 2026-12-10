package de.nacedev.zombieapokalypse.ai.nav;

import de.nacedev.zombieapokalypse.world.DangerMemory;
import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.path.BlockInfo;
import de.nacedev.zombieapokalypse.ai.path.PathScheduler;
import de.nacedev.zombieapokalypse.ai.path.TacticalPathfinder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Bewegung zu einem Ziel: zuerst der normale Minecraft-Weg, und wenn der nicht hinkommt,
 * der taktische Weg mit Graben, Bauen, Klettern und Springen.
 */
public final class Navigator {
    public enum Status { IDLE, MOVING, ARRIVED, WAITING, NO_PATH }

    public static final int KIND_ATTACK = 0;
    public static final int KIND_STAND = 1;
    public static final int KIND_TOUCH = 2;

    private final ZombieBrain b;
    private final StepExecutor exec;

    private LivingEntity goalEntity;
    private BlockPos goalPos;
    private int range = 1;
    private int kind = KIND_STAND;
    private double speed = 1.0;
    private boolean tactical;

    private boolean useTactical;
    private int repathTimer;
    private int vanillaFails;
    private PathScheduler.Job job;
    private List<TacticalPathfinder.Step> steps;
    private int stepIdx;
    private int stepFails;
    private int noPathCount;
    private long tacticalRetryAt;
    private BlockPos plannedGoal;
    private Vec3 lastPos = Vec3.ZERO;
    private int stuckTicks;
    private boolean unreachable;
    private Status lastStatus = Status.IDLE;

    public Navigator(ZombieBrain b) {
        this.b = b;
        this.exec = new StepExecutor(b);
    }

    public void chase(LivingEntity e, double speed, boolean tactical) {
        if (goalEntity != e || goalPos != null || kind != KIND_ATTACK) {
            reset();
            goalEntity = e;
            goalPos = null;
            kind = KIND_ATTACK;
        }
        this.speed = speed;
        this.tactical = tactical;
        this.range = 0;
    }

    public void moveTo(BlockPos pos, int range, double speed, boolean tactical, int kind) {
        if (goalEntity != null || goalPos == null || goalPos.distManhattan(pos) > 1 || this.kind != kind) {
            reset();
            goalPos = pos.immutable();
            goalEntity = null;
            this.kind = kind;
        }
        this.range = range;
        this.speed = speed;
        this.tactical = tactical;
    }

    public void stop() {
        reset();
        goalEntity = null;
        goalPos = null;
        b.mob.getNavigation().stop();
        if (b.mob.isSprinting()) b.mob.setSprinting(false);
        lastStatus = Status.IDLE;
    }

    private void reset() {
        if (job != null) job.cancel();
        job = null;
        steps = null;
        stepIdx = 0;
        useTactical = false;
        vanillaFails = 0;
        repathTimer = 0;
        stepFails = 0;
        noPathCount = 0;
        tacticalRetryAt = 0;
        stuckTicks = 0;
        unreachable = false;
        exec.reset();
        b.breaker.reset();
    }

    public boolean isUnreachable() {
        return unreachable;
    }

    public boolean isTactical() {
        return useTactical && steps != null;
    }

    @Nullable
    public TacticalPathfinder.MoveType currentMove() {
        return steps != null ? exec.type() : null;
    }

    @Nullable
    public TacticalPathfinder.Step currentStep() {
        return steps != null ? exec.step() : null;
    }

    public boolean isDiving() {
        TacticalPathfinder.Step s = currentStep();
        return s != null && s.type == TacticalPathfinder.MoveType.SWIM && s.pos.getY() < s.from.getY();
    }

    public Status lastStatus() {
        return lastStatus;
    }

    public Status tick() {
        Zombie mob = b.mob;
        if (goalEntity == null && goalPos == null) return lastStatus = Status.IDLE;
        if (goalEntity != null && (!goalEntity.isAlive() || goalEntity.level() != mob.level())) {
            stop();
            return lastStatus = Status.NO_PATH;
        }
        BlockPos target = goalEntity != null ? goalEntity.blockPosition() : goalPos;
        if (arrived(target)) {
            if (steps == null) {
                mob.getNavigation().stop();
                return lastStatus = Status.ARRIVED;
            }
        }
        trackStuck();
        if (!useTactical) return lastStatus = tickVanilla(target);
        return lastStatus = tickTactical(target);
    }

    private boolean arrived(BlockPos target) {
        Zombie mob = b.mob;
        switch (kind) {
            case KIND_ATTACK -> {
                double dx = mob.getX() - (goalEntity != null ? goalEntity.getX() : target.getX() + 0.5);
                double dz = mob.getZ() - (goalEntity != null ? goalEntity.getZ() : target.getZ() + 0.5);
                double dy = mob.getY() - (goalEntity != null ? goalEntity.getY() : target.getY());
                return dx * dx + dz * dz < 1.6 && Math.abs(dy) < 1.5;
            }
            case KIND_TOUCH -> {
                return mob.getEyePosition().distanceToSqr(Vec3.atCenterOf(target)) < 2.7 * 2.7
                        || touches(mob.blockPosition(), target);
            }
            default -> {
                BlockPos p = mob.blockPosition();
                return Math.abs(p.getX() - target.getX()) <= range && Math.abs(p.getZ() - target.getZ()) <= range
                        && Math.abs(mob.getY() - target.getY()) <= 1.5;
            }
        }
    }

    private static boolean touches(BlockPos feet, BlockPos t) {
        int dx = Math.abs(feet.getX() - t.getX()), dz = Math.abs(feet.getZ() - t.getZ());
        int dy = t.getY() - feet.getY();
        if (dx == 0 && dz == 0) return dy == -1 || dy == 2;
        return dx + dz == 1 && (dy == 0 || dy == 1);
    }

    private void trackStuck() {
        Vec3 p = b.mob.position();
        if (p.distanceToSqr(lastPos) < 0.0025) stuckTicks++;
        else stuckTicks = 0;
        lastPos = p;
    }

    // ------------------------------------------------------------------ normaler Weg

    private Status tickVanilla(BlockPos target) {
        Zombie mob = b.mob;
        PathNavigation nav = mob.getNavigation();
        if (--repathTimer <= 0 || nav.isDone()) {
            double dist = Math.sqrt(mob.distanceToSqr(Vec3.atCenterOf(target)));
            repathTimer = 8 + (int) Math.min(20, dist / 3) + mob.getRandom().nextInt(5);
            Path p = goalEntity != null ? nav.createPath(goalEntity, 0) : nav.createPath(target, kind == KIND_STAND ? range : 1);
            boolean ok = p != null && (p.canReach() || (endsNear(p, target) && !wallBetween(p.getEndNode())));
            // Todeszonen (viele tote Zombies / Fallen) umgehen: lieber selbst einen Weg suchen, notfalls graben
            if (ok && tactical && b.has(Skill.AVOID_KILLZONES) && b.now() >= tacticalRetryAt && crossesDanger(p)) {
                nav.stop();
                useTactical = true;
                return Status.WAITING;
            }
            if (p != null) nav.moveTo(p, speed);
            if (ok) {
                vanillaFails = 0;
                unreachable = false;
            } else {
                vanillaFails++;
                if (tactical && vanillaFails >= 2 && b.now() >= tacticalRetryAt) {
                    useTactical = true;
                    return Status.WAITING;
                }
                if (vanillaFails >= 3) {
                    unreachable = true;
                    if (!tactical) return Status.NO_PATH;
                }
            }
        }
        applySprint(!nav.isDone());
        if (tactical && stuckTicks > 40 && b.now() >= tacticalRetryAt) {
            useTactical = true;
            stuckTicks = 0;
            return Status.WAITING;
        }
        if (unreachable && !tactical) return Status.NO_PATH;
        return Status.MOVING;
    }

    /**
     * Endet der Weg zwar direkt neben dem Ziel, aber mit einer Wand dazwischen? Dann ist es nicht erreichbar
     * (sonst stuende der Zombie ewig draussen vor der Mauer, statt sich durchzugraben oder zu sprengen).
     */
    private boolean wallBetween(@Nullable Node end) {
        if (end == null || kind != KIND_ATTACK || goalEntity == null) return false;
        Vec3 from = new Vec3(end.x + 0.5, end.y + 1.5, end.z + 0.5);
        Vec3 to = goalEntity.getEyePosition();
        HitResult hit = b.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, b.mob));
        return hit.getType() == HitResult.Type.BLOCK;
    }

    private boolean crossesDanger(Path p) {
        int end = p.getNodeCount() - 3;
        for (int i = p.getNextNodeIndex(); i < end; i++) {
            Node n = p.getNode(i);
            if (DangerMemory.cost(b.level, n.x, n.y, n.z) > 0) return true;
        }
        return false;
    }

    private boolean endsNear(Path p, BlockPos target) {
        Node end = p.getEndNode();
        if (end == null) return false;
        int r = kind == KIND_STAND ? Math.max(1, range) : 1;
        return Math.abs(end.x - target.getX()) <= r && Math.abs(end.z - target.getZ()) <= r && Math.abs(end.y - target.getY()) <= 1;
    }

    private void applySprint(boolean moving) {
        Zombie mob = b.mob;
        boolean want = moving && speed > 1.05 && b.has(Skill.SPRINT) && !mob.isInWater() && !mob.isUsingItem();
        if (mob.isSprinting() != want) mob.setSprinting(want);
    }

    // ------------------------------------------------------------------ taktischer Weg

    private Status tickTactical(BlockPos target) {
        Zombie mob = b.mob;
        long now = b.now();
        if (steps == null) {
            if (job == null) {
                job = PathScheduler.submit(buildFinder(target), now);
                plannedGoal = target;
            }
            if (!job.isDone()) {
                applySprint(!mob.getNavigation().isDone());
                return Status.WAITING;
            }
            TacticalPathfinder.Result r = job.result();
            job = null;
            if (r == null || r.steps.isEmpty()) {
                noPathCount++;
                unreachable = true;
                tacticalRetryAt = now + 40 + 20L * Math.min(6, noPathCount);
                useTactical = false;
                vanillaFails = 0;
                repathTimer = 0;
                return Status.NO_PATH;
            }
            unreachable = !r.complete && r.steps.size() < 2;
            if (r.complete) noPathCount = 0;
            steps = r.steps;
            stepIdx = 0;
            exec.begin(steps.get(0));
            mob.getNavigation().stop();
        }
        boolean goalMoved = goalEntity != null && plannedGoal != null && plannedGoal.distManhattan(target) > 4;
        if (mob.isSprinting() && exec.type() != TacticalPathfinder.MoveType.WALK && exec.type() != TacticalPathfinder.MoveType.PARKOUR) {
            mob.setSprinting(false);
        }
        int r = exec.tick(speed);
        if (r > 0) {
            stepFails = 0;
            stepIdx++;
            if (stepIdx >= steps.size() || (goalMoved && exec.canInterrupt())) {
                steps = null;
                exec.reset();
                useTactical = false;
                vanillaFails = 1;
                repathTimer = 0;
                return Status.MOVING;
            }
            exec.begin(steps.get(stepIdx));
        } else if (r < 0) {
            stepFails++;
            steps = null;
            exec.reset();
            b.breaker.reset();
            if (stepFails > 3) {
                tacticalRetryAt = now + 60;
                stepFails = 0;
                useTactical = false;
                vanillaFails = 0;
                repathTimer = 0;
            }
        }
        return Status.MOVING;
    }

    private TacticalPathfinder buildFinder(BlockPos target) {
        TacticalPathfinder.Caps caps = b.pathCaps();
        TacticalPathfinder.Goal goal = switch (kind) {
            case KIND_ATTACK -> TacticalPathfinder.attackGoal(target, b.level() >= 6 ? 2 : 1);
            case KIND_TOUCH -> TacticalPathfinder.touchGoal(target);
            default -> TacticalPathfinder.standGoal(target, range);
        };
        Zombie mob = b.mob;
        BlockPos start = mob.blockPosition();
        if (!BlockInfo.passable(b.level.getBlockState(start)) && (BlockInfo.flags(b.level.getBlockState(start)) & BlockInfo.OPENABLE) == 0) {
            start = start.above();
        }
        int maxNodes = (int) (Config.PATH_MAX_NODES.get() * Math.min(1.0, 0.45 + b.level() * 0.08));
        return new TacticalPathfinder(b.level, start, goal, caps, Math.max(800, maxNodes));
    }
}
