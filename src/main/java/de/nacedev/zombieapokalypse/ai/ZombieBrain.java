package de.nacedev.zombieapokalypse.ai;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ModTags;
import de.nacedev.zombieapokalypse.ZombieApokalypse;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.ai.path.BlockInfo;
import de.nacedev.zombieapokalypse.ai.path.TacticalPathfinder;
import de.nacedev.zombieapokalypse.ai.task.DeliverTask;
import de.nacedev.zombieapokalypse.ai.task.GatherBlocksTask;
import de.nacedev.zombieapokalypse.ai.task.GatherTask;
import de.nacedev.zombieapokalypse.ai.task.HuntTask;
import de.nacedev.zombieapokalypse.ai.task.InvestigateTask;
import de.nacedev.zombieapokalypse.ai.task.PortalTask;
import de.nacedev.zombieapokalypse.ai.task.RaidTask;
import de.nacedev.zombieapokalypse.ai.task.RetreatTask;
import de.nacedev.zombieapokalypse.ai.task.ScavengeTask;
import de.nacedev.zombieapokalypse.ai.task.Task;
import de.nacedev.zombieapokalypse.ai.task.WanderTask;
import de.nacedev.zombieapokalypse.economy.EconomyPlanner;
import de.nacedev.zombieapokalypse.economy.ZombieInventory;
import de.nacedev.zombieapokalypse.world.Adapt;
import de.nacedev.zombieapokalypse.world.ApocalypseData;
import de.nacedev.zombieapokalypse.world.Evolution;
import de.nacedev.zombieapokalypse.world.HordeManager;
import de.nacedev.zombieapokalypse.world.Learning;
import de.nacedev.zombieapokalypse.world.NoiseTracker;
import de.nacedev.zombieapokalypse.world.OreMemory;
import de.nacedev.zombieapokalypse.world.PlayerProfile;
import de.nacedev.zombieapokalypse.world.Squad;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveThroughVillageGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RemoveBlockGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.ZombieAttackGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

/**
 * Das Gehirn eines schlauen Zombies: Wahrnehmung (Sicht, Geruch, Gehoer, Faehrten, Trupp-Funk),
 * Entscheidungen (jagen, verfolgen, Portal, untersuchen, Wirtschaft, Trupp-Logistik) und Reflexe.
 */
public final class ZombieBrain {
    /** Anzahl abgefangener KI-Fehler (fuer die automatischen Tests). */
    public static int ERRORS = 0;
    /** Anzahl aktiver Gehirne. */
    public static int ACTIVE = 0;
    /** Zeigt ueber den Koepfen, was die Zombies gerade tun. */
    public static boolean DEBUG_NAMES = false;

    private static final UUID FOLLOW_ID = UUID.fromString("3b5c2f9e-41a7-4d3b-8a2e-9f1c7d6e5a40");
    private static final UUID GUARD_KB_ID = UUID.fromString("8d1e6a2b-7c3f-4e9a-b5d4-1a2b3c4d5e60");

    public final Zombie mob;
    public ServerLevel level;
    public final ZombieInventory inv = new ZombieInventory();
    public final BlockBreaker breaker;
    public final Navigator nav;
    public final Combat combat;
    public final Undermine undermine;
    public Role role;
    public long lastAlertTick = -10000;

    // Ziel
    private UUID targetId;
    private LivingEntity targetCache;
    private BlockPos lastKnownPos;
    private long lastInfoTick = -100000;
    private long lastKnownTick = -100000;
    private ResourceKey<Level> lastKnownDim;
    private boolean targetVisible;
    private boolean resourceHunt;

    // Untersuchen
    private BlockPos investigatePos;
    private long investigateTick;

    // Aufgaben
    private Task task;
    private int thinkTimer;
    private Intent intent = Intent.IDLE;
    private final EnumMap<EconomyPlanner.Res, Long> blocked = new EnumMap<>(EconomyPlanner.Res.class);
    private int squadId = -1;
    private int retreatCooldown;
    private long portalRetryAt;
    private int portalFails;

    // Zustand
    private boolean goalsInstalled;
    private boolean broken;
    private boolean active;
    private boolean counted;
    private boolean debugNamed;
    private int fleeTicks;
    private Vec3 fleeFrom = Vec3.ZERO;
    public long lastFireHurtTick = -100000;
    private BlockPos waterPlaced;
    private int clingTicks;
    private int waterTimer;
    private long workstationTick = -1000;
    private BlockPos cachedTable;
    private BlockPos cachedFurnace;
    private final EnumMap<Adapt, Double> adaptCache = new EnumMap<>(Adapt.class);
    private long adaptTick = -1000;
    private double armorCache;
    private boolean sneakSilenced;

    // Statistik (fuer Tests und /apokalypse)
    public int statBroken;
    public int statPlaced;
    public int statClimbs;
    public int statTnt;
    public int statDelivered;
    public int statCrafted;
    public int statSmelted;
    public int statPortals;
    public int statUndermined;
    public int statButtons;
    public int statShieldsBroken;
    /** Die letzten Aufgabenwechsel (zur Fehlersuche in Tests). */
    private final java.util.ArrayDeque<String> trace = new java.util.ArrayDeque<>();

    private void trace(String s) {
        if (trace.size() >= 10) trace.pollFirst();
        trace.addLast(now() + ":" + s);
    }

    public String trace() {
        return String.join(" ", trace);
    }

    /** Nur fuer Tests: KI anhalten, damit ein Test einzelne Bausteine steuern kann. */
    public boolean testFrozen;

    // Fuer Tests
    public Boolean allowClimb;
    public Boolean allowBuild;
    public Boolean allowDig;
    public Boolean allowEconomy;
    public Integer levelOverride;

    public ZombieBrain(Zombie mob) {
        this.mob = mob;
        this.breaker = new BlockBreaker(this);
        this.nav = new Navigator(this);
        this.combat = new Combat(this);
        this.undermine = new Undermine(this);
    }

    // ================================================================== Lebenszyklus

    public void onJoin(ServerLevel level) {
        this.level = level;
        if (broken) return;
        if (!goalsInstalled) {
            if (ACTIVE >= Config.MAX_SMART_ZOMBIES.get()) return;
            installGoals();
            goalsInstalled = true;
        }
        if (!counted) {
            ACTIVE++;
            counted = true;
        }
        active = true;
        if (sneakSilenced) {
            mob.setSilent(false);
            sneakSilenced = false;
        }
        applyAttributes();
        if (debugNamed && !DEBUG_NAMES) {
            mob.setCustomName(null);
            mob.setCustomNameVisible(false);
            debugNamed = false;
        }
        // Durch ein Portal gekommen: der Faehrte in dieser Dimension folgen
        if (targetId != null && lastKnownDim != null && !lastKnownDim.equals(level.dimension())) {
            long now = level.getGameTime();
            NoiseTracker.TrailPoint tp = NoiseTracker.trailAfter(targetId, level.dimension(), lastKnownTick - 20L * 120);
            lastKnownPos = tp != null ? tp.pos() : mob.blockPosition();
            lastKnownTick = tp != null ? tp.tick() : now;
            lastInfoTick = now;
            lastKnownDim = level.dimension();
        }
    }

    public void onLeave() {
        active = false;
        if (counted) {
            ACTIVE--;
            counted = false;
        }
        try {
            breaker.reset();
            nav.stop();
        } catch (Throwable ignored) {
        }
        task = null;
    }

    public void onGoalStop() {
        trace("goalStop");
        if (task != null) {
            try {
                task.stop();
            } catch (Throwable ignored) {
            }
            task = null;
        }
        breaker.reset();
    }

    public boolean isActive() {
        return active && !broken && level != null;
    }

    private void installGoals() {
        List<Goal> rm = new ArrayList<>();
        for (WrappedGoal w : mob.goalSelector.getAvailableGoals()) {
            Goal g = w.getGoal();
            if (g instanceof MeleeAttackGoal || g instanceof MoveThroughVillageGoal || g instanceof RemoveBlockGoal) rm.add(g);
        }
        rm.forEach(mob.goalSelector::removeGoal);
        List<Goal> rmT = new ArrayList<>();
        for (WrappedGoal w : mob.targetSelector.getAvailableGoals()) rmT.add(w.getGoal());
        rmT.forEach(mob.targetSelector::removeGoal);
        mob.goalSelector.addGoal(1, new SmartBrainGoal(this));
        mob.goalSelector.addGoal(3, new OpenDoorGoal(mob, true));
        if (mob.getNavigation() instanceof GroundPathNavigation g) {
            g.setCanOpenDoors(true);
            g.setCanPassDoors(true);
        }
        mob.setCanPickUpLoot(false);
    }

    /** Wenn die KI abstuerzt: normale Zombie-KI wieder herstellen. */
    private void restoreVanillaGoals() {
        try {
            mob.goalSelector.addGoal(2, new ZombieAttackGoal(mob, 1.0, false));
            mob.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(mob, Player.class, true));
        } catch (Throwable ignored) {
        }
    }

    private void applyAttributes() {
        AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null) {
            follow.removeModifier(FOLLOW_ID);
            follow.addTransientModifier(new AttributeModifier(FOLLOW_ID, "zombieapokalypse_follow", 8 + 3 * level(), AttributeModifier.Operation.ADDITION));
        }
        AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) {
            kb.removeModifier(GUARD_KB_ID);
            if (role == Role.GUARD) kb.addTransientModifier(new AttributeModifier(GUARD_KB_ID, "zombieapokalypse_guard", 0.35, AttributeModifier.Operation.ADDITION));
        }
    }

    private void handleError(Throwable t) {
        ERRORS++;
        if (ERRORS <= 10) ZombieApokalypse.LOGGER.error("Zombie-KI-Fehler bei {} - dieser Zombie verhaelt sich ab jetzt normal", mob, t);
        broken = true;
        task = null;
        try {
            nav.stop();
            breaker.reset();
            setSneaking(false);
        } catch (Throwable ignored) {
        }
        restoreVanillaGoals();
    }

    // ================================================================== Haupt-Tick

    public void tick() {
        if (!isActive() || testFrozen) return;
        try {
            long now = level.getGameTime();
            combat.tickCooldowns();
            if (retreatCooldown > 0) retreatCooldown--;
            reflexes(now);
            if (fleeTicks > 0) {
                fleeTicks--;
                doFlee();
                return;
            }
            if (--thinkTimer <= 0) {
                thinkTimer = Math.max(4, 12 - level());
                think(now);
            }
            if (task != null) {
                Task current = task;
                Task.Status st = current.run();
                if (st != Task.Status.RUNNING && task == current) {
                    trace("end " + current.kind() + " " + st);
                    task = null;
                    current.stop();
                    onTaskEnded(current, st);
                    thinkTimer = Math.min(thinkTimer, 2);
                }
            } else if (mob.getNavigation().isDone()) {
                intent = Intent.IDLE;
            }
            if ((now + mob.getId()) % 40 == 0) housekeeping(now);
            if (DEBUG_NAMES && (now + mob.getId()) % 10 == 0) updateDebugName();
            else if (!DEBUG_NAMES && debugNamed) updateDebugName();
        } catch (Throwable t) {
            handleError(t);
        }
    }

    private void think(long now) {
        perceive(now);
        Task.Kind want = null;
        LivingEntity t = target();
        if (t != null && shouldRetreat(t)) want = Task.Kind.RETREAT;
        else if (t != null) want = Task.Kind.HUNT;
        else if (targetId != null && targetInOtherDimension()) {
            if (has(Skill.USE_PORTALS) && now >= portalRetryAt && portalFails < 3) want = Task.Kind.PORTAL;
            else if (targetLost(now) || portalFails >= 3) clearTarget();
        }
        else if (investigatePos != null) want = Task.Kind.INVESTIGATE;

        if (want != null) {
            if (task == null || task.kind() != want) {
                if (task == null || task.kind().priority < want.priority || task.kind().isAlert()) {
                    switchTo(create(want));
                }
            }
            return;
        }
        if (task != null && task.kind().isAlert()) switchTo(null);
        if (task == null) switchTo(chooseIdle());
    }

    private Task create(Task.Kind k) {
        return switch (k) {
            case RETREAT -> new RetreatTask(this);
            case HUNT -> new HuntTask(this);
            case PORTAL -> new PortalTask(this);
            default -> new InvestigateTask(this, investigatePos);
        };
    }

    @Nullable
    private Task chooseIdle() {
        if (has(Skill.TEAM_GEAR)) {
            Task d = DeliverTask.maybe(this);
            if (d != null) return d;
        }
        if (Config.CRAFTING.get() && !Boolean.FALSE.equals(allowEconomy)) {
            Task e = EconomyPlanner.next(this);
            if (e != null) return e;
            if (hasTarget()) return null;
        }
        if (has(Skill.LOOT_CHESTS)) {
            Task r = RaidTask.maybe(this);
            if (r != null) return r;
        }
        if (has(Skill.PICKUP)) {
            Task s = ScavengeTask.maybe(this);
            if (s != null) return s;
        }
        return new WanderTask(this);
    }

    private void switchTo(@Nullable Task next) {
        if (task != null) {
            Task old = task;
            task = null;
            old.stop();
        }
        nav.stop();
        breaker.reset();
        trace("start " + (next == null ? "-" : next.kind()));
        task = next;
        if (next != null) next.start();
    }

    private void onTaskEnded(Task t, Task.Status st) {
        if (t instanceof InvestigateTask) investigatePos = null;
        if (t instanceof HuntTask && st == Task.Status.FAILED && targetLost(now())) clearTarget();
        if (t instanceof RetreatTask) retreatCooldown = 200;
        // Sammeln klappt gerade nicht (kein Werkzeug, nichts in der Naehe): nicht sofort wieder versuchen
        if (st == Task.Status.FAILED && t instanceof GatherBlocksTask) {
            block(EconomyPlanner.Res.BLOCKS, 20 * 20);
            block(EconomyPlanner.Res.STONE, 20 * 20);
        }
        if (st == Task.Status.FAILED && t instanceof GatherTask g) block(g.res(), 20 * 20);
        if (t instanceof PortalTask) {
            if (st == Task.Status.FAILED) {
                portalFails++;
                portalRetryAt = now() + 20L * 45;
            } else {
                portalFails = 0;
            }
        }
    }

    public Task.Kind currentTaskKind() {
        return task == null ? null : task.kind();
    }

    // ================================================================== Wahrnehmung

    private void perceive(long now) {
        int lvl = level();
        double sight = 24 + 3 * lvl;
        boolean under = isUnderground();
        double smell = 6 + 1.5 * lvl + (under ? 6 * adapt(Adapt.UNDERGROUND) : 0);

        LivingEntity t = target();
        if (t != null) {
            if (!isValidTarget(t)) {
                clearTarget();
                t = null;
            } else {
                double d = mob.distanceTo(t);
                double sm = stealth(t);
                boolean see = d <= sight * sm && mob.getSensing().hasLineOfSight(t);
                boolean sense = d <= smell * sm;
                targetVisible = see;
                if (see || sense) {
                    updateKnowledge(t, now);
                    if (see && t instanceof Player) HordeManager.alert(this, t);
                }
                if (t instanceof Player p && !resourceHunt) NoiseTracker.markHunted(p.getUUID(), now);
                if (resourceHunt && d > 48) clearTarget();
            }
        } else if (targetId != null && !targetInOtherDimension() && targetLost(now)) {
            clearTarget();
        }

        // Spieler entdecken
        if (targetId == null || resourceHunt) {
            Player best = null;
            double bestScore = Double.MAX_VALUE;
            for (ServerPlayer p : level.players()) {
                if (!isValidTarget(p)) continue;
                double d = mob.distanceTo(p);
                if (d > sight + 8) continue;
                double sm = stealth(p);
                boolean see = d <= sight * sm && mob.getSensing().hasLineOfSight(p);
                boolean sense = d <= smell * sm;
                if (!see && !sense) continue;
                double score = see ? d * 0.6 : d;
                if (score < bestScore) {
                    bestScore = score;
                    best = p;
                }
            }
            if (best != null) {
                resourceHunt = false;
                setTargetInternal(best, now);
                HordeManager.alert(this, best);
            }
        }

        // Trupp-Funk
        if (targetId == null) {
            Squad sq = squad();
            if (sq != null && sq.targetId != null && now - sq.targetTick < 300) {
                Entity e = level.getEntity(sq.targetId);
                if (e instanceof LivingEntity le && isValidTarget(le) && le.distanceToSqr(mob) < 96 * 96) {
                    setTargetInternal(le, sq.targetTick);
                    if (sq.targetPos != null) lastKnownPos = sq.targetPos;
                }
            }
        }

        // Von Minecraft gesetztes Ziel (z.B. Verstaerkung)
        if (targetId == null) {
            LivingEntity mt = mob.getTarget();
            if (mt != null && isValidTarget(mt)) setTargetInternal(mt, now);
        }

        // Gehoer
        if (targetId == null && has(Skill.HEARING)) {
            double mul = 0.8 + 0.07 * lvl;
            if (under) mul *= 1 + 0.6 * adapt(Adapt.UNDERGROUND);
            NoiseTracker.Noise n = NoiseTracker.hear(level, mob.position(), mul, now - 60);
            if (n != null && (investigatePos == null || now - investigateTick > 100 || n.pos().distSqr(investigatePos) > 16)) {
                investigatePos = n.pos();
                investigateTick = now;
                if (n.source() != null) {
                    Player p = level.getPlayerByUUID(n.source());
                    if (p != null && isValidTarget(p) && p.distanceTo(mob) < 18 + 2 * lvl) {
                        setTargetInternal(p, now);
                        lastKnownPos = n.pos();
                    }
                }
            }
        }

        // Dorfbewohner & Golems (wie normale Zombies)
        if (targetId == null && (now + mob.getId()) % 40 < 12) {
            LivingEntity best = null;
            double bd = Double.MAX_VALUE;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(16, 6, 16),
                    e -> (e instanceof AbstractVillager || e instanceof IronGolem) && e.isAlive())) {
                double d = e.distanceToSqr(mob);
                if (d < bd && mob.getSensing().hasLineOfSight(e)) {
                    bd = d;
                    best = e;
                }
            }
            if (best != null) setTargetInternal(best, now);
        }

        // Gefahren: aufblaehende Creeper, gezuendetes TNT
        if ((now + mob.getId()) % 5 == 0) {
            for (Creeper c : level.getEntitiesOfClass(Creeper.class, mob.getBoundingBox().inflate(5), x -> x.getSwellDir() > 0)) {
                flee(c.position(), 30);
                break;
            }
            for (PrimedTnt tnt : level.getEntitiesOfClass(PrimedTnt.class, mob.getBoundingBox().inflate(7), x -> true)) {
                if (tnt.getFuse() < 70) {
                    flee(tnt.position(), tnt.getFuse() + 12);
                    break;
                }
            }
        }
    }

    private double stealth(LivingEntity e) {
        double m = 1.0;
        if (e.isInvisible()) m *= 0.3;
        if (e.isShiftKeyDown()) m *= 0.7;
        return m;
    }

    public boolean isValidTarget(@Nullable LivingEntity e) {
        if (e == null || !e.isAlive() || e.isRemoved() || e.level() != level || e == mob) return false;
        if (e instanceof Player p) {
            if (p.isCreative() || p.isSpectator() || level.getDifficulty() == Difficulty.PEACEFUL) return false;
            return p.canBeSeenAsEnemy();
        }
        return !(e instanceof Zombie) && e.canBeSeenAsEnemy();
    }

    private void setTargetInternal(LivingEntity e, long infoTick) {
        targetId = e.getUUID();
        targetCache = e;
        lastKnownPos = e.blockPosition();
        lastInfoTick = infoTick;
        lastKnownTick = infoTick;
        lastKnownDim = level.dimension();
        targetVisible = false;
        mob.setTarget(e);
        thinkTimer = 0;
    }

    private void updateKnowledge(LivingEntity t, long now) {
        lastKnownPos = t.blockPosition();
        lastInfoTick = now;
        lastKnownTick = now;
        lastKnownDim = level.dimension();
    }

    /** Ein anderer Zombie (oder die Hordennacht) meldet ein Ziel. */
    public void offerTarget(LivingEntity e, BlockPos pos, long infoTick) {
        if (!isActive() || !isValidTarget(e)) return;
        boolean same = targetId != null && targetId.equals(e.getUUID());
        if (targetId == null || resourceHunt || (same && infoTick > lastInfoTick)) {
            resourceHunt = false;
            if (!same) {
                targetId = e.getUUID();
                targetCache = e;
                mob.setTarget(e);
            }
            lastKnownPos = pos.immutable();
            lastInfoTick = Math.max(lastInfoTick, infoTick);
            lastKnownTick = infoTick;
            lastKnownDim = level.dimension();
            thinkTimer = 0;
        }
    }

    /** Ziel nur wegen Rohstoffen (Creeper fuer Schwarzpulver). */
    public void huntForResource(LivingEntity e) {
        setTargetInternal(e, now());
        resourceHunt = true;
    }

    public void clearTarget() {
        targetId = null;
        targetCache = null;
        lastKnownPos = null;
        resourceHunt = false;
        targetVisible = false;
        mob.setTarget(null);
        mob.setAggressive(false);
    }

    @Nullable
    public LivingEntity target() {
        if (targetId == null || level == null) return null;
        if (targetCache != null && targetCache.isAlive() && !targetCache.isRemoved() && targetCache.level() == level
                && targetCache.getUUID().equals(targetId)) {
            return targetCache;
        }
        Entity e = level.getEntity(targetId);
        if (e instanceof LivingEntity le && le.isAlive()) {
            targetCache = le;
            return le;
        }
        targetCache = null;
        return null;
    }

    @Nullable
    public UUID targetId() {
        return targetId;
    }

    public boolean hasTarget() {
        return targetId != null;
    }

    public boolean isResourceHunt() {
        return resourceHunt;
    }

    public boolean isHunting(Player p) {
        return targetId != null && targetId.equals(p.getUUID()) && !resourceHunt;
    }

    public boolean targetInOtherDimension() {
        if (targetId == null || level == null) return false;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(targetId);
        return p != null && p.level() != level && p.isAlive();
    }

    @Nullable
    public ServerPlayer targetPlayerAnywhere() {
        if (targetId == null || level == null) return null;
        return level.getServer().getPlayerList().getPlayer(targetId);
    }

    public boolean isTargetVisible() {
        return targetVisible;
    }

    public boolean targetFresh(int ticks) {
        return now() - lastInfoTick <= ticks;
    }

    public boolean targetLost(long now) {
        int memory = 20 * (30 + 6 * level());
        return now - lastInfoTick > memory;
    }

    @Nullable
    public BlockPos lastKnownPos() {
        return lastKnownPos;
    }

    /** Folgt der Faehrte des Spielers ein Stueck weiter. */
    public boolean followTrail() {
        if (!has(Skill.TRACKING) || targetId == null || resourceHunt) return false;
        BlockPos cur = mob.blockPosition();
        long tick = lastKnownTick;
        NoiseTracker.TrailPoint chosen = null;
        for (int i = 0; i < 16; i++) {
            NoiseTracker.TrailPoint tp = NoiseTracker.trailAfter(targetId, level.dimension(), tick);
            if (tp == null) break;
            chosen = tp;
            tick = tp.tick();
            if (tp.pos().distSqr(cur) > 36) break;
        }
        if (chosen == null) {
            NoiseTracker.TrailPoint near = NoiseTracker.nearestTrail(targetId, level.dimension(), cur, 12);
            if (near == null || near.tick() <= lastKnownTick) return false;
            chosen = near;
        }
        lastKnownPos = chosen.pos();
        lastKnownTick = chosen.tick();
        return true;
    }

    public void investigate(BlockPos pos) {
        investigatePos = pos.immutable();
        investigateTick = now();
    }

    public void clearInvestigate() {
        investigatePos = null;
    }

    private boolean shouldRetreat(LivingEntity t) {
        if (retreatCooldown > 0 || level() < 4 || t instanceof Creeper || resourceHunt) return false;
        if (task != null && task.kind() == Task.Kind.RETREAT) return true;
        return mob.getHealth() < mob.getMaxHealth() * 0.3f && hasFood() && mob.distanceToSqr(t) < 20 * 20;
    }

    public boolean isUnderground() {
        return !level.canSeeSky(mob.blockPosition().above());
    }

    // ================================================================== Faehigkeiten & Werte

    public int level() {
        return levelOverride != null ? levelOverride : Evolution.level();
    }

    public long now() {
        return level == null ? 0 : level.getGameTime();
    }

    public boolean has(Skill s) {
        if (s == Skill.CLIMB && allowClimb != null) return allowClimb;
        if (s == Skill.BUILD && allowBuild != null) return allowBuild;
        if (s == Skill.DIG && allowDig != null) return allowDig;
        return level() >= s.minLevel && s.configEnabled();
    }

    /** Wie stark sich die Zombies an die Spielweise des (naechsten) Spielers angepasst haben, 0..1. */
    public double adapt(Adapt a) {
        long now = now();
        if (now - adaptTick > 100) refreshAdapt(now);
        return adaptCache.getOrDefault(a, 0.0);
    }

    /** Wie gut der gejagte/naechste Spieler gepanzert ist (Mittelwert der Ruestungspunkte). */
    public double playerArmor() {
        long now = now();
        if (now - adaptTick > 100) refreshAdapt(now);
        return armorCache;
    }

    /** Wettruesten: gegen gut gepanzerte Spieler holen sie sich frueher Diamanten. */
    public boolean armsRace() {
        return has(Skill.ARMS_RACE) && has(Skill.SMELT) && playerArmor() >= 12;
    }

    /** Hat das Ziel wenig Leben oder isst gerade? Dann wittern die Zombies Blut. */
    public boolean targetWeak() {
        if (!has(Skill.EXPLOIT_WEAKNESS) || resourceHunt) return false;
        LivingEntity t = target();
        if (!(t instanceof Player p)) return false;
        if (p.getHealth() <= 6f) return true;
        return p.isUsingItem() && p.getUseItem().isEdible();
    }

    /** Lautlos schleichen (keine Geraeusche), solange der Spieler nicht hinsieht. */
    public void setSneaking(boolean on) {
        if (on) {
            if (!mob.isSilent()) {
                mob.setSilent(true);
                sneakSilenced = true;
            }
        } else if (sneakSilenced) {
            mob.setSilent(false);
            sneakSilenced = false;
        }
    }

    public boolean isSneaking() {
        return sneakSilenced;
    }

    public EnumMap<Adapt, Double> adaptSnapshot() {
        adapt(Adapt.MELEE);
        return new EnumMap<>(adaptCache);
    }

    private void refreshAdapt(long now) {
        adaptTick = now;
        adaptCache.clear();
        armorCache = 0;
        if (level == null) return;
        UUID pid = null;
        LivingEntity t = target();
        if (t instanceof Player) pid = t.getUUID();
        else {
            Player p = level.getNearestPlayer(mob, 128);
            if (p != null) pid = p.getUUID();
        }
        if (pid == null) return;
        PlayerProfile prof = ApocalypseData.get(level.getServer()).peekProfile(pid);
        if (prof == null) return;
        armorCache = prof.armor;
        if (!Config.LEARNING.get()) return;
        double strength = Math.min(1.0, level() / 6.0);
        for (Adapt a : Adapt.values()) adaptCache.put(a, prof.weight(a) * strength);
    }

    public double chaseSpeed() {
        double s = 1.0 + 0.02 * level();
        if (role == Role.HUNTER) s += 0.08;
        s *= 1 + 0.12 * adapt(Adapt.FLEE);
        if (targetWeak()) s *= 1.12;
        return s * Config.SPEED_MULTIPLIER.get();
    }

    public double walkSpeed() {
        return Math.min(1.2, 0.9 * Config.SPEED_MULTIPLIER.get() + 0.01 * level());
    }

    public float digSpeed() {
        float m = (float) (Config.DIG_SPEED_MULTIPLIER.get() * (0.75 + 0.05 * level()) * (1 + 0.3 * adapt(Adapt.UNDERGROUND)));
        if (role == Role.MINER) m *= 1.25f;
        return m;
    }

    public double climbSpeed() {
        return 0.15 + 0.006 * level() + 0.05 * adapt(Adapt.HEIGHT);
    }

    public TacticalPathfinder.Caps pathCaps() {
        TacticalPathfinder.Caps c = new TacticalPathfinder.Caps();
        boolean grief = canGrief();
        c.canBreak = has(Skill.DIG) && grief;
        c.canPlace = has(Skill.BUILD) && grief;
        c.blocks = c.canPlace ? inv.buildingBlocks() : 0;
        c.canClimb = has(Skill.CLIMB);
        c.canParkour = has(Skill.PARKOUR);
        c.canOpenDoors = true;
        c.canPressButtons = has(Skill.PRESS_BUTTONS);
        c.digSpeed = digSpeed();
        c.tools = Gear.tools(this);
        c.maxBreakTicks = Config.MAX_BREAK_SECONDS.get() * 20;
        boolean bucket = has(Skill.WATER_BUCKET) && inv.has(Items.WATER_BUCKET) && !level.dimensionType().ultraWarm();
        c.maxSafeFall = bucket ? 14 : 3;
        c.maxFall = Math.max(c.maxSafeFall + 3, (int) (mob.getHealth() / 2.5f));
        c.dangerMul = 1.0 + 2.0 * adapt(Adapt.TRAPS);
        c.climbCost = 6.0 - 2.0 * adapt(Adapt.HEIGHT);
        return c;
    }

    @Nullable
    public Squad squad() {
        if (squadId < 0 || level == null) return null;
        return HordeManager.get(level).squad(squadId);
    }

    public void setIntent(Intent i) {
        this.intent = i;
    }

    public Intent intent() {
        return intent;
    }

    public boolean isBlocked(EconomyPlanner.Res r) {
        Long until = blocked.get(r);
        return until != null && until > now();
    }

    public void block(EconomyPlanner.Res r, int ticks) {
        blocked.put(r, now() + ticks);
    }

    // ================================================================== Aktionen in der Welt

    public boolean canGrief() {
        return ForgeEventFactory.getMobGriefingEvent(level, mob);
    }

    public boolean canBreak(BlockPos p, BlockState s) {
        if (!canGrief() || BlockInfo.isProof(s)) return false;
        return ForgeEventFactory.onEntityDestroyBlock(mob, p, s);
    }

    /** Setzt einen Baublock aus dem Rucksack. */
    public boolean placeBuildingBlock(BlockPos p) {
        ItemStack stack = inv.takeBuildingBlock();
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem bi)) return false;
        BlockState st = bi.getBlock().defaultBlockState();
        if (!placeBlock(p, st)) {
            inv.add(stack);
            return false;
        }
        statPlaced++;
        return true;
    }

    /** Setzt einen beliebigen Block (der Aufrufer kuemmert sich um das Inventar). */
    public boolean placeBlock(BlockPos p, BlockState st) {
        if (!canGrief()) return false;
        BlockState old = level.getBlockState(p);
        if (!old.canBeReplaced()) return false;
        AABB box = new AABB(p);
        if (!st.getCollisionShape(level, p).isEmpty()) {
            if (!level.getEntitiesOfClass(LivingEntity.class, box, e -> e != mob && e.isAlive() && !e.isSpectator()).isEmpty()) return false;
            if (mob.getBoundingBox().deflate(0.02).intersects(box)) return false;
        }
        BlockSnapshot snap = BlockSnapshot.create(level.dimension(), level, p);
        level.setBlock(p, st, 3);
        if (ForgeEventFactory.onBlockPlace(mob, snap, Direction.UP)) {
            snap.restore(true, false);
            return false;
        }
        SoundType sound = st.getSoundType();
        level.playSound(null, p, sound.getPlaceSound(), SoundSource.HOSTILE, (sound.getVolume() + 1f) / 2f, sound.getPitch() * 0.8f);
        mob.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    public void openDoor(BlockPos p, BlockState s) {
        if (s.getBlock() instanceof DoorBlock door) {
            if (s.hasProperty(DoorBlock.OPEN) && !s.getValue(DoorBlock.OPEN)) door.setOpen(mob, level, s, p, true);
        } else if (s.getBlock() instanceof FenceGateBlock) {
            if (s.hasProperty(FenceGateBlock.OPEN) && !s.getValue(FenceGateBlock.OPEN)) {
                level.setBlock(p, s.setValue(FenceGateBlock.OPEN, true), 10);
                level.playSound(null, p, SoundEvents.FENCE_GATE_OPEN, SoundSource.BLOCKS, 1f, 1f);
            }
        }
    }

    /** Freier Platz direkt neben dem Zombie (fuer Werkbank/Ofen). */
    @Nullable
    public BlockPos findPlaceSpot() {
        BlockPos feet = mob.blockPosition();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos p = feet.offset(dx, 0, dz);
                BlockState s = level.getBlockState(p);
                if (!s.canBeReplaced() || !level.getFluidState(p).isEmpty()) continue;
                BlockPos below = p.below();
                if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) continue;
                if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(p), e -> e.isAlive()).isEmpty()) continue;
                return p;
            }
        }
        return null;
    }

    /** Werkbank/Ofen wurde gerade aufgestellt (oder wieder eingepackt: null). */
    public void noteWorkstation(@Nullable BlockPos p, boolean table) {
        if (table) cachedTable = p == null ? null : p.immutable();
        else cachedFurnace = p == null ? null : p.immutable();
    }

    public boolean hasWorkstationNearby(boolean table) {
        return findWorkstation(table) != null;
    }

    @Nullable
    public BlockPos findWorkstation(boolean table) {
        long now = now();
        if (now - workstationTick > 100) {
            workstationTick = now;
            cachedTable = null;
            cachedFurnace = null;
            BlockPos c = mob.blockPosition();
            for (BlockPos p : BlockPos.betweenClosed(c.offset(-4, -2, -4), c.offset(4, 2, 4))) {
                BlockState s = level.getBlockState(p);
                if (cachedTable == null && s.is(Blocks.CRAFTING_TABLE)) cachedTable = p.immutable();
                else if (cachedFurnace == null && s.is(Blocks.FURNACE)) cachedFurnace = p.immutable();
            }
        }
        BlockPos p = table ? cachedTable : cachedFurnace;
        if (p != null && !level.getBlockState(p).is(table ? Blocks.CRAFTING_TABLE : Blocks.FURNACE)) {
            if (table) cachedTable = null;
            else cachedFurnace = null;
            return null;
        }
        return p;
    }

    public void flee(Vec3 from, int ticks) {
        if (fleeTicks < ticks) {
            fleeTicks = ticks;
            fleeFrom = from;
            nav.stop();
        }
    }

    private void doFlee() {
        Vec3 away = mob.position().subtract(fleeFrom);
        away = new Vec3(away.x, 0, away.z);
        if (away.lengthSqr() < 0.01) away = new Vec3(mob.getRandom().nextDouble() - 0.5, 0, mob.getRandom().nextDouble() - 0.5);
        Vec3 dest = mob.position().add(away.normalize().scale(8));
        if (mob.getNavigation().isDone() || mob.tickCount % 10 == 0) {
            mob.getNavigation().moveTo(dest.x, dest.y, dest.z, chaseSpeed());
        }
        intent = Intent.FLEE;
        if (mob.distanceToSqr(fleeFrom) > 110 && fleeTicks > 5) fleeTicks = 5;
    }

    public boolean wantsItem(ItemStack s) {
        if (s.isEmpty()) return false;
        if (s.is(ModTags.LOOT)) return true;
        if (ZombieInventory.isBuildingBlock(s)) return has(Skill.BUILD) && inv.buildingBlocks() < 96;
        if (s.is(ItemTags.LOGS) || s.is(ItemTags.PLANKS) || s.is(Items.STICK) || s.is(Items.CRAFTING_TABLE) || s.is(Items.FURNACE)) return has(Skill.CRAFT);
        if (s.is(ModTags.SMELTABLES) || s.is(Items.COAL) || s.is(Items.CHARCOAL)) return has(Skill.CRAFT);
        if (Gear.isGear(s)) return Gear.upgradeValue(this, s) > 0 || has(Skill.TEAM_GEAR);
        if (s.isEdible()) return inv.count(ItemStack::isEdible) < 16;
        if (s.getItem() instanceof BowItem || s.is(Items.ARROW)) return has(Skill.BOWS);
        return false;
    }

    public void pickup(ItemEntity e) {
        ItemStack s = e.getItem();
        ItemStack left = inv.add(s);
        int taken = s.getCount() - left.getCount();
        if (taken > 0) {
            mob.take(e, taken);
            if (left.isEmpty()) e.discard();
            else e.setItem(left);
        }
        Gear.equipBest(this);
    }

    public void pickupArrow(AbstractArrow a) {
        if (inv.add(new ItemStack(Items.ARROW)).isEmpty()) {
            mob.take(a, 1);
            a.discard();
        }
    }

    public boolean hasFood() {
        return inv.indexOf(ItemStack::isEdible) >= 0;
    }

    /** Isst das Beste, was im Rucksack ist. */
    public boolean eatSomething() {
        int best = -1;
        int bestNut = -1;
        for (int i = 0; i < ZombieInventory.SIZE; i++) {
            ItemStack s = inv.items.get(i);
            if (s.isEmpty() || !s.isEdible()) continue;
            FoodProperties fp = s.getFoodProperties(mob);
            int nut = fp == null ? 1 : fp.getNutrition();
            if (nut > bestNut) {
                bestNut = nut;
                best = i;
            }
        }
        if (best < 0) return false;
        ItemStack s = inv.items.get(best);
        ItemStack one = s.copyWithCount(1);
        s.shrink(1);
        if (s.isEmpty()) inv.items.set(best, ItemStack.EMPTY);
        FoodProperties fp = one.getFoodProperties(mob);
        mob.heal(1.0f + Math.max(1, bestNut) * 0.9f);
        if (fp != null) {
            for (var pair : fp.getEffects()) {
                if (pair.getFirst() != null && mob.getRandom().nextFloat() < pair.getSecond()) {
                    mob.addEffect(new MobEffectInstance(pair.getFirst()));
                }
            }
        }
        mob.playSound(SoundEvents.GENERIC_EAT, 0.8f, 0.8f + mob.getRandom().nextFloat() * 0.3f);
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, one), mob.getX(), mob.getEyeY() - 0.2, mob.getZ(), 8, 0.2, 0.1, 0.2, 0.05);
        intent = Intent.EAT;
        return true;
    }

    // ================================================================== Reflexe

    /** Nach dem Klettern kurz an der Wand festhalten (z.B. oben an deiner Saeule). */
    public void clingFor(int ticks) {
        clingTicks = Math.max(clingTicks, ticks);
    }

    public boolean isClinging() {
        return clingTicks > 0 && !mob.onGround();
    }

    private boolean wallAdjacent() {
        BlockPos feet = mob.blockPosition();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos q = feet.relative(d).above(dy);
                if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) return true;
            }
        }
        return false;
    }

    private void reflexes(long now) {
        // An der Wand festhalten
        if (clingTicks > 0) {
            clingTicks--;
            if (mob.onGround() || mob.isInWater() || !wallAdjacent()) {
                clingTicks = 0;
            } else {
                Vec3 dm = mob.getDeltaMovement();
                if (dm.y < 0) mob.setDeltaMovement(dm.x, 0.0, dm.z);
                mob.resetFallDistance();
            }
        }
        // Schwimmen statt ertrinken
        if (mob.isInWater() && mob.getFluidHeight(FluidTags.WATER) > mob.getFluidJumpThreshold() && !nav.isDiving()) {
            mob.getJumpControl().jump();
            if (adapt(Adapt.WATER) > 0.4 && now % 40 == 0) {
                mob.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 60, 0, false, false));
            }
        }
        if (mob.isInLava()) mob.getJumpControl().jump();

        // Wassereimer-Trick
        if (waterTimer > 0) {
            waterTimer--;
            if (waterTimer == 0 || (waterTimer < 20 && (mob.onGround() || mob.isInWater()) && mob.fallDistance < 1)) pickupWater();
        } else if (has(Skill.WATER_BUCKET) && mob.fallDistance > 4.5f && !mob.onGround() && mob.getDeltaMovement().y < -0.45
                && inv.has(Items.WATER_BUCKET) && !level.dimensionType().ultraWarm()) {
            tryMlg();
        }
        // Brennen (nicht Sonne) -> mit Wasser loeschen
        if (waterTimer == 0 && mob.isOnFire() && !mob.isInLava() && mob.onGround() && now - lastFireHurtTick < 40
                && inv.has(Items.WATER_BUCKET) && has(Skill.WATER_BUCKET) && !level.dimensionType().ultraWarm()) {
            placeWaterAt(mob.blockPosition());
        }
    }

    private void tryMlg() {
        BlockPos feet = mob.blockPosition();
        for (int i = 1; i <= 3; i++) {
            BlockPos below = feet.below(i);
            BlockState s = level.getBlockState(below);
            if (BlockInfo.isWater(s)) return;
            if (!BlockInfo.passable(s)) {
                BlockPos place = below.above();
                if (i <= 2 && level.getBlockState(place).canBeReplaced()) placeWaterAt(place);
                return;
            }
        }
    }

    private void placeWaterAt(BlockPos p) {
        if (!canGrief()) return;
        if (!level.getBlockState(p).canBeReplaced() || !level.getFluidState(p).isEmpty()) return;
        level.setBlock(p, Blocks.WATER.defaultBlockState(), 11);
        inv.remove(Items.WATER_BUCKET, 1);
        inv.add(new ItemStack(Items.BUCKET));
        level.playSound(null, p, SoundEvents.BUCKET_EMPTY, SoundSource.HOSTILE, 1f, 1f);
        mob.swing(InteractionHand.MAIN_HAND);
        waterPlaced = p.immutable();
        waterTimer = 40;
    }

    private void pickupWater() {
        if (waterPlaced != null) {
            FluidState fs = level.getFluidState(waterPlaced);
            if (fs.is(FluidTags.WATER) && fs.isSource() && level.getBlockState(waterPlaced).is(Blocks.WATER)) {
                level.setBlock(waterPlaced, Blocks.AIR.defaultBlockState(), 11);
                if (inv.remove(Items.BUCKET, 1)) inv.add(new ItemStack(Items.WATER_BUCKET));
                level.playSound(null, waterPlaced, SoundEvents.BUCKET_FILL, SoundSource.HOSTILE, 1f, 1f);
            }
        }
        waterPlaced = null;
        waterTimer = 0;
    }

    // ================================================================== Haushalt

    private void housekeeping(long now) {
        HordeManager hm = HordeManager.get(level);
        Squad sq = squadId >= 0 ? hm.squad(squadId) : null;
        if (sq == null) {
            sq = hm.join(this, now);
            squadId = sq.id;
        } else {
            sq.report(this, now);
        }
        if (role == null) {
            role = sq.suggestRole(adaptSnapshot(), level() >= 4);
            applyAttributes();
        }
        if (task == null || !task.kind().isAlert()) Gear.equipBest(this);
        if (has(Skill.CRAFT) && (now / 40) % 5 == mob.getId() % 5) OreMemory.get(level).request(mob.blockPosition(), 2, now);
        if (!mob.isPersistenceRequired() && (Gear.gearScore(mob) > 90 || inv.count(s -> s.is(Items.DIAMOND) || s.is(Items.IRON_INGOT) || s.is(Items.TNT)) > 0)) {
            mob.setPersistenceRequired();
        }
        if (has(Skill.BREAK_LIGHTS) && (!level.isDay() || isUnderground() || hasTarget())) breakLights();
    }

    private void breakLights() {
        if (!canGrief()) return;
        BlockPos c = BlockPos.containing(mob.getEyePosition());
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-3, -2, -3), c.offset(3, 2, 3))) {
            BlockState s = level.getBlockState(p);
            if (!s.is(ModTags.LIGHT_SOURCES)) continue;
            if (s.getDestroySpeed(level, p) > 0.5f) continue;
            if (!canBreak(p, s)) continue;
            level.destroyBlock(p, false, mob);
            mob.swing(InteractionHand.MAIN_HAND);
            intent = Intent.BREAK_LIGHT;
            return;
        }
    }

    private void updateDebugName() {
        if (DEBUG_NAMES) {
            MutableComponent name = Component.literal((role != null ? role.icon + " " : "") + "[" + level() + "] ").withStyle(ChatFormatting.DARK_GREEN)
                    .append(Component.translatable(intent.key()).withStyle(ChatFormatting.GRAY));
            mob.setCustomName(name);
            mob.setCustomNameVisible(true);
            debugNamed = true;
        } else if (debugNamed) {
            mob.setCustomName(null);
            mob.setCustomNameVisible(false);
            debugNamed = false;
        }
    }

    // ================================================================== Ereignisse

    public void onHurt(DamageSource src, float amount) {
        if (!isActive()) return;
        Entity attacker = src.getEntity();
        long now = now();
        if (src.is(DamageTypeTags.IS_FIRE) && attacker != null) lastFireHurtTick = now;
        if (attacker instanceof LivingEntity la && EnchantmentHelper.getFireAspect(la) > 0) lastFireHurtTick = now;
        if (src.getDirectEntity() instanceof AbstractArrow arrow && arrow.isOnFire()) lastFireHurtTick = now;
        if (src.is(DamageTypeTags.IS_PROJECTILE)) combat.onProjectileHit();
        if (attacker instanceof LivingEntity le && le != mob && !(le instanceof Zombie) && isValidTarget(le)) {
            boolean same = targetId != null && targetId.equals(le.getUUID());
            if (!same && (targetId == null || resourceHunt || le instanceof Player)) {
                resourceHunt = false;
                setTargetInternal(le, now);
            } else if (same) {
                updateKnowledge(le, now);
            }
            if (le instanceof Player) HordeManager.alert(this, le);
            thinkTimer = 0;
        }
    }

    public void onDeath(DamageSource src) {
        Learning.zombieDied(this, src);
        Squad sq = squad();
        if (sq != null) sq.remove(mob.getUUID());
    }

    // ================================================================== Speichern

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        if (role != null) t.putString("Role", role.name());
        t.put("Inv", inv.save());
        if (targetId != null) {
            t.putUUID("Target", targetId);
            if (lastKnownPos != null) t.putLong("TargetPos", lastKnownPos.asLong());
            t.putLong("TargetTick", lastKnownTick);
            t.putLong("TargetInfo", lastInfoTick);
            if (lastKnownDim != null) t.putString("TargetDim", lastKnownDim.location().toString());
            t.putBoolean("ResHunt", resourceHunt);
        }
        t.putBoolean("DebugNamed", debugNamed);
        t.putBoolean("Sneak", sneakSilenced);
        return t;
    }

    public void load(CompoundTag t) {
        role = t.contains("Role") ? Role.byName(t.getString("Role")) : null;
        inv.load(t.getCompound("Inv"));
        if (t.hasUUID("Target")) {
            targetId = t.getUUID("Target");
            lastKnownPos = t.contains("TargetPos") ? BlockPos.of(t.getLong("TargetPos")) : null;
            lastKnownTick = t.getLong("TargetTick");
            lastInfoTick = t.contains("TargetInfo") ? t.getLong("TargetInfo") : lastKnownTick;
            if (t.contains("TargetDim")) {
                ResourceLocation rl = ResourceLocation.tryParse(t.getString("TargetDim"));
                if (rl != null) lastKnownDim = ResourceKey.create(Registries.DIMENSION, rl);
            }
            resourceHunt = t.getBoolean("ResHunt");
        }
        debugNamed = t.getBoolean("DebugNamed");
        sneakSilenced = t.getBoolean("Sneak");
    }

    /** Fuer Tests: ein Ziel vorgeben. */
    public void forceTarget(LivingEntity e) {
        if (level == null) level = (ServerLevel) e.level();
        setTargetInternal(e, now());
    }
}
