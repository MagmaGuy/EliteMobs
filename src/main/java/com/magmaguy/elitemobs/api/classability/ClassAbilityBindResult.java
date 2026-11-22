package com.magmaguy.elitemobs.api.classability;

/** Outcome of {@link EliteClassAbilityService#bind}. */
public enum ClassAbilityBindResult {
    /** The slot now casts the ability. A previous binding of the same owner was replaced. */
    BOUND,
    /** The owner has no registered ability under that key. Nothing changed. */
    UNKNOWN_ABILITY,
    /** EliteMobs has no class form with that id. Nothing changed. */
    UNKNOWN_FORM,
    /** Another plugin already overrides that slot of that form. Nothing changed. */
    SLOT_OWNED_BY_ANOTHER_PLUGIN;

    public boolean bound() {
        return this == BOUND;
    }
}
