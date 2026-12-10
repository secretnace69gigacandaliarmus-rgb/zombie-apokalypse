package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.ai.path.BlockInfo;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * TNT an die Wand zwischen Zombie und Ziel legen, anzuenden, in Deckung gehen, danach stuermen.
 */
public final class BreachTask extends Task {
    private final LivingEntity target;
    private BlockPos spot;
    private int phase;
    private int timer;
    private PrimedTnt primed;
    private int awayX;
    private int awayZ;

    public BreachTask(ZombieBrain b, LivingEntity target) {
        super(b);
        this.target = target;
    }

    @Override
    public Kind kind() {
        return Kind.HUNT;
    }

    /** Lohnt sich Sprengen? Es muss eine sprengbare Wand zwischen uns und dem Ziel sein. */
    public static boolean worthIt(ZombieBrain b, LivingEntity t) {
        if (!Config.TNT.get() || !b.canGrief()) return false;
        if (b.mob.distanceToSqr(t) > 28 * 28) return false;
        BlockHitResult hit = b.level.clip(new ClipContext(b.mob.getEyePosition(), t.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, b.mob));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        BlockState s = b.level.getBlockState(hit.getBlockPos());
        return s.getBlock().getExplosionResistance() < 100 && !BlockInfo.isProof(s);
    }

    @Override
    public void start() {
        b.setIntent(Intent.BREACH);
        BlockHitResult hit = b.level.clip(new ClipContext(b.mob.getEyePosition(), target.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, b.mob));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos s = hit.getBlockPos().relative(hit.getDirection());
        awayX = hit.getDirection().getStepX();
        awayZ = hit.getDirection().getStepZ();
        if (awayX == 0 && awayZ == 0) awayX = 1;
        for (int i = 0; i < 3 && BlockInfo.passable(b.level.getBlockState(s.below())); i++) s = s.below();
        if (b.level.getBlockState(s).canBeReplaced()) spot = s.immutable();
    }

    @Override
    protected Status tick() {
        Zombie mob = b.mob;
        if (spot == null || ticks > 900) return Status.FAILED;
        b.setIntent(Intent.BREACH);
        switch (phase) {
            case 0 -> {
                if (mob.position().distanceTo(Vec3.atCenterOf(spot)) < 2.6) {
                    // Nicht selbst auf dem Platz fuer das TNT stehen: einen Schritt zurueck
                    if (mob.getBoundingBox().inflate(0.05).intersects(new AABB(spot))) {
                        Vec3 back = mob.position().subtract(Vec3.atBottomCenterOf(spot));
                        back = new Vec3(back.x, 0, back.z);
                        if (back.lengthSqr() < 0.01) back = new Vec3(awayX, 0, awayZ);
                        Vec3 dest = Vec3.atBottomCenterOf(spot).add(back.normalize().scale(1.6));
                        mob.getMoveControl().setWantedPosition(dest.x, mob.getY(), dest.z, 0.8);
                        return Status.RUNNING;
                    }
                    b.nav.stop();
                    phase = 1;
                } else {
                    b.nav.moveTo(spot, 1, b.walkSpeed(), true, Navigator.KIND_STAND);
                    Navigator.Status st = b.nav.tick();
                    if (st == Navigator.Status.NO_PATH && ticks > 200) return Status.FAILED;
                }
            }
            case 1 -> {
                if (!b.inv.has(Items.TNT)) return Status.FAILED;
                if (!b.level.getBlockState(spot).canBeReplaced()) return Status.FAILED;
                mob.getLookControl().setLookAt(spot.getX() + 0.5, spot.getY() + 0.5, spot.getZ() + 0.5);
                if (!b.placeBlock(spot, Blocks.TNT.defaultBlockState())) return Status.FAILED;
                b.inv.remove(Items.TNT, 1);
                timer = 12;
                phase = 2;
            }
            case 2 -> {
                mob.getLookControl().setLookAt(spot.getX() + 0.5, spot.getY() + 0.5, spot.getZ() + 0.5);
                if (--timer > 0) return Status.RUNNING;
                if (!b.level.getBlockState(spot).is(Blocks.TNT)) return Status.FAILED;
                b.level.removeBlock(spot, false);
                PrimedTnt tnt = new PrimedTnt(b.level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, mob);
                tnt.setFuse(50);
                b.level.addFreshEntity(tnt);
                primed = tnt;
                b.statTnt++;
                b.level.playSound(null, spot, SoundEvents.FLINTANDSTEEL_USE, SoundSource.HOSTILE, 1f, 1f);
                b.level.playSound(null, spot, SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 1f, 1f);
                mob.swing(InteractionHand.MAIN_HAND);
                ItemStack fs = b.inv.find(s -> s.is(Items.FLINT_AND_STEEL));
                if (!fs.isEmpty()) fs.hurtAndBreak(1, mob, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
                // Kameraden warnen
                Vec3 c = Vec3.atCenterOf(spot);
                for (ZombieBrain o : SmartZombies.brainsIn(b.level, mob.getBoundingBox().inflate(10))) o.flee(c, 62);
                timer = 70;
                phase = 3;
            }
            case 3 -> {
                if (--timer <= 0 || primed == null || !primed.isAlive()) return Status.SUCCESS;
                Vec3 away = mob.position().subtract(Vec3.atCenterOf(spot));
                away = new Vec3(away.x, 0, away.z);
                if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
                Vec3 dest = mob.position().add(away.normalize().scale(6));
                if (mob.position().distanceTo(Vec3.atCenterOf(spot)) < 8) {
                    mob.getNavigation().moveTo(dest.x, dest.y, dest.z, b.chaseSpeed());
                }
            }
            default -> {
                return Status.FAILED;
            }
        }
        return Status.RUNNING;
    }
}
