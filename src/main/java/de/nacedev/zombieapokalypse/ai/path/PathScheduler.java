package de.nacedev.zombieapokalypse.ai.path;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ZombieApokalypse;

import java.util.ArrayDeque;

/**
 * Verteilt die Rechenzeit fuer Wegsuchen fair auf alle Zombies (pro Tick ein festes Budget),
 * damit auch hundert Zombies den Server nicht ausbremsen.
 */
public final class PathScheduler {
    private PathScheduler() {}

    public static final class Job {
        private final TacticalPathfinder finder;
        private final long created;
        private boolean cancelled;
        private boolean done;
        private TacticalPathfinder.Result result;

        Job(TacticalPathfinder finder, long created) {
            this.finder = finder;
            this.created = created;
        }

        public boolean isDone() {
            return done;
        }

        public TacticalPathfinder.Result result() {
            return result;
        }

        public void cancel() {
            cancelled = true;
        }
    }

    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();
    private static int errors;

    public static Job submit(TacticalPathfinder finder, long now) {
        Job j = new Job(finder, now);
        QUEUE.addLast(j);
        return j;
    }

    public static void tick(long now) {
        int budget = Config.PATH_NODES_PER_TICK.get();
        int guard = 0;
        while (budget > 0 && !QUEUE.isEmpty() && guard++ < 128) {
            Job j = QUEUE.peekFirst();
            if (j.cancelled || now - j.created > 600) {
                QUEUE.pollFirst();
                j.done = true;
                j.result = null;
                continue;
            }
            int used;
            try {
                used = j.finder.step(budget);
            } catch (Throwable t) {
                if (errors++ < 5) ZombieApokalypse.LOGGER.error("Fehler in der Zombie-Wegsuche", t);
                QUEUE.pollFirst();
                j.done = true;
                j.result = null;
                continue;
            }
            budget -= Math.max(1, used);
            if (j.finder.finished()) {
                QUEUE.pollFirst();
                j.result = j.finder.result();
                j.done = true;
            }
        }
    }

    public static int queued() {
        return QUEUE.size();
    }

    public static void clear() {
        QUEUE.clear();
    }
}
