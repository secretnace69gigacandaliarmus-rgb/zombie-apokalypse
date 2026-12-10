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

    /** Minuten (mit Spielern online), ab denen die Zombies jeweils eine Stufe aufsteigen. */
    public static final int[] THRESHOLDS = {20, 40, 60, 90, 120, 160, 200, 250, 300};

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

    public static int computeLevel(double points) {
        int lvl = Config.START_LEVEL.get();
        for (int t : THRESHOLDS) {
            if (points >= t) lvl++;
        }
        return Math.max(1, Math.min(lvl, Config.MAX_LEVEL.get()));
    }

    /** Minuten bis zur naechsten Stufe oder -1. */
    public double minutesToNext() {
        if (levelOverride > 0) return -1;
        if (level() >= Config.MAX_LEVEL.get()) return -1;
        for (int t : THRESHOLDS) {
            if (points < t) return t - points;
        }
        return -1;
    }
}
