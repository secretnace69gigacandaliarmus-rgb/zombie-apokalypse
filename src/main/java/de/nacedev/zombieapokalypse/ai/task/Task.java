package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ai.ZombieBrain;

/**
 * Eine Aufgabe, die ein Zombie ueber mehrere Ticks ausfuehrt.
 */
public abstract class Task {
    public enum Status { RUNNING, SUCCESS, FAILED }

    public enum Kind {
        RETREAT(90), HUNT(80), PORTAL(75), INVESTIGATE(60), DELIVER(40), CRAFT(38), SMELT(37),
        RAID(33), GATHER(30), SCAVENGE(25), WANDER(10);

        public final int priority;

        Kind(int priority) {
            this.priority = priority;
        }

        public boolean isAlert() {
            return priority >= 60;
        }
    }

    protected final ZombieBrain b;
    protected int ticks;

    protected Task(ZombieBrain b) {
        this.b = b;
    }

    public abstract Kind kind();

    public void start() {}

    public final Status run() {
        ticks++;
        return tick();
    }

    protected abstract Status tick();

    public void stop() {}

    /** Darf von gleichrangigen Entscheidungen unterbrochen werden? */
    public boolean isCritical() {
        return false;
    }
}
