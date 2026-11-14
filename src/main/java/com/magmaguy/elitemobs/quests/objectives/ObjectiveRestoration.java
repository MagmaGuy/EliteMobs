package com.magmaguy.elitemobs.quests.objectives;

/**
 * Player-data persistence only: reads and restores objective state that has no public accessor, so saved quests
 * come back exactly as they were stored. Not part of the quest API.
 */
public final class ObjectiveRestoration {
    private ObjectiveRestoration() {
    }

    /** The objective name as stored on the objective, without a subclass recomputing it. */
    public static String storedName(Objective objective) {
        return objective.objectiveName;
    }

    public static void restoreProgress(Objective objective, int currentAmount, int targetAmount, boolean completed) {
        objective.currentAmount = currentAmount;
        objective.targetAmount = targetAmount;
        objective.objectiveCompleted = completed;
    }

    public static ArenaObjective arena(String objectiveName, String arenaFilename) {
        return new ArenaObjective(objectiveName, arenaFilename);
    }
}
