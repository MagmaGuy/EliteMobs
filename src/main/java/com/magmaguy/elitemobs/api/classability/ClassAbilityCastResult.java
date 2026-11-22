package com.magmaguy.elitemobs.api.classability;

/**
 * What a {@link ClassAbilityHandler} did with a cast. Only {@link #SUCCESS} spends the class
 * resource; every other value tells the player why nothing happened and costs nothing, so return a
 * failure before applying any effect.
 */
public enum ClassAbilityCastResult {
    /** The ability happened, or its tasks are scheduled. The resource cost is spent. */
    SUCCESS,
    /** No target the ability could act on. */
    NO_VALID_TARGET,
    /** Terrain is in the way. */
    PATH_BLOCKED,
    /** The ability cannot be used right now, for any other reason. */
    UNAVAILABLE
}
