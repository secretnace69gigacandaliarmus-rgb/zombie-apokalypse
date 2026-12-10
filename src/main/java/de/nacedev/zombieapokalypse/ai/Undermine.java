package de.nacedev.zombieapokalypse.ai;

import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.ai.path.BlockInfo;
import de.nacedev.zombieapokalypse.ai.path.BreakCalc;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Turm einreissen: Steht das Ziel oben auf einer schmalen Saeule, schlaegt der Zombie ihm
 * den Block unter den Fuessen weg, statt muehsam hinterherzuklettern.
 */
public final class Undermine {
    private static final double REACH = 4.4;

    private final ZombieBrain b;
    private BlockPos working;
    private boolean breaking;
    private int cooldown;
    private int recheck;

    public Undermine(ZombieBrain b) {
        this.b = b;
    }

    /** Schlaegt gerade auf einen Block ein? */
    public boolean isBusy() {
        return working != null && breaking;
    }

    public void stop() {
        if (breaking) b.breaker.reset();
        working = null;
        breaking = false;
    }

    /** true = hat diesen Tick uebernommen. */
    public boolean tick(LivingEntity t) {
        if (cooldown > 0) {
            cooldown--;
            if (working == null) return false;
        }
        Zombie mob = b.mob;
        if (!b.has(Skill.UNDERMINE) || !b.has(Skill.DIG) || !b.canGrief()) {
            stop();
            return false;
        }
        double dy = t.getY() - mob.getY();
        double dx = t.getX() - mob.getX(), dz = t.getZ() - mob.getZ();
        double hd = Math.sqrt(dx * dx + dz * dz);
        if (dy < 1.6 || hd > 7.0) {
            stop();
            return false;
        }
        // Nur anfangen, wenn wir fest stehen (nicht mitten im Klettern/Saeulenbau)
        if (working == null && !mob.onGround() && !mob.isInWater()) return false;

        if (working == null || --recheck <= 0 || !stillSupports(working, t)) {
            BlockPos s = findSupport(t);
            recheck = 10;
            if (s == null) {
                stop();
                cooldown = 40;
                return false;
            }
            if (!s.equals(working)) {
                if (breaking) b.breaker.reset();
                breaking = false;
                working = s;
            }
        }

        if (!b.breaker.inReach(working, REACH)) {
            if (breaking) {
                b.breaker.reset();
                breaking = false;
            }
            BlockPos stand = standSpot(working);
            if (stand == null) {
                stop();
                cooldown = 60;
                return false;
            }
            b.nav.moveTo(stand, 0, b.chaseSpeed(), false, Navigator.KIND_STAND);
            Navigator.Status st = b.nav.tick();
            if (st == Navigator.Status.NO_PATH) {
                stop();
                cooldown = 80;
                return false;
            }
            b.setIntent(Intent.UNDERMINE);
            return true;
        }

        if (!breaking) {
            b.nav.stop();
            breaking = true;
        }
        Vec3 c = Vec3.atCenterOf(working);
        mob.getLookControl().setLookAt(c.x, c.y, c.z);
        if (mob.isSprinting()) mob.setSprinting(false);
        int r = b.breaker.tick(working);
        b.setIntent(Intent.UNDERMINE);
        if (r < 0) {
            stop();
            cooldown = 100;
            return false;
        }
        if (r == 1) {
            b.statUndermined++;
            working = null;
            breaking = false;
            recheck = 0;
        }
        return true;
    }

    private boolean stillSupports(BlockPos p, LivingEntity t) {
        BlockState s = b.level.getBlockState(p);
        if (s.getCollisionShape(b.level, p).isEmpty()) return false;
        AABB bb = t.getBoundingBox();
        int y = Mth.floor(bb.minY - 0.05);
        return p.getY() == y && p.getX() >= Mth.floor(bb.minX) && p.getX() <= Mth.floor(bb.maxX)
                && p.getZ() >= Mth.floor(bb.minZ) && p.getZ() <= Mth.floor(bb.maxZ);
    }

    /** Der Block, auf dem das Ziel steht - nur wenn es eine schmale Saeule ist und er schnell abgebaut ist. */
    @Nullable
    private BlockPos findSupport(LivingEntity t) {
        if (!t.onGround()) return null;
        ServerLevel level = b.level;
        AABB bb = t.getBoundingBox();
        int y = Mth.floor(bb.minY - 0.05);
        List<BlockPos> sup = new ArrayList<>(4);
        double[] xs = {bb.minX + 0.01, bb.maxX - 0.01};
        double[] zs = {bb.minZ + 0.01, bb.maxZ - 0.01};
        for (double x : xs) {
            for (double z : zs) {
                BlockPos p = new BlockPos(Mth.floor(x), y, Mth.floor(z));
                if (sup.contains(p)) continue;
                BlockState s = level.getBlockState(p);
                if (!s.getCollisionShape(level, p).isEmpty()) sup.add(p);
            }
        }
        if (sup.isEmpty() || sup.size() > 2) return null;
        List<net.minecraft.world.item.ItemStack> tools = Gear.tools(b);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        Vec3 eye = b.mob.getEyePosition();
        for (BlockPos p : sup) {
            BlockState s = level.getBlockState(p);
            if (BlockInfo.isProof(s)) return null;
            int ticks = BreakCalc.bestTicks(s, tools, b.digSpeed());
            if (ticks < 0 || ticks > 20 * 8) return null;
            if (!b.canBreak(p, s)) return null;
            double d = eye.distanceToSqr(Vec3.atCenterOf(p));
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /** Ein Platz am Boden neben der Saeule, von dem aus der Block erreichbar ist. */
    @Nullable
    private BlockPos standSpot(BlockPos support) {
        ServerLevel level = b.level;
        Zombie mob = b.mob;
        int baseY = Mth.floor(mob.getY());
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int r = 1; r <= 2; r++) {
            for (int ox = -r; ox <= r; ox++) {
                for (int oz = -r; oz <= r; oz++) {
                    if (Math.max(Math.abs(ox), Math.abs(oz)) != r) continue;
                    int x = support.getX() + ox, z = support.getZ() + oz;
                    for (int yy = baseY + 1; yy >= baseY - 3; yy--) {
                        BlockPos feet = new BlockPos(x, yy, z);
                        if (!BlockInfo.passable(level.getBlockState(feet)) || !BlockInfo.passable(level.getBlockState(feet.above()))) continue;
                        if (!BlockInfo.isFloor(level.getBlockState(feet.below()))) continue;
                        Vec3 eye = new Vec3(x + 0.5, yy + mob.getEyeHeight(), z + 0.5);
                        if (eye.distanceToSqr(Vec3.atCenterOf(support)) > (REACH - 0.2) * (REACH - 0.2)) break;
                        double d = mob.distanceToSqr(Vec3.atBottomCenterOf(feet));
                        if (d < bestD) {
                            bestD = d;
                            best = feet;
                        }
                        break;
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }
}
