package de.nacedev.zombieapokalypse.world;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import de.nacedev.zombieapokalypse.util.Msg;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.ForgeEventFactory;

import javax.annotation.Nullable;

/**
 * Sorgt fuer die Apokalypse: zusaetzliche Zombie-Gruppen um die Spieler herum und Hordennaechte.
 */
public final class ApocalypseSpawner {
    private ApocalypseSpawner() {}

    private static boolean hordeNight;
    private static long forcedUntil = -1;
    private static long warnedDay = -1;

    public static boolean isHordeNight() {
        return hordeNight;
    }

    /** In wie vielen Minecraft-Tagen die naechste Hordennacht kommt (0 = heute Nacht). */
    public static int daysUntilHordeNight(MinecraftServer server) {
        long dayTime = server.overworld().getDayTime();
        long day = dayTime / 24000L;
        long tod = dayTime % 24000L;
        int interval = Math.max(1, Config.HORDE_NIGHT_INTERVAL.get());
        long rem = (interval - ((day + 1) % interval)) % interval;
        if (rem == 0 && tod >= 23000) rem = interval;
        return (int) rem;
    }

    public static void forceHordeNight(MinecraftServer server) {
        forcedUntil = server.overworld().getGameTime() + 20L * 60 * 8;
    }

    public static void reset() {
        hordeNight = false;
        forcedUntil = -1;
        warnedDay = -1;
    }

    public static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 20 == 0) updateHordeNight(server);
        if (t % 100 != 0 || !Config.EXTRA_SPAWNS.get()) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator() || p.isCreative()) continue;
            ServerLevel level = p.serverLevel();
            if (level.dimension() != Level.OVERWORLD) continue;
            if (level.getDifficulty() == Difficulty.PEACEFUL) continue;
            if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) continue;
            trySpawnAround(level, p);
        }
    }

    private static void updateHordeNight(MinecraftServer server) {
        ServerLevel ow = server.overworld();
        long gameTime = ow.getGameTime();
        boolean forced = forcedUntil > gameTime;
        boolean active = forced;
        long dayTime = ow.getDayTime();
        long day = dayTime / 24000L;
        long tod = dayTime % 24000L;
        if (Config.HORDE_NIGHTS.get()) {
            int interval = Config.HORDE_NIGHT_INTERVAL.get();
            boolean hordeDay = (day + 1) % interval == 0;
            if (hordeDay && tod >= 13000 && tod < 23000) active = true;
            if (hordeDay && tod >= 11000 && tod < 13000 && warnedDay != day) {
                warnedDay = day;
                Msg.broadcast(server, Component.translatable("msg.zombieapokalypse.horde_warning").withStyle(ChatFormatting.GOLD));
            }
        }
        if (active && !hordeNight) {
            Msg.broadcast(server, Component.translatable("msg.zombieapokalypse.horde_start").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.0f, 0.8f);
            }
            ApocalypseData d = ApocalypseData.get(server);
            d.lastHordeDay = day;
            d.setDirty();
        } else if (!active && hordeNight) {
            Msg.broadcast(server, Component.translatable("msg.zombieapokalypse.horde_end").withStyle(ChatFormatting.GRAY));
        }
        hordeNight = active;
        // In der Hordennacht wissen alle Zombies, wo du bist
        if (hordeNight && server.getTickCount() % 600 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.isCreative() || p.isSpectator()) continue;
                for (ZombieBrain b : SmartZombies.brainsIn(p.serverLevel(), p.getBoundingBox().inflate(160, 80, 160))) {
                    b.offerTarget(p, p.blockPosition(), p.level().getGameTime());
                }
            }
        }
    }

    private static void trySpawnAround(ServerLevel level, ServerPlayer p) {
        int lvl = Evolution.level();
        boolean night = !level.isDay();
        if (!night && !Config.DAY_SPAWNS.get() && !hordeNight) return;
        int target = Config.ZOMBIES_PER_PLAYER.get() + lvl;
        if (night) target = target * 3 / 2;
        if (hordeNight) target = Math.max(target, Config.HORDE_NIGHT_ZOMBIES.get());
        if (target <= 0) return;
        if (ZombieBrain.ACTIVE >= Config.MAX_SMART_ZOMBIES.get()) return;
        int count = level.getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(64, 40, 64), SmartZombies::isSmartType).size();
        if (count >= target) return;
        int group = Math.min(target - count, 2 + level.random.nextInt(3 + lvl / 3) + (hordeNight ? 3 : 0));
        BlockPos spot = findSpot(level, p, night);
        if (spot == null) return;
        for (int i = 0; i < group; i++) {
            BlockPos s = spot.offset(level.random.nextInt(3) - 1, 0, level.random.nextInt(3) - 1);
            if (!NaturalSpawner.isSpawnPositionOk(SpawnPlacements.Type.ON_GROUND, level, s, EntityType.ZOMBIE)) s = spot;
            spawnZombie(level, s, hordeNight ? p : null);
        }
    }

    @Nullable
    private static BlockPos findSpot(ServerLevel level, ServerPlayer p, boolean night) {
        BlockPos pp = p.blockPosition();
        boolean underground = level.hasChunkAt(pp) && pp.getY() < level.getHeight(Heightmap.Types.WORLD_SURFACE, pp.getX(), pp.getZ()) - 8;
        for (int attempt = 0; attempt < 14; attempt++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            double dist = 24 + level.random.nextDouble() * 22;
            int x = Mth.floor(pp.getX() + Math.cos(a) * dist);
            int z = Mth.floor(pp.getZ() + Math.sin(a) * dist);
            BlockPos column = new BlockPos(x, pp.getY(), z);
            if (!level.hasChunkAt(column) || !level.getWorldBorder().isWithinBounds(column)) continue;
            if (underground) {
                for (int dy = -10; dy <= 10; dy++) {
                    BlockPos q = new BlockPos(x, pp.getY() + dy, z);
                    if (ok(level, q, true)) return q;
                }
            } else {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockPos q = new BlockPos(x, y, z);
                if (ok(level, q, night)) return q;
            }
        }
        return null;
    }

    private static boolean ok(ServerLevel level, BlockPos q, boolean dark) {
        if (!NaturalSpawner.isSpawnPositionOk(SpawnPlacements.Type.ON_GROUND, level, q, EntityType.ZOMBIE)) return false;
        if (level.getBrightness(LightLayer.BLOCK, q) > 7) return false;
        if (dark && level.getMaxLocalRawBrightness(q) > 7 && level.isDay()) return false;
        return level.getNearestPlayer(q.getX() + 0.5, q.getY(), q.getZ() + 0.5, 20, false) == null;
    }

    public static void spawnZombie(ServerLevel level, BlockPos pos, @Nullable ServerPlayer target) {
        EntityType<? extends Zombie> type;
        if (level.getBiome(pos).is(Tags.Biomes.IS_DESERT)) type = EntityType.HUSK;
        else if (level.random.nextFloat() < 0.06f) type = EntityType.ZOMBIE_VILLAGER;
        else type = EntityType.ZOMBIE;
        Zombie z = type.create(level);
        if (z == null) return;
        z.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
        ForgeEventFactory.onFinalizeSpawn(z, level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null, null);
        level.addFreshEntityWithPassengers(z);
        if (target != null) {
            ZombieBrain b = SmartZombies.brain(z);
            if (b != null) b.offerTarget(target, target.blockPosition(), level.getGameTime());
        }
    }
}
