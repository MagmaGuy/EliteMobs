package com.magmaguy.elitemobs.skills;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Equipped gear keeps the skill its material gave it while the item is unchanged, instead of resolving it again
 * several times per hit. That holds only for items without a FreeMinecraftModels id.
 */
class WeaponIdentityMaterialSkillTest {
    private static final NamespacedKey FMM_ITEM_ID = NamespacedKey.fromString("freeminecraftmodels:fmm_item_id");

    @BeforeEach
    void open() {
        MockBukkit.mock();
    }

    @AfterEach
    void close() {
        MockBukkit.unmock();
    }

    @Test
    void withoutAnFmmIdOnlyTheMaterialDecidesTheSkill() {
        for (Material material : new Material[]{Material.DIAMOND_SWORD, Material.IRON_AXE, Material.NETHERITE_HOE,
                Material.BOW, Material.CROSSBOW, Material.TRIDENT, Material.MACE, Material.DIAMOND_HELMET,
                Material.ELYTRA, Material.TURTLE_HELMET, Material.SHIELD, Material.STICK}) {
            ItemStack named = new ItemStack(material);
            ItemMeta meta = named.getItemMeta();
            meta.setDisplayName("Relic");
            meta.getPersistentDataContainer().set(
                    NamespacedKey.fromString("elitemobs:elite_level"), PersistentDataType.INTEGER, 40);
            named.setItemMeta(meta);

            assertFalse(WeaponIdentityResolver.hasFmmItemId(named), material.name());
            assertEquals(WeaponIdentityResolver.progressionSkillIncludingArmor(new ItemStack(material)),
                    WeaponIdentityResolver.progressionSkillIncludingArmor(named), material.name());
        }
    }

    @Test
    void anFmmIdTakesTheSkillAwayFromTheMaterial() {
        ItemStack relic = new ItemStack(Material.DIAMOND_SWORD);
        assertEquals(SkillType.SWORDS, WeaponIdentityResolver.progressionSkillIncludingArmor(relic));
        ItemMeta meta = relic.getItemMeta();
        meta.getPersistentDataContainer().set(FMM_ITEM_ID, PersistentDataType.STRING, "relic");
        relic.setItemMeta(meta);

        assertTrue(WeaponIdentityResolver.hasFmmItemId(relic));
        assertNull(WeaponIdentityResolver.progressionSkillIncludingArmor(relic), "its provider is not loaded");
    }

    @Test
    void anEmptySlotHasNoFmmId() {
        assertFalse(WeaponIdentityResolver.hasFmmItemId(null));
        assertFalse(WeaponIdentityResolver.hasFmmItemId(new ItemStack(Material.AIR)));
    }
}
