package de.nacedev.zombieapokalypse.core;

import de.nacedev.zombieapokalypse.ModTags;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class SmartZombies {
    private SmartZombies() {}

    public static boolean isSmartType(Entity e) {
        return e instanceof Zombie && e.getType().is(ModTags.SMART_ZOMBIES);
    }

    @Nullable
    public static ZombieBrain brain(@Nullable Entity e) {
        if (!(e instanceof Zombie)) return null;
        return e.getCapability(BrainCapability.BRAIN).resolve().orElse(null);
    }

    /** Aktive (nicht gestoerte) Gehirne im Bereich. */
    public static List<ZombieBrain> brainsIn(ServerLevel level, AABB box) {
        List<ZombieBrain> out = new ArrayList<>();
        for (Zombie z : level.getEntitiesOfClass(Zombie.class, box, SmartZombies::isSmartType)) {
            ZombieBrain b = brain(z);
            if (b != null && b.isActive()) out.add(b);
        }
        return out;
    }
}
