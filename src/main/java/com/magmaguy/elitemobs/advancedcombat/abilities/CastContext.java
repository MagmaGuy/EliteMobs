package com.magmaguy.elitemobs.advancedcombat.abilities;

import com.magmaguy.elitemobs.advancedcombat.damage.ClassAbilityGear;

import java.util.Objects;

/**
 * What one cast keeps from the moment it started: the effective class level and the caster's gear.
 * It travels with the cast's scheduled work, so a zone that outlives its cast, or overlaps the
 * next one, still deals the damage its own cast was cast with.
 */
record CastContext(int effectiveLevel, ClassAbilityGear gear) {
    CastContext {
        Objects.requireNonNull(gear, "gear");
    }
}
