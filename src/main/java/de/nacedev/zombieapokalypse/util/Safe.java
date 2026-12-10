package de.nacedev.zombieapokalypse.util;

import de.nacedev.zombieapokalypse.ZombieApokalypse;

/**
 * Faengt Fehler in Ereignissen ab, damit die Mod niemals das Spiel zum Absturz bringt.
 */
public final class Safe {
    private Safe() {}

    private static int logged;

    public static void run(String what, Runnable r) {
        try {
            r.run();
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Throwable t) {
            if (logged++ < 20) ZombieApokalypse.LOGGER.error("Zombie Apokalypse: Fehler bei '{}' wurde abgefangen", what, t);
        }
    }
}
