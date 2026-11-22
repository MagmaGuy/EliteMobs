package com.magmaguy.elitemobs.api.classability;

/**
 * Execution handler of one registered ability. EliteMobs calls it on the server thread after the
 * player's input, class eligibility and resource balance have been checked.
 */
@FunctionalInterface
public interface ClassAbilityHandler {
    /**
     * Runs the ability. Throwing counts as {@link ClassAbilityCastResult#UNAVAILABLE}, is logged,
     * and cancels whatever the cast had scheduled.
     */
    ClassAbilityCastResult cast(ClassAbilityCast cast);
}
