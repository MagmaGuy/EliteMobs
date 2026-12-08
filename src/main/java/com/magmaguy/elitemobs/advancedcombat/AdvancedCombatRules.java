package com.magmaguy.elitemobs.advancedcombat;

/** Fixed, versioned balance baseline for the advanced phase. */
public final class AdvancedCombatRules {

    public static final double VANILLA_BASE_MAX_HEALTH = 20D;
    public static final double ADVANCED_BASE_MAX_HEALTH = 50D;
    /**
     * Health restored per saturation point of an eaten item. Food is eaten at its vanilla speed;
     * this was 1 while the mode doubled the eating time, so health per second spent eating is the
     * same as it was.
     */
    public static final double FOOD_SATURATION_TO_HEALTH = 0.5D;
    /** Health restored by one cake slice, which has no eating time. */
    public static final double CAKE_SLICE_HEALTH = 0.4D;
    public static final double OUT_OF_COMBAT_HEAL_FRACTION_PER_SECOND = 0.01D;
    /** Held one point short of full, so the client and the server both allow eating. */
    public static final int FOOD_LEVEL = 19;
    /** Hunger handed back to vanilla when no earlier value is known. */
    public static final int VANILLA_FULL_FOOD_LEVEL = 20;
    public static final int RECONCILIATION_INTERVAL_TICKS = 20;
    public static final long COMBAT_TIMEOUT_TICKS = 20L * 20L;

    private AdvancedCombatRules() {
    }

    public static double maxHealthFlatIncrease() {
        return ADVANCED_BASE_MAX_HEALTH - VANILLA_BASE_MAX_HEALTH;
    }

    public static double advancedMaximumHealth(double ordinaryMaximumHealth) {
        return ordinaryMaximumHealth + maxHealthFlatIncrease();
    }

    public static double ordinaryMaximumHealth(double advancedMaximumHealth) {
        return Math.max(1D, advancedMaximumHealth - maxHealthFlatIncrease());
    }
}
