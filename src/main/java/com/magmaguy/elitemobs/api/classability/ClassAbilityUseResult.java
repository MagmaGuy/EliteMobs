package com.magmaguy.elitemobs.api.classability;

/**
 * Outcome of {@link EliteClassAbilityService#castAbility}: the ability was cast, or why it was not. Only
 * {@link #CAST} spent the class resource.
 */
public enum ClassAbilityUseResult {
    /** The ability fired and its resource cost was spent. */
    CAST,
    /** The [Beta] Advanced Combat System is not running on this server. */
    ADVANCED_COMBAT_DISABLED,
    /** The player is offline or dead. */
    PLAYER_UNAVAILABLE,
    /** The player has no active class, or their class data has not loaded yet. */
    NO_CLASS,
    /**
     * Class abilities cannot be used where the player is: outside EliteMobs content without class controls turned
     * on ({@code /em class controls}), as for the player's own inputs.
     */
    NOT_ALLOWED_HERE,
    /** The player is riding a flight path. */
    IN_TRANSIT,
    /** The player does not have enough of their class resource for this ability. */
    NOT_ENOUGH_RESOURCE,
    /** The ability found nothing it could act on, such as no elite in reach. */
    NO_VALID_TARGET,
    /** Terrain is in the way, or the destination is unsafe. */
    PATH_BLOCKED,
    /** The ability could not be used for any other reason. */
    UNAVAILABLE;

    /** Whether the ability fired. */
    public boolean cast() {
        return this == CAST;
    }
}
