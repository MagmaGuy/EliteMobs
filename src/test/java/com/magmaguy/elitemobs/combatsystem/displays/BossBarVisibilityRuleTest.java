package com.magmaguy.elitemobs.combatsystem.displays;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pins the per-boss showBossBar field against the health multiplier rule it overrides. */
class BossBarVisibilityRuleTest {

    @Test
    void unsetKeepsTheHealthMultiplierRule() {
        assertTrue(BossHealthDisplay.showsBossBar(true, null, 3.0, 1.0));
        assertFalse(BossHealthDisplay.showsBossBar(true, null, 1.0, 1.0));
    }

    @Test
    void trueShowsABarForALowMultiplierBoss() {
        assertTrue(BossHealthDisplay.showsBossBar(true, true, 1.0, 1.0));
    }

    @Test
    void falseHidesTheBarOfAHighMultiplierBoss() {
        assertFalse(BossHealthDisplay.showsBossBar(true, false, 20.0, 1.0));
    }

    @Test
    void theServerSwitchStillTurnsEveryBarOff() {
        assertFalse(BossHealthDisplay.showsBossBar(false, true, 20.0, 1.0));
        assertFalse(BossHealthDisplay.showsBossBar(false, null, 20.0, 1.0));
    }
}
