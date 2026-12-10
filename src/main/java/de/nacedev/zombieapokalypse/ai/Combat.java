package de.nacedev.zombieapokalypse.ai;

import de.nacedev.zombieapokalypse.world.Adapt;
import de.nacedev.zombieapokalypse.world.Learning;
import de.nacedev.zombieapokalypse.world.NoiseTracker;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Kaempfen wie ein Spieler: Angriffs-Abklingzeit je nach Waffe, Sprung-Krits, Sprint-Rueckstoss,
 * Schild hochnehmen, Pfeilen ausweichen, Bogen schiessen, Enderperlen werfen.
 */
public final class Combat {
    private static final UUID CRIT_ID = UUID.fromString("6f2b4c1e-3d7a-4b8e-9c1f-2a5d6e7f8a90");
    private static final AttributeModifier CRIT = new AttributeModifier(CRIT_ID, "zombieapokalypse_crit", 0.5, AttributeModifier.Operation.MULTIPLY_TOTAL);

    private final ZombieBrain b;
    private int attackCooldown;
    private int shieldTicks;
    private int bowDraw;
    private int bowCooldown;
    private int pearlCooldown = 100;
    private int wTap;
    private int dodgeTicks;
    private int dodgeSide = 1;
    private boolean usingBow;
    private int strafeTimer;
    private int strafeSide = 1;
    private boolean breakingShield;

    public Combat(ZombieBrain b) {
        this.b = b;
    }

    public void tickCooldowns() {
        if (attackCooldown > 0) attackCooldown--;
        if (bowCooldown > 0) bowCooldown--;
        if (pearlCooldown > 0) pearlCooldown--;
        if (wTap > 0) wTap--;
        if (dodgeTicks > 0) dodgeTicks--;
    }

    public boolean isUsingBow() {
        return usingBow;
    }

    /** Holt gerade die Axt raus, um deinen Schild auszuschalten? */
    public boolean isBreakingShield() {
        return breakingShield;
    }

    /** Jeden Tick waehrend der Jagd: Schild, Angriff, Sprung-Krit. */
    public void update(LivingEntity t, double dist, boolean see) {
        Zombie mob = b.mob;
        if (see && dist < 16) mob.getLookControl().setLookAt(t, 30f, 30f);
        if (usingBow && dist < 4) stopBow();
        handleShield(t, dist);
        if (attackCooldown <= 0 && see && inReach(t)) attack(t);
        if (b.has(Skill.CRITS) && mob.onGround() && see && attackCooldown <= 5 && dist > 1.8 && dist < 3.4
                && !mob.isInWater() && Math.abs(t.getY() - mob.getY()) < 1.0 && !mob.isUsingItem()) {
            mob.getJumpControl().jump();
        }
    }

    /** Auf kurze Distanz direkt auf das Ziel zu (ohne Wegsuche), wie ein Spieler. */
    public boolean directApproach(LivingEntity t, double dist, boolean see, @Nullable Vec3 offset) {
        Zombie mob = b.mob;
        if (!see || dist > 3.6 || Math.abs(t.getY() - mob.getY()) > (b.isClinging() ? 2.2 : 1.2) || mob.isInWater()) return false;
        mob.getNavigation().stop();
        double speed = b.chaseSpeed() * (mob.isUsingItem() ? 0.55 : 1.0);
        Vec3 goal = offset != null && dist > 2.2 ? offset : t.position();
        Vec3 strafe = strafeGoal(t, dist);
        if (strafe != null) {
            goal = strafe;
            speed *= 0.9;
        }
        mob.getMoveControl().setWantedPosition(goal.x, goal.y, goal.z, speed);
        if (b.isClinging()) {
            // Ueber die Kante ziehen (z.B. auf die Saeule des Spielers)
            Vec3 d = goal.subtract(mob.position());
            Vec3 h = new Vec3(d.x, 0, d.z);
            if (h.lengthSqr() > 1e-4) h = h.normalize().scale(0.12);
            Vec3 dm = mob.getDeltaMovement();
            mob.setDeltaMovement(h.x, Math.max(dm.y, 0.08), h.z);
            b.clingFor(6);
        }
        boolean sprint = b.has(Skill.SPRINT) && wTap == 0 && dist > 1.5 && !mob.isUsingItem() && strafe == null;
        if (mob.isSprinting() != sprint) mob.setSprinting(sprint);
        return true;
    }

    /**
     * PvP-Ausweichen: Waehrend die Waffe noch nicht wieder bereit ist, seitlich um den Spieler kreisen
     * (schwerer zu treffen), kurz vor dem naechsten Schlag wieder reinspringen.
     */
    @Nullable
    private Vec3 strafeGoal(LivingEntity t, double dist) {
        Zombie mob = b.mob;
        if (!b.has(Skill.STRAFE) || !(t instanceof Player) || dist > 2.9 || attackCooldown <= 4) return null;
        if (!mob.onGround() || b.isClinging() || mob.isUsingItem() || Math.abs(t.getY() - mob.getY()) > 0.6) return null;
        if (--strafeTimer <= 0 || mob.horizontalCollision) {
            strafeSide = -strafeSide;
            strafeTimer = 14 + mob.getRandom().nextInt(18);
        }
        Vec3 rel = mob.position().subtract(t.position());
        rel = new Vec3(rel.x, 0, rel.z);
        if (rel.lengthSqr() < 1.0e-3) rel = new Vec3(1, 0, 0);
        double ang = Math.atan2(rel.z, rel.x) + strafeSide * 0.75;
        double r = 2.1;
        Vec3 goal = t.position().add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
        // Nicht in Abgruende oder Lava ausweichen
        net.minecraft.core.BlockPos feet = net.minecraft.core.BlockPos.containing(goal.x, mob.getY() + 0.1, goal.z);
        net.minecraft.world.level.block.state.BlockState below = b.level.getBlockState(feet.below());
        if (!de.nacedev.zombieapokalypse.ai.path.BlockInfo.isFloor(below)) return null;
        if (!de.nacedev.zombieapokalypse.ai.path.BlockInfo.passable(b.level.getBlockState(feet))) return null;
        return new Vec3(goal.x, mob.getY(), goal.z);
    }

    public boolean inReach(LivingEntity t) {
        double w = b.mob.getBbWidth() * 2.0;
        double reach = w * w + t.getBbWidth() + (b.level() >= 8 ? 1.4 : (b.level() >= 5 ? 0.8 : 0.3));
        if (b.mob.distanceToSqr(t.getX(), t.getY(), t.getZ()) <= reach) return true;
        // Ab Stufe 6: Reichweite wie ein Spieler, gemessen von den Augen (z.B. nach unten in ein Loch schlagen)
        if (b.level() < 6) return false;
        Vec3 eye = b.mob.getEyePosition();
        net.minecraft.world.phys.AABB box = t.getBoundingBox();
        double cx = Mth.clamp(eye.x, box.minX, box.maxX);
        double cy = Mth.clamp(eye.y, box.minY, box.maxY);
        double cz = Mth.clamp(eye.z, box.minZ, box.maxZ);
        return eye.distanceToSqr(cx, cy, cz) <= 2.0 * 2.0;
    }

    private void attack(LivingEntity t) {
        Zombie mob = b.mob;
        if (mob.isUsingItem()) mob.stopUsingItem();
        if (usingBow) stopBow();
        // Spieler blockt mit dem Schild? Axt raus - die schaltet den Schild 5 Sekunden lang aus
        boolean blocking = t instanceof Player bp && bp.isBlocking();
        breakingShield = blocking && b.has(Skill.SHIELD_BREAKER) && Gear.hasAxe(b);
        if (breakingShield) Gear.hold(b, s -> s.getItem() instanceof AxeItem);
        else Gear.holdWeapon(b);
        boolean crit = b.has(Skill.CRITS) && !mob.onGround() && mob.getDeltaMovement().y < -0.02 && !mob.isInWater();
        AttributeInstance atk = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (crit && atk != null && !atk.hasModifier(CRIT)) atk.addTransientModifier(CRIT);
        mob.swing(InteractionHand.MAIN_HAND);
        boolean hit;
        try {
            hit = mob.doHurtTarget(t);
        } finally {
            if (atk != null && atk.hasModifier(CRIT)) atk.removeModifier(CRIT_ID);
        }
        if (blocking && t instanceof ServerPlayer sp) {
            Learning.shieldBlocked(sp);
            if (breakingShield && sp.getCooldowns().isOnCooldown(Items.SHIELD)) b.statShieldsBroken++;
        }
        if (hit) {
            ServerLevel level = b.level;
            if (crit) {
                level.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY(0.6), t.getZ(), 12, 0.3, 0.4, 0.3, 0.25);
                level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1.0f, 0.8f);
            }
            if (mob.isSprinting()) {
                float yaw = mob.getYRot() * Mth.DEG_TO_RAD;
                t.knockback(0.5, Mth.sin(yaw), -Mth.cos(yaw));
                mob.setSprinting(false);
                wTap = 6;
            }
        }
        attackCooldown = cooldownTicks();
    }

    private int cooldownTicks() {
        ItemStack w = b.mob.getMainHandItem();
        int cd = Gear.isWeapon(w) ? (int) Math.round(20.0 / Gear.attackSpeed(w)) : 20;
        cd = Mth.clamp(cd, 10, 25);
        if (b.level() >= 7) cd -= 1;
        return cd;
    }

    // ------------------------------------------------------------------ Schild & Ausweichen

    private void handleShield(LivingEntity t, double dist) {
        Zombie mob = b.mob;
        if (usingBow) return;
        if (!(mob.getOffhandItem().getItem() instanceof ShieldItem) || !b.has(Skill.SHIELD)) return;
        boolean threat = false;
        if (t instanceof Player p) {
            if (p.isUsingItem() && p.getUseItem().getItem() instanceof ProjectileWeaponItem && lookingAt(p, mob, 0.92)) {
                threat = true;
            } else if (dist < 4.2 && attackCooldown > 3 && p.getAttackStrengthScale(0.5f) > 0.85f && lookingAt(p, mob, 0.8)) {
                threat = true;
            }
        }
        if (!threat && b.now() % 2 == 0) threat = incomingArrow();
        if (threat) {
            shieldTicks = 12;
            if (!mob.isUsingItem()) mob.startUsingItem(InteractionHand.OFF_HAND);
        } else if (shieldTicks > 0) {
            shieldTicks--;
        } else if (mob.isUsingItem() && mob.getUsedItemHand() == InteractionHand.OFF_HAND) {
            mob.stopUsingItem();
        }
    }

    public void onProjectileHit() {
        if (b.mob.getOffhandItem().getItem() instanceof ShieldItem && b.has(Skill.SHIELD)) {
            shieldTicks = 25;
            if (!b.mob.isUsingItem()) b.mob.startUsingItem(InteractionHand.OFF_HAND);
        } else {
            dodgeTicks = 0;
        }
    }

    private boolean incomingArrow() {
        Zombie mob = b.mob;
        for (AbstractArrow a : b.level.getEntitiesOfClass(AbstractArrow.class, mob.getBoundingBox().inflate(10),
                a -> !(a.getOwner() instanceof Zombie) && a.getDeltaMovement().lengthSqr() > 0.3)) {
            Vec3 v = a.getDeltaMovement().normalize();
            Vec3 to = mob.position().add(0, 1, 0).subtract(a.position()).normalize();
            if (v.dot(to) > 0.85) return true;
        }
        return false;
    }

    public static boolean lookingAt(LivingEntity viewer, Entity target, double thr) {
        Vec3 view = viewer.getViewVector(1.0f).normalize();
        Vec3 to = target.getEyePosition().subtract(viewer.getEyePosition()).normalize();
        return view.dot(to) > thr;
    }

    /** Zickzack-Ziel, wenn ein Spieler mit dem Bogen auf uns zielt und wir keinen Schild haben. */
    @Nullable
    public Vec3 dodgeTarget(LivingEntity t, double dist) {
        Zombie mob = b.mob;
        if (!(t instanceof Player p) || dist < 5 || dist > 30) return null;
        if (!(p.isUsingItem() && p.getUseItem().getItem() instanceof ProjectileWeaponItem)) return null;
        if (mob.getOffhandItem().getItem() instanceof ShieldItem && b.has(Skill.SHIELD)) return null;
        if (b.level() < 4 && b.adapt(Adapt.RANGED) < 0.3) return null;
        if (dodgeTicks <= 0) {
            dodgeTicks = 7 + mob.getRandom().nextInt(7);
            dodgeSide = -dodgeSide;
        }
        Vec3 toT = t.position().subtract(mob.position());
        toT = new Vec3(toT.x, 0, toT.z).normalize();
        Vec3 perp = new Vec3(-toT.z, 0, toT.x).scale(dodgeSide * 2.5);
        return mob.position().add(toT.scale(2.0)).add(perp);
    }

    // ------------------------------------------------------------------ Fernkampf

    /** Bogen oder Enderperle. true = Fernkampf hat diesen Tick uebernommen. */
    public boolean ranged(LivingEntity t, double dist, boolean see, boolean unreachable) {
        if (tryPearl(t, dist, see, unreachable)) return true;
        return tryBow(t, dist, see, unreachable);
    }

    private boolean tryBow(LivingEntity t, double dist, boolean see, boolean unreachable) {
        Zombie mob = b.mob;
        boolean hasBow = mob.getMainHandItem().getItem() instanceof BowItem || b.inv.indexOf(s -> s.getItem() instanceof BowItem) >= 0;
        boolean high = t.getY() > mob.getY() + 4;
        boolean want = b.has(Skill.BOWS) && hasBow && b.inv.has(Items.ARROW) && see && dist > 5 && dist < 30
                && (unreachable || high || (b.role == Role.HUNTER && dist > 9) || b.adapt(Adapt.HEIGHT) > 0.5);
        if (!want) {
            if (usingBow) stopBow();
            return false;
        }
        if (!usingBow) {
            if (!Gear.hold(b, s -> s.getItem() instanceof BowItem)) return false;
            usingBow = true;
            bowDraw = 0;
        }
        mob.getNavigation().stop();
        mob.setSprinting(false);
        mob.getLookControl().setLookAt(t, 30f, 30f);
        mob.lookAt(t, 30f, 30f);
        if (bowCooldown > 0) return true;
        if (!mob.isUsingItem()) mob.startUsingItem(InteractionHand.MAIN_HAND);
        if (++bowDraw >= 20) {
            shootArrow(t);
            mob.stopUsingItem();
            bowDraw = 0;
            bowCooldown = Math.max(10, 30 - b.level() * 2);
        }
        return true;
    }

    private void stopBow() {
        usingBow = false;
        bowDraw = 0;
        if (b.mob.isUsingItem()) b.mob.stopUsingItem();
        Gear.holdWeapon(b);
    }

    private void shootArrow(LivingEntity t) {
        Zombie mob = b.mob;
        Arrow arrow = new Arrow(b.level, mob);
        double dx = t.getX() - mob.getX();
        double dy = t.getY(0.3333) - arrow.getY();
        double dz = t.getZ() - mob.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + h * 0.2, dz, 1.6f, Math.max(1.0f, 10f - b.level()));
        arrow.setBaseDamage(2.0 + b.level() * 0.15);
        arrow.pickup = AbstractArrow.Pickup.ALLOWED;
        b.level.addFreshEntity(arrow);
        mob.playSound(SoundEvents.ARROW_SHOOT, 1.0f, 1.0f / (mob.getRandom().nextFloat() * 0.4f + 0.8f));
        b.inv.remove(Items.ARROW, 1);
        ItemStack bow = mob.getMainHandItem();
        if (bow.isDamageableItem()) bow.hurtAndBreak(1, mob, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
    }

    private boolean tryPearl(LivingEntity t, double dist, boolean see, boolean unreachable) {
        Zombie mob = b.mob;
        if (!b.has(Skill.PEARLS) || pearlCooldown > 0 || !see || !b.inv.has(Items.ENDER_PEARL)) return false;
        boolean fleeing = false;
        if (t instanceof Player p && p.isSprinting()) {
            Vec3 v = NoiseTracker.velocity(p.getUUID(), b.now());
            Vec3 away = p.position().subtract(mob.position()).normalize();
            fleeing = v.horizontalDistance() > 0.15 && v.normalize().dot(away) > 0.5;
        }
        if (!(dist > 9 && dist < 40 && (unreachable || (fleeing && b.adapt(Adapt.FLEE) > 0.25) || dist > 24))) return false;
        ThrownEnderpearl pearl = new ThrownEnderpearl(b.level, mob);
        pearl.setItem(new ItemStack(Items.ENDER_PEARL));
        Vec3 aim = t.position().add(mob.position().subtract(t.position()).normalize().scale(1.5));
        double dx = aim.x - mob.getX();
        double dz = aim.z - mob.getZ();
        double dy = aim.y + 0.5 - pearl.getY();
        double h = Math.sqrt(dx * dx + dz * dz);
        pearl.shoot(dx, dy + h * (0.1 + h * 0.004), dz, 1.5f, 0.6f);
        b.level.addFreshEntity(pearl);
        mob.swing(InteractionHand.MAIN_HAND);
        b.level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.ENDER_PEARL_THROW, SoundSource.HOSTILE, 0.6f, 0.5f);
        b.inv.remove(Items.ENDER_PEARL, 1);
        pearlCooldown = Math.max(80, 220 - b.level() * 10);
        return true;
    }
}
