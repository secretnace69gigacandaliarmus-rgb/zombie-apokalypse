package de.nacedev.zombieapokalypse.ai;

import java.util.Locale;

/**
 * Was ein Zombie gerade tut (fuer /apokalypse debug und fuer den Trupp).
 */
public enum Intent {
    IDLE, WANDER, FOLLOW, STALK, CHASE, ATTACK, DIG_TO, BUILD_UP, CLIMB, BRIDGE, TRACK, INVESTIGATE,
    GATHER, MINE_ORE, CHOP_WOOD, DIG_BLOCKS, SMELT, CRAFT, DELIVER, RAID, PORTAL, BUILD_PORTAL,
    BREACH, FLEE, RETREAT, EAT, SNIPE, SCAVENGE, HUNT_CREEPER, HUNT_ANIMAL, BREAK_LIGHT,
    UNDERMINE, PRESS_BUTTON, SIEGE, SNEAK, BREAK_SHIELD;

    public String key() {
        return "intent.zombieapokalypse." + name().toLowerCase(Locale.ROOT);
    }
}
