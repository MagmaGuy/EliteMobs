package com.magmaguy.elitemobs.advancedcombat.abilities;

public enum AbilityFamily {
    MOUNTED_CHARGE,
    BALLISTIC_LEAP,
    SAFE_DASH,
    SAFE_BLINK,
    ALLY_FLIGHT,
    INSTANT,
    PROJECTILE,
    SUMMON,
    ZONE,
    /** An addon ability bound over a form slot; its handler is the whole behavior. Never built-in. */
    CUSTOM
}
