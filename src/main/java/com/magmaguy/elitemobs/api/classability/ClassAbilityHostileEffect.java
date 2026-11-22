package com.magmaguy.elitemobs.api.classability;

/**
 * Kinds of hostile effect, other than damage, that a custom ability asks EliteMobs to authorize
 * with {@link ClassAbilityCast#authorizeEffect} before applying the effect itself.
 */
public enum ClassAbilityHostileEffect {
    KNOCKBACK,
    PULL,
    LAUNCH,
    SLOW,
    WEAKEN,
    GLOW,
    ROOT,
    FEAR,
    INTERRUPT,
    BURN
}
