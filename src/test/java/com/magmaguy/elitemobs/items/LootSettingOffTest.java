package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import org.bukkit.Material;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LootSettingOffTest {
    @ParameterizedTest
    @CsvSource({"false,0", "true,1"})
    void aBossWithoutVanillaLootDropsNoneWhenEliteLootIsOff(boolean vanillaLoot, int drops) {
        MockBukkit.mock();
        try (var settings = mockStatic(ItemSettingsConfig.class)) {
            settings.when(ItemSettingsConfig::isDoEliteMobsLoot).thenReturn(false);
            var elite = mock(EliteEntity.class);
            when(elite.isVanillaLoot()).thenReturn(vanillaLoot);
            when(elite.isEliteLoot()).thenReturn(true);
            when(elite.getLevel()).thenReturn(10);
            var death = mock(EntityDeathEvent.class);
            var items = new ArrayList<>(List.of(new ItemStack(Material.ROTTEN_FLESH)));
            when(death.getDrops()).thenReturn(items);

            new LootTables().onDeath(new EliteMobDeathEvent(elite, death));

            assertEquals(drops, items.size());
            verify(elite, never()).getDamagers();
        } finally {
            MockBukkit.unmock();
        }
    }
}
