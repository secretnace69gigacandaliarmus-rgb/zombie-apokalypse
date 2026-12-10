package de.nacedev.zombieapokalypse.ai;

import de.nacedev.zombieapokalypse.Config;

import java.util.Locale;

/**
 * Faehigkeiten, die mit steigender Intelligenz-Stufe freigeschaltet werden.
 */
public enum Skill {
    SPRINT(1), OPEN_DOORS(1), PICKUP(1),
    DIG(2), CLIMB(2), HEARING(2),
    BUILD(3), TRACKING(3), CRAFT(3), TEAM_GEAR(3), CRITS(3),
    SMELT(4), SHIELD(4), PARKOUR(4),
    LOOT_CHESTS(5), TNT(5), HUNT_CREEPERS(5), BOWS(5),
    WATER_BUCKET(6), USE_PORTALS(6), FLANK(6), BREAK_LIGHTS(6),
    DIAMONDS(7), BUILD_PORTALS(7),
    PEARLS(8), INTERCEPT(8);

    public final int minLevel;

    Skill(int minLevel) {
        this.minLevel = minLevel;
    }

    public boolean configEnabled() {
        return switch (this) {
            case SPRINT -> Config.SPRINT.get();
            case DIG -> Config.DIG.get();
            case CLIMB -> Config.CLIMB.get();
            case BUILD -> Config.BUILD.get();
            case PARKOUR -> Config.PARKOUR.get();
            case CRAFT, SMELT, TEAM_GEAR, DIAMONDS -> Config.CRAFTING.get();
            case TNT, HUNT_CREEPERS -> Config.TNT.get();
            case SHIELD -> Config.SHIELDS.get();
            case BOWS -> Config.BOWS.get();
            case PEARLS -> Config.PEARLS.get();
            case WATER_BUCKET -> Config.WATER_BUCKET.get();
            case USE_PORTALS -> Config.PORTALS.get();
            case BUILD_PORTALS -> Config.PORTALS.get() && Config.BUILD_PORTALS.get();
            case LOOT_CHESTS -> Config.LOOT_CHESTS.get();
            case BREAK_LIGHTS -> Config.BREAK_LIGHTS.get();
            default -> true;
        };
    }

    public String key() {
        return "skill.zombieapokalypse." + name().toLowerCase(Locale.ROOT);
    }
}
