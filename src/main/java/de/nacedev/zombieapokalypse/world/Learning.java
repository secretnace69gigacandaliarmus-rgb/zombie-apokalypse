package de.nacedev.zombieapokalypse.world;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import de.nacedev.zombieapokalypse.util.Msg;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Wertet aus, wie ein Spieler spielt, und fuettert damit das Lernsystem.
 */
public final class Learning {
    private Learning() {}

    /** Wo in letzter Zeit Zombies durch Spieler gestorben sind (fuer Engpaesse/Todeszonen). */
    private record Death(ResourceKey<Level> dim, BlockPos pos, long tick) {}

    private static final ArrayDeque<Death> DEATHS = new ArrayDeque<>();
    private static final Map<UUID, Long> KILLZONE_MSG = new HashMap<>();
    private static final Map<UUID, Long> BLOOD_MSG = new HashMap<>();

    public static void clear() {
        DEATHS.clear();
        KILLZONE_MSG.clear();
        BLOOD_MSG.clear();
    }

    private static PlayerProfile profile(ServerPlayer p) {
        return ApocalypseData.get(p.server).profile(p.getUUID());
    }

    public static void zombieHurt(ZombieBrain b, DamageSource src, float amount) {
        if (!(src.getEntity() instanceof ServerPlayer p)) return;
        PlayerProfile prof = profile(p);
        if (src.is(DamageTypeTags.IS_PROJECTILE)) {
            prof.add(Adapt.RANGED, 0.4 + amount * 0.08);
        } else if (src.getDirectEntity() == p) {
            prof.add(Adapt.MELEE, 0.2 + amount * 0.04);
        }
        if (src.is(DamageTypeTags.IS_FIRE)) prof.add(Adapt.TRAPS, 0.2);
        check(p, prof);
    }

    public static void zombieDied(ZombieBrain b, DamageSource src) {
        ServerLevel level = b.level;
        if (level == null) return;
        if (src.getEntity() instanceof ServerPlayer p) {
            PlayerProfile prof = profile(p);
            prof.zombieKills++;
            Evolution.addPoints(p.server, 0.15);
            if (src.is(DamageTypeTags.IS_PROJECTILE)) prof.add(Adapt.RANGED, 1.0);
            else if (src.is(DamageTypeTags.IS_EXPLOSION)) prof.add(Adapt.BASE, 0.6);
            else if (src.is(DamageTypeTags.IS_FIRE)) prof.add(Adapt.TRAPS, 0.6);
            else prof.add(Adapt.MELEE, 0.6);
            killzone(level, b.mob.blockPosition(), p, prof);
            check(p, prof);
            return;
        }
        boolean trap = src.is(DamageTypes.LAVA) || src.is(DamageTypeTags.IS_FIRE) || src.is(DamageTypeTags.IS_FALL)
                || src.is(DamageTypes.CACTUS) || src.is(DamageTypeTags.IS_DROWNING) || src.is(DamageTypes.IN_WALL)
                || src.is(DamageTypes.SWEET_BERRY_BUSH) || src.is(DamageTypes.HOT_FLOOR) || src.is(DamageTypeTags.IS_EXPLOSION);
        if (trap) {
            DangerMemory.mark(level, b.mob.blockPosition(), 1);
            Player near = level.getNearestPlayer(b.mob, 48);
            if (near instanceof ServerPlayer sp && !sp.isCreative() && !sp.isSpectator()) {
                PlayerProfile prof = profile(sp);
                prof.add(Adapt.TRAPS, 1.2);
                check(sp, prof);
            }
        }
    }

    public static void playerKilledByZombie(ServerPlayer p) {
        PlayerProfile prof = profile(p);
        prof.deathsByZombies++;
        Evolution.addPoints(p.server, 2.0);
        Msg.lore(p, Component.translatable("msg.zombieapokalypse.player_died").withStyle(ChatFormatting.DARK_RED));
    }

    /** Alle 5 Sekunden, solange der Spieler gejagt wird. */
    public static void situation(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        PlayerProfile prof = profile(p);
        BlockPos pos = p.blockPosition();
        if (level.dimension() == Level.NETHER) prof.add(Adapt.NETHER, 0.3);

        if (level.hasChunkAt(pos)) {
            int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
            if (pos.getY() < surface - 6 && !level.canSeeSky(pos)) prof.add(Adapt.UNDERGROUND, 1.0);
        }

        // Hoch oben (Turm/Saeule): rundherum geht es tief runter
        int drops = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(d, 2);
            boolean deep = true;
            for (int i = 1; i <= 5; i++) {
                if (!level.getBlockState(side.below(i)).getCollisionShape(level, side.below(i)).isEmpty()) {
                    deep = false;
                    break;
                }
            }
            if (deep) drops++;
        }
        if (drops >= 3 && p.onGround()) prof.add(Adapt.HEIGHT, 1.0);

        if (p.isInWater() || p.getVehicle() instanceof Boat) prof.add(Adapt.WATER, 0.8);

        // Eingemauert (Basis)
        int walls = 0;
        Vec3 eye = p.getEyePosition();
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            for (int dist = 1; dist <= 5; dist++) {
                BlockPos q = BlockPos.containing(eye.x + Math.cos(a) * dist, eye.y, eye.z + Math.sin(a) * dist);
                BlockState s = level.getBlockState(q);
                if (!s.getCollisionShape(level, q).isEmpty()) {
                    walls++;
                    break;
                }
            }
        }
        boolean enclosed = walls >= 7 && !level.canSeeSky(pos.above());
        if (enclosed) prof.add(Adapt.BASE, 1.0);
        else if (walls >= 6) prof.add(Adapt.BASE, 0.4);

        int lvl = Evolution.level();
        // Wettruesten: die Zombies sehen, wie gut du ausgeruestet bist
        prof.armor = prof.armor * 0.7 + p.getArmorValue() * 0.3;
        if (!prof.armsRaceAnnounced && prof.armor >= 12 && Skill.ARMS_RACE.unlockedGlobally(lvl)) {
            prof.armsRaceAnnounced = true;
            Msg.lore(p, Component.translatable("msg.zombieapokalypse.arms_race").withStyle(ChatFormatting.GOLD));
        }
        // Dein Zuhause: Bett/Spawnpunkt in der Naehe oder eine geschlossene Basis
        if (Skill.HOME_SIEGE.unlockedGlobally(lvl)) {
            BlockPos home = null;
            BlockPos spawn = p.getRespawnPosition();
            if (spawn != null && level.dimension().equals(p.getRespawnDimension()) && spawn.distSqr(pos) < 24 * 24) home = spawn;
            else if (enclosed) home = pos;
            if (home != null && prof.setHome(home, level.dimension()) && Config.MESSAGES.get()) {
                Msg.lore(p, Component.translatable("msg.zombieapokalypse.home_found").withStyle(ChatFormatting.DARK_RED));
                p.playNotifySound(SoundEvents.ZOMBIE_AMBIENT, SoundSource.HOSTILE, 0.8f, 0.4f);
            }
        }

        // Wegrennen
        if (p.isSprinting()) {
            Vec3 v = NoiseTracker.velocity(p.getUUID(), level.getGameTime());
            for (ZombieBrain b : SmartZombies.brainsIn(level, p.getBoundingBox().inflate(24))) {
                if (b.isHunting(p)) {
                    Vec3 away = p.position().subtract(b.mob.position()).normalize();
                    if (v.horizontalDistance() > 0.15 && v.normalize().dot(away) > 0.6) {
                        prof.add(Adapt.FLEE, 0.6);
                    }
                    break;
                }
            }
        }
        check(p, prof);
    }

    public static void playerPlaced(ServerPlayer p, BlockPos pos, BlockState state) {
        if (!NoiseTracker.isHunted(p.getUUID(), p.level().getGameTime())) return;
        PlayerProfile prof = profile(p);
        BlockPos feet = p.blockPosition();
        if (pos.getY() < p.getY() && pos.getX() == feet.getX() && pos.getZ() == feet.getZ()) {
            prof.add(Adapt.HEIGHT, 0.6);
        } else if (pos.getY() >= feet.getY() && pos.distSqr(feet) <= 25) {
            prof.add(Adapt.BASE, 0.25);
        }
        if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN) || state.getBlock().getExplosionResistance() >= 600) {
            prof.add(Adapt.BASE, 0.6);
        }
        check(p, prof);
    }

    public static void playerBroke(ServerPlayer p, BlockPos pos) {
        if (!NoiseTracker.isHunted(p.getUUID(), p.level().getGameTime())) return;
        if (pos.getY() < p.getY() - 0.5 && pos.distToCenterSqr(p.getX(), pos.getY() + 0.5, p.getZ()) < 2.5) {
            PlayerProfile prof = profile(p);
            prof.add(Adapt.UNDERGROUND, 0.4);
            check(p, prof);
        }
    }

    public static void pearlThrown(ServerPlayer p) {
        if (!NoiseTracker.isHunted(p.getUUID(), p.level().getGameTime())) return;
        PlayerProfile prof = profile(p);
        prof.add(Adapt.FLEE, 1.5);
        check(p, prof);
    }

    public static void bowShot(ServerPlayer p) {
        PlayerProfile prof = profile(p);
        prof.add(Adapt.RANGED, NoiseTracker.isHunted(p.getUUID(), p.level().getGameTime()) ? 0.35 : 0.1);
        check(p, prof);
    }

    /** Ein Zombie hat in deinen hochgehaltenen Schild geschlagen. */
    public static void shieldBlocked(ServerPlayer p) {
        PlayerProfile prof = profile(p);
        prof.add(Adapt.SHIELD, 0.35);
        check(p, prof);
    }

    /** Du hast wenig Leben oder isst gerade: die Zombies wittern Blut. */
    public static void bloodScent(ServerPlayer p) {
        if (!Config.MESSAGES.get()) return;
        long now = p.level().getGameTime();
        Long last = BLOOD_MSG.get(p.getUUID());
        if (last != null && now - last < 20L * 90) return;
        BLOOD_MSG.put(p.getUUID(), now);
        Msg.actionBar(p, Component.translatable("msg.zombieapokalypse.blood").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
    }

    /** Sterben an einer Stelle viele Zombies, wird sie zur Todeszone, die die anderen meiden. */
    private static void killzone(ServerLevel level, BlockPos pos, ServerPlayer p, PlayerProfile prof) {
        if (!Skill.AVOID_KILLZONES.unlockedGlobally(Evolution.level())) return;
        long now = level.getGameTime();
        while (!DEATHS.isEmpty() && now - DEATHS.peekFirst().tick() > 20L * 120) DEATHS.pollFirst();
        int near = 0;
        for (Death d : DEATHS) {
            if (d.dim().equals(level.dimension()) && d.pos().distSqr(pos) <= 9) near++;
        }
        DEATHS.addLast(new Death(level.dimension(), pos.immutable(), now));
        if (DEATHS.size() > 256) DEATHS.pollFirst();
        if (near < 2) return;
        DangerMemory.mark(level, pos, 1);
        prof.add(Adapt.TRAPS, 0.5);
        Long last = KILLZONE_MSG.get(p.getUUID());
        if (Config.MESSAGES.get() && (last == null || now - last > 20L * 600)) {
            KILLZONE_MSG.put(p.getUUID(), now);
            Msg.lore(p, Component.translatable("msg.zombieapokalypse.killzone").withStyle(ChatFormatting.GOLD));
        }
    }

    public static void enteredNether(ServerPlayer p, boolean hunted) {
        PlayerProfile prof = profile(p);
        prof.add(Adapt.NETHER, hunted ? 3.0 : 1.0);
        check(p, prof);
    }

    /** Meldet, wenn die Zombies etwas Neues ueber dich gelernt haben. */
    static void check(ServerPlayer p, PlayerProfile prof) {
        if (!Config.LEARNING.get()) return;
        double strength = Math.min(1.0, Evolution.level() / 6.0);
        for (Adapt a : Adapt.values()) {
            double w = prof.weight(a) * strength;
            int stage = w >= 0.62 ? 2 : (w >= 0.33 ? 1 : 0);
            if (stage > prof.announced(a)) {
                prof.setAnnounced(a, stage);
                Msg.lore(p, Component.translatable(a.key() + "." + stage).withStyle(ChatFormatting.GOLD));
                p.playNotifySound(SoundEvents.ZOMBIE_AMBIENT, SoundSource.HOSTILE, 0.7f, 0.5f);
            }
        }
    }
}
