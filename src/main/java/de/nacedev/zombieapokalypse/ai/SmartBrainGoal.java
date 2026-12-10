package de.nacedev.zombieapokalypse.ai;

import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * Haengt das Zombie-Gehirn in die normale Minecraft-KI ein (hoechste Prioritaet fuer Bewegung und Blick).
 */
public final class SmartBrainGoal extends Goal {
    private final ZombieBrain brain;

    public SmartBrainGoal(ZombieBrain brain) {
        this.brain = brain;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return brain.isActive() && !brain.mob.isPassenger();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        brain.tick();
    }

    @Override
    public void stop() {
        brain.onGoalStop();
    }
}
