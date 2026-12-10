package de.nacedev.zombieapokalypse.ai;

import java.util.Locale;

/**
 * Rollen innerhalb eines Zombie-Trupps.
 */
public enum Role {
    /** Graeber: baut Erze ab, graebt Tunnel. */
    MINER("⛏"),
    /** Baumeister: sammelt Bloecke, baut Saeulen, Bruecken und Portale. */
    BUILDER("▤"),
    /** Jaeger: schnellster Sprinter, flankiert, benutzt Boegen und Enderperlen. */
    HUNTER("»"),
    /** Sprengmeister: jagt Creeper fuer Schwarzpulver, craftet TNT, sprengt Waende. */
    DEMOLISHER("✹"),
    /** Schmied: schmilzt, craftet Ruestung und verteilt sie im Team. */
    SMITH("⚒"),
    /** Schildtraeger: schwere Ruestung, Schild, steht vorne. */
    GUARD("⛨");

    public final String icon;

    Role(String icon) {
        this.icon = icon;
    }

    public String key() {
        return "role.zombieapokalypse." + name().toLowerCase(Locale.ROOT);
    }

    public static Role byName(String name) {
        for (Role r : values()) {
            if (r.name().equalsIgnoreCase(name)) return r;
        }
        return null;
    }
}
