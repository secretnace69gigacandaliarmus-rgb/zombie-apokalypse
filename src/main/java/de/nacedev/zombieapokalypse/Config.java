package de.nacedev.zombieapokalypse;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Einstellungen. Datei: config/zombieapokalypse-common.toml
 */
public final class Config {
    private Config() {}

    public static final ForgeConfigSpec SPEC;

    // Entwicklung & Lernen
    public static final ForgeConfigSpec.IntValue START_LEVEL;
    public static final ForgeConfigSpec.IntValue MAX_LEVEL;
    public static final ForgeConfigSpec.IntValue MINUTES_PER_LEVEL;
    public static final ForgeConfigSpec.BooleanValue SHOW_TIMER;
    public static final ForgeConfigSpec.DoubleValue EVOLUTION_SPEED;
    public static final ForgeConfigSpec.BooleanValue LEARNING;
    public static final ForgeConfigSpec.DoubleValue LEARNING_SPEED;
    public static final ForgeConfigSpec.BooleanValue MESSAGES;

    // Faehigkeiten
    public static final ForgeConfigSpec.BooleanValue SPRINT;
    public static final ForgeConfigSpec.BooleanValue DIG;
    public static final ForgeConfigSpec.BooleanValue CLIMB;
    public static final ForgeConfigSpec.BooleanValue BUILD;
    public static final ForgeConfigSpec.BooleanValue PARKOUR;
    public static final ForgeConfigSpec.BooleanValue CRAFTING;
    public static final ForgeConfigSpec.BooleanValue TNT;
    public static final ForgeConfigSpec.BooleanValue SHIELDS;
    public static final ForgeConfigSpec.BooleanValue BOWS;
    public static final ForgeConfigSpec.BooleanValue PEARLS;
    public static final ForgeConfigSpec.BooleanValue WATER_BUCKET;
    public static final ForgeConfigSpec.BooleanValue PORTALS;
    public static final ForgeConfigSpec.BooleanValue BUILD_PORTALS;
    public static final ForgeConfigSpec.BooleanValue LOOT_CHESTS;
    public static final ForgeConfigSpec.BooleanValue BREAK_LIGHTS;
    public static final ForgeConfigSpec.BooleanValue PLACE_WORKSTATIONS;
    public static final ForgeConfigSpec.BooleanValue SHIELD_BREAKER;
    public static final ForgeConfigSpec.BooleanValue UNDERMINE;
    public static final ForgeConfigSpec.BooleanValue PRESS_BUTTONS;
    public static final ForgeConfigSpec.BooleanValue STRAFE;
    public static final ForgeConfigSpec.BooleanValue SILENT;
    public static final ForgeConfigSpec.BooleanValue EXPLOIT_WEAKNESS;
    public static final ForgeConfigSpec.BooleanValue AVOID_KILLZONES;
    public static final ForgeConfigSpec.BooleanValue PEARL_TRACKING;
    public static final ForgeConfigSpec.BooleanValue HOME_SIEGE;
    public static final ForgeConfigSpec.BooleanValue ARMS_RACE;
    public static final ForgeConfigSpec.DoubleValue SPEED_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue DIG_SPEED_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue MAX_BREAK_SECONDS;
    public static final ForgeConfigSpec.IntValue SMELT_SECONDS_PER_ITEM;

    // Apokalypse
    public static final ForgeConfigSpec.BooleanValue BURN_IN_SUN;
    public static final ForgeConfigSpec.BooleanValue EXTRA_SPAWNS;
    public static final ForgeConfigSpec.BooleanValue DAY_SPAWNS;
    public static final ForgeConfigSpec.IntValue ZOMBIES_PER_PLAYER;
    public static final ForgeConfigSpec.BooleanValue HORDE_NIGHTS;
    public static final ForgeConfigSpec.IntValue HORDE_NIGHT_INTERVAL;
    public static final ForgeConfigSpec.IntValue HORDE_NIGHT_ZOMBIES;
    public static final ForgeConfigSpec.BooleanValue DROP_INVENTORY;
    public static final ForgeConfigSpec.IntValue MAX_SMART_ZOMBIES;

    // Leistung
    public static final ForgeConfigSpec.IntValue PATH_MAX_NODES;
    public static final ForgeConfigSpec.IntValue PATH_NODES_PER_TICK;
    public static final ForgeConfigSpec.IntValue SCAN_SECTIONS_PER_TICK;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Entwicklung: Je mehr Zeit vergeht, desto schlauer werden die Zombies (Stufe 1-10).",
                "Stufe 3: graben, klettern, Saeulen/Bruecken bauen, Werkzeug craften",
                "Stufe 4: Eisen schmelzen, Schilde, Schwaechen ausnutzen",
                "Stufe 5: TNT, Truhen pluendern, Boegen, Creeper jagen, Aexte gegen Schilde, Tuerme einreissen, Wettruesten",
                "Stufe 6: Nether-Portale benutzen, Wassereimer-Trick, Flanken, Knoepfe/Hebel druecken, PvP-Ausweichen",
                "Stufe 7: Diamanten, eigene Portale bauen, lautlos anschleichen, Engpaesse meiden, Enderperlen verfolgen",
                "Stufe 8+: Enderperlen werfen, Weg abschneiden, deine Basis belagern").push("evolution");
        START_LEVEL = b.comment("Mit welcher Intelligenz-Stufe die Zombies starten")
                .defineInRange("startLevel", 3, 1, 10);
        MAX_LEVEL = b.comment("Hoechste Stufe, die die Zombies erreichen koennen")
                .defineInRange("maxLevel", 10, 1, 10);
        MINUTES_PER_LEVEL = b.comment("Timer: Alle wie viele Minuten Spielzeit die Zombies eine Stufe schlauer werden.",
                        "Im Spiel aenderbar mit /apokalypse timer <minuten>")
                .defineInRange("minutesPerLevel", 30, 1, 600);
        SHOW_TIMER = b.comment("Timer oben am Bildschirm anzeigen (Leiste mit Countdown bis zur naechsten Stufe).",
                        "Im Spiel: /apokalypse timer an | aus")
                .define("showTimer", true);
        EVOLUTION_SPEED = b.comment("Zusaetzlicher Faktor fuer den Timer (1 = normal, 2 = doppelt so schnell, 0 = Timer angehalten)")
                .defineInRange("evolutionSpeed", 1.0, 0.0, 20.0);
        LEARNING = b.comment("Zombies passen sich deiner Spielweise an (Bogen, Verstecken unter der Erde, Tuerme, Basen, Weglaufen ...)")
                .define("learning", true);
        LEARNING_SPEED = b.comment("Wie schnell sie deine Spielweise lernen")
                .defineInRange("learningSpeed", 1.0, 0.0, 10.0);
        MESSAGES = b.comment("Chat-Nachrichten, wenn die Zombies etwas Neues lernen oder eine Stufe aufsteigen")
                .define("messages", true);
        b.pop();

        b.comment("Faehigkeiten der Zombies (werden je nach Stufe freigeschaltet)").push("abilities");
        SPRINT = b.define("sprint", true);
        DIG = b.comment("Bloecke abbauen / sich zu dir durchgraben").define("dig", true);
        CLIMB = b.comment("Waende hochklettern").define("climbWalls", true);
        BUILD = b.comment("Saeulen, Treppen und Bruecken bauen").define("buildUp", true);
        PARKOUR = b.comment("Mit Sprint-Spruengen ueber Luecken springen").define("parkour", true);
        CRAFTING = b.comment("Erze abbauen, schmelzen, Werkzeug/Ruestung craften und das Team ausruesten").define("crafting", true);
        TNT = b.comment("TNT craften und damit Waende sprengen").define("tnt", true);
        SHIELDS = b.define("shields", true);
        BOWS = b.comment("Gefundene Boegen und Pfeile benutzen").define("bows", true);
        PEARLS = b.comment("Enderperlen werfen").define("enderPearls", true);
        WATER_BUCKET = b.comment("Wassereimer-Trick bei Stuerzen").define("waterBucket", true);
        PORTALS = b.comment("Dir durch Nether-Portale folgen").define("followThroughPortals", true);
        BUILD_PORTALS = b.comment("Eigene Nether-Portale bauen und entzuenden").define("buildPortals", true);
        LOOT_CHESTS = b.comment("Truhen pluendern, um sich auszuruesten").define("lootChests", true);
        BREAK_LIGHTS = b.comment("Fackeln/Laternen zerstoeren, damit es dunkel wird").define("breakLights", true);
        PLACE_WORKSTATIONS = b.comment("Werkbank und Ofen kurz aufstellen (sonst unsichtbar craften)").define("placeWorkstations", true);
        SHIELD_BREAKER = b.comment("Mit Aexten deinen Schild ausschalten, wenn du blockst").define("shieldBreaker", true);
        UNDERMINE = b.comment("Dir den Block unter den Fuessen wegschlagen (Tuerme und Saeulen einreissen)").define("undermine", true);
        PRESS_BUTTONS = b.comment("Knoepfe und Hebel druecken, um Eisentueren zu oeffnen").define("pressButtons", true);
        STRAFE = b.comment("Im Nahkampf seitlich ausweichen und Abstand halten wie ein PvP-Spieler").define("pvpStrafe", true);
        SILENT = b.comment("Lautlos anschleichen, solange du nicht hinsiehst").define("silentStalking", true);
        EXPLOIT_WEAKNESS = b.comment("Wenig Leben oder beim Essen: Die Zombies wittern Blut und greifen sofort an").define("exploitWeakness", true);
        AVOID_KILLZONES = b.comment("Stellen meiden, an denen du viele Zombies getoetet hast (Engpaesse, Fallen)").define("avoidKillzones", true);
        PEARL_TRACKING = b.comment("Sehen, wo deine Enderperle landet, und dir dorthin folgen").define("pearlTracking", true);
        HOME_SIEGE = b.comment("Sich merken, wo du wohnst, und deine Basis belagern").define("siegeHome", true);
        ARMS_RACE = b.comment("Wettruesten: Traegst du starke Ruestung, holen sie sich frueher Diamanten").define("armsRace", true);
        SPEED_MULTIPLIER = b.comment("Laufgeschwindigkeit beim Jagen (1 = etwa so schnell wie ein Spieler auf hoher Stufe)")
                .defineInRange("speedMultiplier", 1.0, 0.3, 3.0);
        DIG_SPEED_MULTIPLIER = b.comment("Abbaugeschwindigkeit im Vergleich zu einem Spieler mit dem gleichen Werkzeug")
                .defineInRange("digSpeedMultiplier", 1.0, 0.1, 10.0);
        MAX_BREAK_SECONDS = b.comment("Bloecke, deren Abbau laenger dauern wuerde, werden umgangen")
                .defineInRange("maxBreakSeconds", 20, 1, 600);
        SMELT_SECONDS_PER_ITEM = b.comment("Wie lange ein Zombie pro Erz im Ofen braucht")
                .defineInRange("smeltSecondsPerItem", 4, 1, 60);
        b.pop();

        b.comment("Apokalypse").push("apocalypse");
        BURN_IN_SUN = b.comment("Verbrennen die schlauen Zombies im Sonnenlicht? (Apokalypse: nein)")
                .define("burnInSun", false);
        EXTRA_SPAWNS = b.comment("Zusaetzliche Zombie-Gruppen um Spieler herum spawnen")
                .define("extraSpawns", true);
        DAY_SPAWNS = b.comment("Zusaetzliche Zombies auch tagsueber (nur an Stellen ohne Fackellicht)")
                .define("daySpawns", true);
        ZOMBIES_PER_PLAYER = b.comment("Wie viele schlaue Zombies ungefaehr um jeden Spieler unterwegs sein sollen (steigt mit der Stufe)")
                .defineInRange("zombiesPerPlayer", 10, 0, 200);
        HORDE_NIGHTS = b.comment("Hordennaechte: riesige Horden, die genau wissen, wo du bist")
                .define("hordeNights", true);
        HORDE_NIGHT_INTERVAL = b.comment("Alle wie viele Tage eine Hordennacht kommt")
                .defineInRange("hordeNightInterval", 7, 1, 100);
        HORDE_NIGHT_ZOMBIES = b.comment("Zombies pro Spieler in einer Hordennacht")
                .defineInRange("hordeNightZombies", 35, 1, 300);
        DROP_INVENTORY = b.comment("Zombies lassen beim Tod alles fallen, was sie gesammelt/gecraftet haben")
                .define("dropInventory", true);
        MAX_SMART_ZOMBIES = b.comment("Leistungsbremse: maximal so viele schlaue Zombies gleichzeitig (der Rest verhaelt sich normal)")
                .defineInRange("maxSmartZombies", 200, 1, 5000);
        b.pop();

        b.comment("Leistung").push("performance");
        PATH_MAX_NODES = b.comment("Maximale Rechenschritte pro Wegsuche (Graben/Bauen/Klettern)")
                .defineInRange("pathMaxNodes", 6000, 500, 100000);
        PATH_NODES_PER_TICK = b.comment("Rechenschritte fuer Wegsuchen pro Tick fuer alle Zombies zusammen")
                .defineInRange("pathNodesPerTick", 3000, 200, 100000);
        SCAN_SECTIONS_PER_TICK = b.comment("Wie viele 16x16x16-Bereiche pro Tick nach Erzen durchsucht werden")
                .defineInRange("scanSectionsPerTick", 2, 0, 64);
        b.pop();

        SPEC = b.build();
    }
}
