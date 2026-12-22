package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.config.MobCombatSettingsConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.items.ClassLootCoverage;
import org.bukkit.Material;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** An Ender Dragon boss ends after its death animation, without an EntityDeathEvent. */
class DragonBossDeathTest {
    private CustomBossEntity boss;

    @BeforeEach
    void open() {
        MockBukkit.mock();
        boss = mock(CustomBossEntity.class);
        boss.customBossesConfigFields = mock(CustomBossesConfigFields.class);
    }

    @AfterEach void close() { MockBukkit.unmock(); }

    @Test
    void aDragonWithoutVanillaLootDiesWithoutAnError() {
        assertDoesNotThrow(() -> die(null));
    }

    @Test
    void otherBossesStillLoseTheirVanillaDrops() {
        EntityDeathEvent death = mock(EntityDeathEvent.class);
        List<ItemStack> drops = new ArrayList<>(List.of(new ItemStack(Material.ROTTEN_FLESH)));
        when(death.getDrops()).thenReturn(drops);
        die(death);
        verify(death).setDroppedExp(0);
        assertTrue(drops.getFirst().getAmount() == 0 || drops.getFirst().isEmpty());
    }

    private void die(EntityDeathEvent death) {
        try (var loot = mockStatic(ClassLootCoverage.class); var settings = mockStatic(MobCombatSettingsConfig.class)) {
            new CustomBossDeath().onEliteMobDeath(new EliteMobDeathEvent(boss, death));
        }
    }
}
