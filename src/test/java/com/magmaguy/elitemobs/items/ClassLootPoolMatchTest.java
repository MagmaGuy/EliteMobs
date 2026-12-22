package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.config.customitems.CustomItemsConfigFields;
import com.magmaguy.elitemobs.items.customitems.CustomItem;
import com.magmaguy.elitemobs.items.customloottable.EliteCustomLootEntry;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Quest reward choices may list anything, not only gear with a class role. */
class ClassLootPoolMatchTest {
    @BeforeEach void open() { MockBukkit.mock(); }

    @AfterEach void close() {
        CustomItem.getCustomItems().clear();
        MockBukkit.unmock();
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"DIAMOND_CHESTPLATE", "ELYTRA", "PAPER", "TOTEM_OF_UNDYING", "SHIELD", "IRON_SWORD"})
    void rewardsWithoutAClassLootFamilyAreOffered(Material material) {
        var fields = mock(CustomItemsConfigFields.class);
        when(fields.getMaterial()).thenReturn(material);
        var item = mock(CustomItem.class);
        when(item.getCustomItemsConfigFields()).thenReturn(fields);
        CustomItem.getCustomItems().put("reward.yml", item);
        var entry = mock(EliteCustomLootEntry.class);
        when(entry.getFilename()).thenReturn("reward.yml");

        assertTrue(ClassLootPool.matches(entry, null));
    }

    @Test void armorStillNeedsAFamilyWhereTheFileAsksForOne() {
        assertThrows(IllegalArgumentException.class,
                () -> ClassLootFamily.resolve(Material.DIAMOND_CHESTPLATE, null, null));
        assertEquals(ClassLootFamily.TANK_CHESTPLATES,
                ClassLootFamily.resolve(Material.DIAMOND_CHESTPLATE, null, "TANK_CHESTPLATES"));
        assertEquals(ClassLootFamily.SHIELDS, ClassLootFamily.resolve(Material.SHIELD, null, null));
    }
}
