package de.nacedev.zombieapokalypse.world;

import de.nacedev.zombieapokalypse.Config;
import net.minecraft.nbt.CompoundTag;

import java.util.EnumMap;

/**
 * Was die Zombies ueber die Spielweise eines Spielers gelernt haben.
 */
public final class PlayerProfile {
    private final EnumMap<Adapt, Double> evidence = new EnumMap<>(Adapt.class);
    private final EnumMap<Adapt, Integer> announced = new EnumMap<>(Adapt.class);
    public int zombieKills;
    public int deathsByZombies;

    public void add(Adapt a, double amount) {
        if (!Config.LEARNING.get()) return;
        evidence.merge(a, amount * Config.LEARNING_SPEED.get(), Double::sum);
    }

    public double raw(Adapt a) {
        return evidence.getOrDefault(a, 0.0);
    }

    /** 0..1: wie stark diese Spielweise ausgepraegt ist. */
    public double weight(Adapt a) {
        double e = raw(a);
        return e / (e + 12.0);
    }

    public void decay(double factor) {
        evidence.replaceAll((k, v) -> v * factor);
    }

    public int announced(Adapt a) {
        return announced.getOrDefault(a, 0);
    }

    public void setAnnounced(Adapt a, int stage) {
        announced.put(a, stage);
    }

    public void reset() {
        evidence.clear();
        announced.clear();
        zombieKills = 0;
        deathsByZombies = 0;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        CompoundTag ev = new CompoundTag();
        evidence.forEach((k, v) -> ev.putDouble(k.name(), v));
        tag.put("Evidence", ev);
        CompoundTag an = new CompoundTag();
        announced.forEach((k, v) -> an.putInt(k.name(), v));
        tag.put("Announced", an);
        tag.putInt("Kills", zombieKills);
        tag.putInt("Deaths", deathsByZombies);
        return tag;
    }

    public static PlayerProfile load(CompoundTag tag) {
        PlayerProfile p = new PlayerProfile();
        CompoundTag ev = tag.getCompound("Evidence");
        CompoundTag an = tag.getCompound("Announced");
        for (Adapt a : Adapt.values()) {
            if (ev.contains(a.name())) p.evidence.put(a, ev.getDouble(a.name()));
            if (an.contains(a.name())) p.announced.put(a, an.getInt(a.name()));
        }
        p.zombieKills = tag.getInt("Kills");
        p.deathsByZombies = tag.getInt("Deaths");
        return p;
    }
}
