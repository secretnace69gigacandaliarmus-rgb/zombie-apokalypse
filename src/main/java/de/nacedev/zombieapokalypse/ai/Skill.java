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
    SMELT(4), SHIELD(4), PARKOUR(4), EXPLOIT_WEAKNESS(4),
    LOOT_CHESTS(5), TNT(5), HUNT_CREEPERS(5), BOWS(5), SHIELD_BREAKER(5), UNDERMINE(5), ARMS_RACE(5),
    WATER_BUCKET(6), USE_PORTALS(6), FLANK(6), BREAK_LIGHTS(6), PRESS_BUTTONS(6), STRAFE(6),
    DIAMONDS(7), BUILD_PORTALS(7), SILENT(7), AVOID_KILLZONES(7), PEARL_TRACKING(7),
    PEARLS(8), INTERCEPT(8), HOME_SIEGE(8);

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
            case SHIELD_BREAKER -> Config.SHIELD_BREAKER.get();
            case UNDERMINE -> Config.UNDERMINE.get() && Config.DIG.get();
            case PRESS_BUTTONS -> Config.PRESS_BUTTONS.get();
            case STRAFE -> Config.STRAFE.get();
            case SILENT -> Config.SILENT.get();
            case EXPLOIT_WEAKNESS -> Config.EXPLOIT_WEAKNESS.get();
            case AVOID_KILLZONES -> Config.AVOID_KILLZONES.get();
            case PEARL_TRACKING -> Config.PEARL_TRACKING.get();
            case HOME_SIEGE -> Config.HOME_SIEGE.get();
            case ARMS_RACE -> Config.ARMS_RACE.get() && Config.CRAFTING.get();
            default -> true;
        };
    }

    /** Ist die Faehigkeit gerade weltweit freigeschaltet (fuer Dinge ohne einzelnen Zombie)? */
    public boolean unlockedGlobally(int level) {
        return level >= minLevel && configEnabled();
    }

    public String key() {
        return "skill.zombieapokalypse." + name().toLowerCase(Locale.ROOT);
    }
}
