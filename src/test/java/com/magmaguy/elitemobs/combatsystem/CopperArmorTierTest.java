package com.magmaguy.elitemobs.combatsystem;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Elite armor without a material tier counts as no armor at all, so copper needs one like every other set. */
class CopperArmorTierTest {
    @Test
    void copperArmorSharesTheTierOfGold() {
        for (String piece : new String[]{"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"})
            assertEquals(CombatSystem.getMaterialTier(Material.valueOf("GOLDEN_" + piece)),
                    CombatSystem.getMaterialTier(Material.valueOf("COPPER_" + piece)));
        assertEquals(0, CombatSystem.getMaterialTier(Material.COPPER_INGOT));
    }
}
