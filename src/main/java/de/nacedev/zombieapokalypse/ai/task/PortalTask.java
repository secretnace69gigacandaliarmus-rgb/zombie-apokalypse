package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.economy.EconomyPlanner;
import de.nacedev.zombieapokalypse.world.PortalMemory;
import de.nacedev.zombieapokalypse.world.Squad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Dem Spieler in den Nether (oder zurueck) folgen: sein Portal benutzen, ein zerstoertes Portal
 * neu entzuenden - oder ein eigenes Portal aus Obsidian bauen und anzuenden.
 */
public final class PortalTask extends Task {
    private BlockPos portal;
    private BlockPos relight;
    private Task sub;
    private PortalBuilder build;
    private int insideTicks;
    private int searchTimer;

    public PortalTask(ZombieBrain b) {
        super(b);
    }

    @Override
    public Kind kind() {
        return Kind.PORTAL;
    }

    @Override
    public void stop() {
        if (sub != null) sub.stop();
        sub = null;
    }

    @Override
    protected Status tick() {
        ServerPlayer p = b.targetPlayerAnywhere();
        if (p == null || !p.isAlive()) return Status.FAILED;
        if (p.level() == b.level) return Status.SUCCESS;
        boolean netherPair = b.level.dimension() == Level.NETHER || p.level().dimension() == Level.NETHER;
        if (!netherPair || b.level.dimension() == Level.END || p.level().dimension() == Level.END) return Status.FAILED;
        if (ticks > 20 * 360) return Status.FAILED;
        b.setIntent(Intent.PORTAL);

        if (sub != null) {
            Status s = sub.run();
            if (s == Status.RUNNING) return Status.RUNNING;
            sub.stop();
            sub = null;
        }
        if (build != null) {
            b.setIntent(Intent.BUILD_PORTAL);
            int r = build.tick();
            if (r == 0) return Status.RUNNING;
            if (r > 0) {
                portal = build.inside;
                share();
            }
            build = null;
            if (r < 0) return Status.FAILED;
        }
        if (portal == null && relight == null && --searchTimer <= 0) {
            searchTimer = 40;
            find(p);
        }
        if (portal != null) {
            if (!b.level.getBlockState(portal).is(Blocks.NETHER_PORTAL)) {
                relight = portal;
                portal = null;
                return Status.RUNNING;
            }
            return enter();
        }
        if (relight != null) return doRelight();

        if (b.has(Skill.BUILD_PORTALS)) {
            if (b.inv.count(Items.OBSIDIAN) >= 10 && hasIgniter()) {
                build = new PortalBuilder(b);
                return Status.RUNNING;
            }
            Task s = supplies();
            if (s != null) {
                sub = s;
                sub.start();
                return Status.RUNNING;
            }
        }
        // Nichts zu machen: in der Naehe warten
        if (ticks % 100 == 1) b.nav.stop();
        return Status.RUNNING;
    }

    private void find(ServerPlayer p) {
        PortalMemory.Entry e = PortalMemory.last(p.getUUID());
        if (e != null && e.fromDim().equals(b.level.dimension()) && e.pos().distSqr(b.mob.blockPosition()) < 200 * 200) {
            BlockPos found = scanForPortal(e.pos(), 4);
            if (found != null) {
                portal = found;
                share();
                return;
            }
            if (b.level.isLoaded(e.pos()) && (PortalShape.findEmptyPortalShape(b.level, e.pos(), Direction.Axis.X).isPresent()
                    || PortalShape.findEmptyPortalShape(b.level, e.pos(), Direction.Axis.Z).isPresent())) {
                relight = e.pos();
                return;
            }
        }
        Squad sq = b.squad();
        if (sq != null && sq.portalPos != null && sq.portalDim != null && sq.portalDim.equals(b.level.dimension())
                && b.level.getBlockState(sq.portalPos).is(Blocks.NETHER_PORTAL)) {
            portal = sq.portalPos;
            return;
        }
        Optional<BlockPos> poi = b.level.getPoiManager().findClosest(h -> h.is(PoiTypes.NETHER_PORTAL), b.mob.blockPosition(), 128, PoiManager.Occupancy.ANY);
        poi.ifPresent(x -> portal = x.immutable());
        if (portal != null) share();
    }

    private void share() {
        Squad sq = b.squad();
        if (sq != null && portal != null) {
            sq.portalPos = portal;
            sq.portalDim = b.level.dimension();
            sq.portalTick = b.now();
        }
    }

    @Nullable
    private BlockPos scanForPortal(BlockPos c, int r) {
        if (!b.level.isLoaded(c)) return null;
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            if (b.level.getBlockState(q).is(Blocks.NETHER_PORTAL)) {
                double d = q.distSqr(c);
                if (d < bd) {
                    bd = d;
                    best = q.immutable();
                }
            }
        }
        return best;
    }

    private Status enter() {
        Zombie mob = b.mob;
        b.setIntent(Intent.PORTAL);
        if (mob.getBoundingBox().intersects(new AABB(portal))) {
            insideTicks++;
            mob.getNavigation().stop();
            mob.getMoveControl().setWantedPosition(portal.getX() + 0.5, portal.getY(), portal.getZ() + 0.5, 0.6);
            return insideTicks > 160 ? Status.FAILED : Status.RUNNING;
        }
        b.nav.moveTo(portal, 0, b.chaseSpeed(), true, Navigator.KIND_STAND);
        Navigator.Status st = b.nav.tick();
        if (st == Navigator.Status.ARRIVED) {
            mob.getMoveControl().setWantedPosition(portal.getX() + 0.5, portal.getY(), portal.getZ() + 0.5, 0.8);
        }
        return Status.RUNNING;
    }

    private boolean hasIgniter() {
        return hasIgniter(b);
    }

    public static boolean hasIgniter(ZombieBrain b) {
        return b.inv.has(Items.FLINT_AND_STEEL) || b.inv.has(Items.FIRE_CHARGE);
    }

    private static void useIgniter(ZombieBrain b) {
        ItemStack fs = b.inv.find(s -> s.is(Items.FLINT_AND_STEEL));
        if (!fs.isEmpty()) {
            fs.hurtAndBreak(1, b.mob, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
            b.level.playSound(null, b.mob.blockPosition(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.HOSTILE, 1f, 1f);
        } else {
            b.inv.remove(Items.FIRE_CHARGE, 1);
            b.level.playSound(null, b.mob.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 1f, 1f);
        }
        b.mob.swing(InteractionHand.MAIN_HAND);
    }

    /** Entzuendet einen Obsidian-Rahmen. */
    public static boolean ignite(ZombieBrain b, BlockPos inside) {
        if (!b.canGrief() || !hasIgniter(b)) return false;
        BlockState here = b.level.getBlockState(inside);
        if (!here.isAir() && !here.canBeReplaced()) return false;
        useIgniter(b);
        b.level.setBlock(inside, BaseFireBlock.getState(b.level, inside), 11);
        if (!b.level.getBlockState(inside).is(Blocks.NETHER_PORTAL)) {
            Optional<PortalShape> shape = PortalShape.findEmptyPortalShape(b.level, inside, Direction.Axis.X);
            shape.ifPresent(PortalShape::createPortalBlocks);
        }
        return b.level.getBlockState(inside).is(Blocks.NETHER_PORTAL);
    }

    private Status doRelight() {
        if (!hasIgniter()) {
            if (sub == null) {
                Task s = EconomyPlanner.taskFor(b, Items.FLINT_AND_STEEL, 1);
                if (s == null) {
                    relight = null;
                    return Status.RUNNING;
                }
                sub = s;
                sub.start();
            }
            return Status.RUNNING;
        }
        if (b.mob.getEyePosition().distanceTo(Vec3.atCenterOf(relight)) > 3.5) {
            b.nav.moveTo(relight, 1, b.walkSpeed(), true, Navigator.KIND_STAND);
            b.nav.tick();
            return Status.RUNNING;
        }
        b.nav.stop();
        b.mob.getLookControl().setLookAt(relight.getX() + 0.5, relight.getY() + 0.2, relight.getZ() + 0.5);
        if (ignite(b, relight)) {
            portal = relight;
            share();
        }
        relight = null;
        return Status.RUNNING;
    }

    @Nullable
    private Task supplies() {
        int obs = b.inv.count(Items.OBSIDIAN);
        if (obs < 10) {
            Task t = EconomyPlanner.taskFor(b, Items.OBSIDIAN, 10 - obs);
            if (t != null) return t;
        }
        if (!hasIgniter()) return EconomyPlanner.taskFor(b, Items.FLINT_AND_STEEL, 1);
        return null;
    }

    /** Eigenes Portal: 4x5-Rahmen aus 10 Obsidian setzen und anzuenden. */
    public static final class PortalBuilder {
        private final ZombieBrain b;
        BlockPos origin;
        Direction along;
        Direction perp;
        public BlockPos inside;
        final List<BlockPos> frame = new ArrayList<>();
        int idx;
        int timer;
        int placeFails;

        public PortalBuilder(ZombieBrain b) {
            this.b = b;
            pickSite();
        }

        private void pickSite() {
            BlockPos c = b.mob.blockPosition();
            for (int r = 2; r <= 7 && origin == null; r++) {
                for (int dx = -r; dx <= r && origin == null; dx++) {
                    for (int dz = -r; dz <= r && origin == null; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                        for (Direction dir : new Direction[]{Direction.EAST, Direction.SOUTH}) {
                            BlockPos o = ground(c.offset(dx, 0, dz));
                            if (o != null && fits(o, dir)) {
                                origin = o;
                                along = dir;
                                perp = dir.getClockWise();
                                break;
                            }
                        }
                    }
                }
            }
            if (origin == null) return;
            frame.add(origin.relative(along, 1));
            frame.add(origin.relative(along, 2));
            for (int y = 1; y <= 3; y++) frame.add(origin.above(y));
            for (int y = 1; y <= 3; y++) frame.add(origin.relative(along, 3).above(y));
            frame.add(origin.relative(along, 1).above(4));
            frame.add(origin.relative(along, 2).above(4));
            inside = origin.relative(along, 1).above(1);
        }

        @Nullable
        private BlockPos ground(BlockPos p) {
            for (int dy = 2; dy >= -3; dy--) {
                BlockPos q = p.above(dy);
                BlockPos below = q.below();
                if (b.level.getBlockState(q).canBeReplaced() && b.level.getBlockState(below).isFaceSturdy(b.level, below, Direction.UP)) return q;
            }
            return null;
        }

        private boolean fits(BlockPos o, Direction dir) {
            AABB self = b.mob.getBoundingBox();
            for (int i = 0; i < 4; i++) {
                for (int y = 0; y < 5; y++) {
                    BlockPos q = o.relative(dir, i).above(y);
                    if (!b.level.getBlockState(q).canBeReplaced() || !b.level.getFluidState(q).isEmpty()) return false;
                    if (self.intersects(new AABB(q))) return false;
                }
            }
            return true;
        }

        /** 1 fertig, 0 laeuft, -1 gescheitert. */
        public int tick() {
            if (origin == null) return -1;
            Zombie mob = b.mob;
            if (idx < frame.size()) {
                BlockPos p = frame.get(idx);
                if (!b.level.getBlockState(p).is(Blocks.OBSIDIAN)) {
                    if (mob.getEyePosition().distanceTo(Vec3.atCenterOf(p)) > 4.2) {
                        BlockPos stand = origin.relative(along, 1).relative(perp, 2);
                        b.nav.moveTo(stand, 1, b.walkSpeed(), true, Navigator.KIND_STAND);
                        b.nav.tick();
                        return ++timer > 400 ? -1 : 0;
                    }
                    b.nav.stop();
                    mob.getLookControl().setLookAt(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
                    if (++timer % 6 != 0) return 0;
                    if (!b.inv.has(Items.OBSIDIAN)) return -1;
                    if (!b.placeBlock(p, Blocks.OBSIDIAN.defaultBlockState())) {
                        // Vielleicht steht gerade jemand im Weg - kurz warten
                        return ++placeFails > 25 ? -1 : 0;
                    }
                    b.inv.remove(Items.OBSIDIAN, 1);
                    b.setIntent(Intent.BUILD_PORTAL);
                }
                idx++;
                return 0;
            }
            if (!hasIgniter(b)) return -1;
            mob.getLookControl().setLookAt(inside.getX() + 0.5, inside.getY() + 0.2, inside.getZ() + 0.5);
            boolean ok = ignite(b, inside);
            if (ok) b.statPortals++;
            return ok ? 1 : -1;
        }
    }
}
