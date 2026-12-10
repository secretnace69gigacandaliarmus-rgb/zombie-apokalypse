package de.nacedev.zombieapokalypse.world;

import java.util.Locale;

/**
 * Spielweisen, an die sich die Zombies anpassen.
 */
public enum Adapt {
    /** Du kaempfst mit Bogen/Armbrust -> Schilde, Zickzack, Pfeile einsammeln und zurueckschiessen. */
    RANGED,
    /** Du kaempfst im Nahkampf -> Gruppenangriffe, schwere Ruestung, Schilde, Krits. */
    MELEE,
    /** Du versteckst dich unter der Erde -> mehr Graeber, besseres Gehoer, schnelleres Graben. */
    UNDERGROUND,
    /** Du verschanzt dich auf Tuermen -> Baumeister, Bloecke sammeln, schneller klettern, Boegen. */
    HEIGHT,
    /** Du baust Basen mit Mauern -> Sprengmeister, TNT, Lichter zerstoeren, Belagerung. */
    BASE,
    /** Du rennst weg -> schneller sprinten, Weg abschneiden, Enderperlen. */
    FLEE,
    /** Du baust Fallen -> Gefahrenstellen meiden, Wassereimer. */
    TRAPS,
    /** Du fliehst in den Nether -> Obsidian und Feuerzeuge sammeln. */
    NETHER,
    /** Du fliehst ins Wasser -> Bruecken bauen, schneller schwimmen. */
    WATER,
    /** Du blockst mit dem Schild -> Aexte, die deinen Schild ausschalten. */
    SHIELD;

    public String key() {
        return "adapt.zombieapokalypse." + name().toLowerCase(Locale.ROOT);
    }
}
