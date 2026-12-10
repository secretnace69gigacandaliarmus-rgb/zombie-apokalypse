package de.nacedev.zombieapokalypse.world;

import de.nacedev.zombieapokalypse.Config;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pro Welt gespeichert: wie weit die Zombies entwickelt sind und was sie ueber jeden Spieler gelernt haben.
 */
public final class ApocalypseData extends SavedData {
    private static final String NAME = "zombieapokalypse";

    /** Spielminuten (mit Spielern online, plus Bonus fuer Kills/Tode). Alle {@code minutesPerLevel} Punkte eine Stufe. */
    public double points;
    public int levelOverride = -1;
    public int lastAnnouncedLevel;
    public long lastHordeDay = -1;
    private final Map<UUID, PlayerProfile> profiles = new HashMap<>();

    public static ApocalypseData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ApocalypseData::load, ApocalypseData::new, NAME);
    }

    public static ApocalypseData load(CompoundTag tag) {
        ApocalypseData d = new ApocalypseData();
        d.points = tag.getDouble("Points");
        d.levelOverride = tag.contains("LevelOverride") ? tag.getInt("LevelOverride") : -1;
        d.lastAnnouncedLevel = tag.getInt("LastAnnounced");
        d.lastHordeDay = tag.contains("LastHordeDay") ? tag.getLong("LastHordeDay") : -1;
        CompoundTag profiles = tag.getCompound("Profiles");
        for (String key : profiles.getAllKeys()) {
            try {
                d.profiles.put(UUID.fromString(key), PlayerProfile.load(profiles.getCompound(key)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putDouble("Points", points);
        tag.putInt("LevelOverride", levelOverride);
        tag.putInt("LastAnnounced", lastAnnouncedLevel);
        tag.putLong("LastHordeDay", lastHordeDay);
        CompoundTag p = new CompoundTag();
        profiles.forEach((id, prof) -> p.put(id.toString(), prof.save()));
        tag.put("Profiles", p);
        return tag;
    }

    public PlayerProfile profile(UUID id) {
        setDirty();
        return profiles.computeIfAbsent(id, k -> new PlayerProfile());
    }

    public PlayerProfile peekProfile(UUID id) {
        return profiles.get(id);
    }

    public void decayProfiles(double factor) {
        profiles.values().forEach(p -> p.decay(factor));
        setDirty();
    }

    public void resetAll() {
        points = 0;
        levelOverride = -1;
        lastAnnouncedLevel = 0;
        profiles.clear();
        setDirty();
    }

    public int level() {
        if (levelOverride > 0) return Math.min(levelOverride, 10);
        return computeLevel(points);
    }

    public static int minutesPerLevel() {
        return Math.max(1, Config.MINUTES_PER_LEVEL.get());
    }

    public static int computeLevel(double points) {
        long steps = (long) Math.floor(Math.max(0.0, points) / minutesPerLevel());
        long lvl = Config.START_LEVEL.get() + Math.min(steps, 20L);
        return (int) Math.max(1, Math.min(lvl, Config.MAX_LEVEL.get()));
    }

    /** Punkte (Minuten) bis zur naechsten Stufe oder -1. */
    public double minutesToNext() {
        if (levelOverride > 0) return -1;
        if (level() >= Config.MAX_LEVEL.get()) return -1;
        int per = minutesPerLevel();
        double into = Math.max(0.0, points) % per;
        return per - into;
    }

    /** 0..1: wie weit die aktuelle Stufe schon fortgeschritten ist. */
    public double levelProgress() {
        if (levelOverride > 0 || level() >= Config.MAX_LEVEL.get()) return 1.0;
        int per = minutesPerLevel();
        return (Math.max(0.0, points) % per) / per;
    }
}
