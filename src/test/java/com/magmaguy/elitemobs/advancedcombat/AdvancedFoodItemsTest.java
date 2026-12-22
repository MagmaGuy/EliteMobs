package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.MetadataHandler;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdvancedFoodItemsTest {
    @BeforeEach
    void open() {
        MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
    }

    @AfterEach
    void close() {
        MockBukkit.unmock();
    }

    @Test
    void onlyAStackCarryingTheOlderBuildsMarkerIsPutBack() {
        NamespacedKey marker = new NamespacedKey(MetadataHandler.PLUGIN, "advanced_combat_food");
        ItemStack named = new ItemStack(Material.CARROT, 10);
        ItemMeta meta = named.getItemMeta();
        meta.setDisplayName("Packed lunch");
        named.setItemMeta(meta);

        ItemStack stack = named.clone();
        assertFalse(AdvancedFoodItems.restoreItem(stack), "ordinary item data");
        assertTrue(stack.isSimilar(named));

        // The same stack edited in place, after it was already found ordinary.
        meta.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
        assertTrue(AdvancedFoodItems.restoreItem(stack), "marked by an older build");
        assertTrue(stack.isSimilar(named), "ordinary again");
        assertEquals(10, stack.getAmount());

        ItemMeta foreign = named.getItemMeta();
        foreign.getPersistentDataContainer().set(marker, PersistentDataType.STRING, "1");
        stack.setItemMeta(foreign);
        ItemStack before = stack.clone();
        assertFalse(AdvancedFoodItems.restoreItem(stack), "older builds stored the marker as a byte");
        assertTrue(stack.isSimilar(before));
    }

    @Test
    void stacksWithoutItemDataAreSkipped() {
        assertFalse(AdvancedFoodItems.restoreItem(null));
        assertFalse(AdvancedFoodItems.restoreItem(new ItemStack(Material.AIR)));
        assertFalse(AdvancedFoodItems.restoreItem(new ItemStack(Material.CARROT, 3)));
    }

    @Test
    void vanillaPrototypeTableContainsTheSupportedFoodFamilies() {
        assertEquals(40, AdvancedFoodItems.vanillaFoodMaterials().size());
        assertTrue(AdvancedFoodItems.vanillaFoodMaterials().contains(Material.APPLE));
        assertTrue(AdvancedFoodItems.vanillaFoodMaterials().contains(Material.COOKED_BEEF));
        assertTrue(AdvancedFoodItems.vanillaFoodMaterials().contains(Material.RABBIT_STEW));
        assertTrue(AdvancedFoodItems.vanillaFoodMaterials().contains(Material.GOLDEN_CARROT));
        assertTrue(AdvancedFoodItems.vanillaFoodMaterials().contains(Material.SUSPICIOUS_STEW));
    }

    @Test
    void cookedBeefUsesSaturationPointsRatherThanTheLegacyModifier() {
        assertEquals(12.8D, AdvancedFoodItems.vanillaSaturation(Material.COOKED_BEEF), .0001D);
    }
}
