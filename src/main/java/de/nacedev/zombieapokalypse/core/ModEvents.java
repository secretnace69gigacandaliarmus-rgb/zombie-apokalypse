package de.nacedev.zombieapokalypse.core;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ZombieApokalypse;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.path.BlockInfo;
import de.nacedev.zombieapokalypse.ai.path.PathScheduler;
import de.nacedev.zombieapokalypse.ai.task.RaidTask;
import de.nacedev.zombieapokalypse.command.ApocalypseCommand;
import de.nacedev.zombieapokalypse.util.Safe;
import de.nacedev.zombieapokalypse.world.ApocalypseSpawner;
import de.nacedev.zombieapokalypse.world.DangerMemory;
import de.nacedev.zombieapokalypse.world.Evolution;
import de.nacedev.zombieapokalypse.world.HordeManager;
import de.nacedev.zombieapokalypse.world.Learning;
import de.nacedev.zombieapokalypse.world.NoiseTracker;
import de.nacedev.zombieapokalypse.world.OreMemory;
import de.nacedev.zombieapokalypse.world.PortalMemory;
import de.nacedev.zombieapokalypse.world.TimerBar;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.Switches;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

@Mod.EventBusSubscriber(modid = ZombieApokalypse.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ModEvents {
    private ModEvents() {}

    // ------------------------------------------------------------------ Zombies

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        Safe.run("join", () -> {
            if (event.getLevel().isClientSide()) return;
            Entity e = event.getEntity();
            if (!(e instanceof Zombie)) return;
            ZombieBrain b = SmartZombies.brain(e);
            if (b != null && event.getLevel() instanceof ServerLevel sl) b.onJoin(sl);
        });
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        Safe.run("leave", () -> {
            if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Zombie)) return;
            ZombieBrain b = SmartZombies.brain(event.getEntity());
            if (b != null) b.onLeave();
        });
    }

    /** Apokalypse: schlaue Zombies verbrennen nicht in der Sonne (einstellbar). */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        Safe.run("sun", () -> {
            LivingEntity e = event.getEntity();
            if (!(e instanceof Zombie) || e.level().isClientSide || Config.BURN_IN_SUN.get()) return;
            if (!e.isOnFire() || e.isInLava() || !e.level().isDay()) return;
            ZombieBrain b = SmartZombies.brain(e);
            if (b == null || !b.isActive()) return;
            if (b.now() - b.lastFireHurtTick < 120) return;
            BlockState feet = e.level().getBlockState(e.blockPosition());
            if (feet.is(BlockTags.FIRE)) return;
            if (e.level().canSeeSky(e.blockPosition())) e.clearFire();
        });
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        Safe.run("hurt", () -> {
            LivingEntity e = event.getEntity();
            if (e.level().isClientSide) return;
            ZombieBrain b = SmartZombies.brain(e);
            if (b != null) {
                b.onHurt(event.getSource(), event.getAmount());
                Learning.zombieHurt(b, event.getSource(), event.getAmount());
                return;
            }
            if (e instanceof ServerPlayer p) {
                NoiseTracker.noise(p.level(), p.blockPosition(), 16f, p, NoiseTracker.Kind.COMBAT);
            }
        });
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        Safe.run("death", () -> {
            LivingEntity e = event.getEntity();
            if (e.level().isClientSide) return;
            ZombieBrain b = SmartZombies.brain(e);
            if (b != null) {
                b.onDeath(event.getSource());
                return;
            }
            if (e instanceof ServerPlayer p && SmartZombies.brain(event.getSource().getEntity()) != null) {
                Learning.playerKilledByZombie(p);
            }
        });
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        Safe.run("drops", () -> {
            if (!Config.DROP_INVENTORY.get()) return;
            LivingEntity e = event.getEntity();
            ZombieBrain b = SmartZombies.brain(e);
            if (b == null) return;
            for (ItemStack s : b.inv.drainAll()) {
                event.getDrops().add(new ItemEntity(e.level(), e.getX(), e.getY() + 0.5, e.getZ(), s));
            }
        });
    }

    // ------------------------------------------------------------------ Was die Spieler tun

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        Safe.run("break", () -> {
            if (event.getLevel().isClientSide() || !(event.getPlayer() instanceof ServerPlayer sp)) return;
            NoiseTracker.noise(sp.level(), event.getPos(), 16f, sp, NoiseTracker.Kind.MINING);
            Learning.playerBroke(sp, event.getPos());
        });
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        Safe.run("place", () -> {
            if (!(event.getEntity() instanceof ServerPlayer sp)) return;
            NoiseTracker.noise(sp.level(), event.getPos(), 12f, sp, NoiseTracker.Kind.BUILDING);
            Learning.playerPlaced(sp, event.getPos(), event.getPlacedBlock());
        });
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        Safe.run("explosion", () -> {
            Level level = event.getLevel();
            if (level.isClientSide) return;
            Vec3 c = event.getExplosion().getPosition();
            NoiseTracker.noise(level, BlockPos.containing(c), 48f, null, NoiseTracker.Kind.EXPLOSION);
        });
    }

    @SubscribeEvent
    public static void onArrow(ArrowLooseEvent event) {
        Safe.run("arrow", () -> {
            if (event.getEntity() instanceof ServerPlayer sp) {
                NoiseTracker.noise(sp.level(), sp.blockPosition(), 12f, sp, NoiseTracker.Kind.SHOT);
                Learning.bowShot(sp);
            }
        });
    }

    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        Safe.run("useItem", () -> {
            if (event.getEntity() instanceof ServerPlayer sp && event.getItemStack().is(Items.ENDER_PEARL)) {
                Learning.pearlThrown(sp);
            }
        });
    }

    /** Schlaue Zombies schauen deiner Enderperle hinterher und wissen, wo du landest. */
    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        Safe.run("impact", () -> {
            if (!(event.getProjectile() instanceof ThrownEnderpearl pearl) || pearl.level().isClientSide) return;
            if (!(pearl.getOwner() instanceof ServerPlayer sp) || sp.level() != pearl.level()) return;
            long now = sp.level().getGameTime();
            if (!NoiseTracker.isHunted(sp.getUUID(), now)) return;
            BlockPos land = BlockPos.containing(event.getRayTraceResult().getLocation());
            for (ZombieBrain b : SmartZombies.brainsIn(sp.serverLevel(), sp.getBoundingBox().inflate(64, 32, 64))) {
                if (b.isHunting(sp) && b.has(Skill.PEARL_TRACKING)) b.offerTarget(sp, land, now);
            }
        });
    }

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        Safe.run("useBlock", () -> {
            if (!(event.getEntity() instanceof ServerPlayer sp)) return;
            BlockState s = event.getLevel().getBlockState(event.getPos());
            if (s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.FENCE_GATES)) {
                NoiseTracker.noise(sp.level(), event.getPos(), 10f, sp, NoiseTracker.Kind.DOOR);
            }
        });
    }

    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent event) {
        Safe.run("travel", () -> {
            if (event.getEntity() instanceof ServerPlayer sp) {
                PortalMemory.record(sp.getUUID(), sp.level().dimension(), sp.blockPosition(), event.getDimension(), sp.level().getGameTime());
            }
        });
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Safe.run("dimension", () -> {
            if (event.getEntity() instanceof ServerPlayer sp && event.getTo() == Level.NETHER) {
                Learning.enteredNether(sp, NoiseTracker.isHunted(sp.getUUID(), sp.level().getGameTime()));
            }
        });
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Safe.run("logout", () -> {
            Player p = event.getEntity();
            NoiseTracker.forget(p.getUUID());
            if (p instanceof ServerPlayer sp) TimerBar.remove(sp);
        });
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Safe.run("playerTick", () -> {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer sp)) return;
            NoiseTracker.playerTick(sp);
            long now = sp.level().getGameTime();
            if ((now + sp.getId()) % 100 == 0 && !sp.isCreative() && !sp.isSpectator() && NoiseTracker.isHunted(sp.getUUID(), now)) {
                Learning.situation(sp);
            }
        });
    }

    // ------------------------------------------------------------------ Server

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        long now = server.overworld().getGameTime();
        Safe.run("paths", () -> PathScheduler.tick(now));
        Safe.run("ores", () -> OreMemory.tickAll(server, Config.SCAN_SECTIONS_PER_TICK.get()));
        Safe.run("hordes", () -> HordeManager.tickAll(server.getAllLevels()));
        Safe.run("evolution", () -> Evolution.tick(server));
        Safe.run("spawner", () -> ApocalypseSpawner.tick(server));
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        Safe.run("started", () -> {
            Evolution.init(event.getServer());
        });
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TimerBar.clear();
        Learning.clear();
        Switches.clear();
        PathScheduler.clear();
        OreMemory.clear();
        HordeManager.clearAll();
        NoiseTracker.clear();
        DangerMemory.clear();
        PortalMemory.clear();
        RaidTask.clear();
        ApocalypseSpawner.reset();
        Evolution.reset();
        BlockInfo.clearCache();
        ZombieBrain.ACTIVE = 0;
    }

    @SubscribeEvent
    public static void onTags(TagsUpdatedEvent event) {
        BlockInfo.clearCache();
        OreMemory.clearClassCache();
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        ApocalypseCommand.register(event.getDispatcher());
    }
}
