package com.magmaguy.elitemobs.advancedcombat.damage;

import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import com.magmaguy.elitemobs.combatsystem.LevelScaling;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassAbilityGearTest {

    @ParameterizedTest
    @CsvSource({"0,0", "4,0.12", "9,0.18", "25,0.30", "100,0.60"})
    void enchantmentCurveIsSixHundredthsPerSquareRootLevel(int levels, double bonus) {
        assertEquals(bonus, ClassAbilityGear.enchantmentBonus(levels), 1.0E-12D);
        assertEquals(1D + bonus, new ClassAbilityGear(30, levels, 1D).enchantmentMultiplier(), 1.0E-12D);
    }

    @Test
    void enchantmentCurveAlwaysGrowsAndIgnoresNegativeInput() {
        double previous = ClassAbilityGear.enchantmentBonus(0);
        for (int levels = 1; levels <= 600; levels++) {
            double bonus = ClassAbilityGear.enchantmentBonus(levels);
            assertTrue(bonus > previous, "bonus must grow at " + levels + " levels");
            previous = bonus;
        }
        assertEquals(0D, ClassAbilityGear.enchantmentBonus(-4));
        assertEquals(1D, new ClassAbilityGear(30, -4, 1D).enchantmentMultiplier());
    }

    @ParameterizedTest
    @CsvSource({"0,0.5", "15,0.75", "30,1.0", "34,1.10", "40,1.25", "60,1.25"})
    void weaponLevelFollowsTheWeaponHitCurveAgainstTheFormulaLevel(double weaponLevel, double adjustment) {
        assertEquals(adjustment, new ClassAbilityGear(weaponLevel, 0, 1D).multiplier(30), 1.0E-12D);
    }

    @Test
    void affinityAndEnchantmentsMultiplyTheWeaponCurve() {
        // Level 30 wand, Power 4 on it and Sharpness 3 on each armor piece: 16 levels, x1.24, class weapon x1.1.
        assertEquals(1.0D * 1.24D * 1.1D, new ClassAbilityGear(30, 16, 1.1D).multiplier(30), 1.0E-12D);
        assertEquals(0.5D * 0.8D, new ClassAbilityGear(0, 0, 0.8D).multiplier(30), 1.0E-12D);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 30, 60, 90})
    void neutralGearLeavesTheMatchedAbilityRatioUnchanged(int level) {
        ClassAbilityGear neutral = ClassAbilityGear.matched(level);
        assertEquals(1D, neutral.multiplier(level), 1.0E-12D);
        double eliteHealth = LevelScaling.calculateMobHealth(level, 0D);
        double ranked = 1.8D * AdvancedDamageScaling.classRankScale(level);
        double damage = AdvancedDamageScaling.combine(
                LevelScaling.calculateBaseDamageToElite(level),
                LevelScaling.calculateOffensiveSkillAdjustment(level, level),
                neutral.multiplier(level),
                ranked, 1D, 1D, 1D);
        assertEquals(ranked / LevelScaling.TARGET_HITS_TO_KILL_MOB, damage / eliteHealth, 1.0E-9D);
    }

    @Test
    void onlyAWeaponThatStillWorksGivesALevel() {
        assertEquals(40D, ClassAbilityGear.castWeaponLevel(true, false, 40D, 0));
        assertEquals(0D, ClassAbilityGear.castWeaponLevel(false, false, 40D, 0),
                "a held chestplate or other non-weapon counts as no weapon");
        assertEquals(0D, ClassAbilityGear.castWeaponLevel(true, true, 40D, 0),
                "a weapon on its last durability point counts as no weapon");
        assertEquals(30D, ClassAbilityGear.castWeaponLevel(true, false, 40D, 30),
                "dungeon level sync caps the weapon level");
        assertEquals(20D, ClassAbilityGear.castWeaponLevel(true, false, 20D, 30));
    }

    @Test
    void invalidRecordInputsFallBackToNeutralValues() {
        ClassAbilityGear gear = new ClassAbilityGear(Double.NaN, -3, -1D);
        assertEquals(0D, gear.weaponLevel());
        assertEquals(0, gear.damageEnchantmentLevels());
        assertEquals(1D, gear.affinityMultiplier());
    }

    /**
     * Deadeye at class level 100 against a level 100 boss with a 7.0 health multiplier (21 matched
     * hits): one cast with its guaranteed 1.5 crit, a mythic set (26.5 Sharpness and Power levels)
     * and a bow ten levels over is tuned to about 40% of the boss, affinity left out.
     */
    @Test
    void deadeyeTakesAboutFortyPercentOfASevenTimesBossInMythicGear() {
        double multiplier = BuiltInClassContent.abilityRegistry().require("deadeye.signature")
                .tuning().damageMultiplier();
        double mythicGear = 1.25D * (1D + ClassAbilityGear.enchantmentBonus(26.5D));
        double share = multiplier * AdvancedDamageScaling.classRankScale(100) * 1.5D * mythicGear / 21D;
        assertEquals(0.40D, share, 0.005D);
    }
}
