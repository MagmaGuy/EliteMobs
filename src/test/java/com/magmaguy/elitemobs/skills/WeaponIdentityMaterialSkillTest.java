package com.magmaguy.elitemobs.skills;

import com.magmaguy.freeminecraftmodels.api.ScriptedItemAPI;
import com.magmaguy.freeminecraftmodels.api.magic.MagicWeaponAPI;
import com.magmaguy.freeminecraftmodels.api.magic.MagicWeaponKind;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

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

    private static ItemStack withFmmId(String id) {
        ItemStack relic = new ItemStack(Material.DIAMOND_SWORD);
        ItemMeta meta = relic.getItemMeta();
        meta.getPersistentDataContainer().set(FMM_ITEM_ID, PersistentDataType.STRING, id);
        relic.setItemMeta(meta);
        return relic;
    }

    @Test
    void anInvalidStoredIdIsNotAnAbsentOne() {
        for (String stored : new String[]{"relic", "", "NOT a valid key"}) {
            WeaponResolution resolution = WeaponIdentityResolver.resolve(withFmmId(stored));
            assertInstanceOf(WeaponResolution.InvalidExplicit.class, resolution, "stored id '" + stored + "'");
        }
        assertInstanceOf(WeaponResolution.Resolved.class, WeaponIdentityResolver.resolve(new ItemStack(Material.DIAMOND_SWORD)));
        assertInstanceOf(WeaponResolution.NotWeapon.class, WeaponIdentityResolver.resolve(new ItemStack(Material.STICK)));
        assertInstanceOf(WeaponResolution.NotWeapon.class, WeaponIdentityResolver.resolve(new ItemStack(Material.AIR)));
        assertInstanceOf(WeaponResolution.NotWeapon.class, WeaponIdentityResolver.resolve(null));
    }

    /** Real servers throw for a key of another type and MockBukkit reports it absent; resolving must do the same. */
    @Test
    void anFmmIdOfAnotherTypeGoesTheWayReadingItFromTheMetaGoes() {
        ItemStack odd = new ItemStack(Material.DIAMOND_SWORD);
        ItemMeta meta = odd.getItemMeta();
        meta.getPersistentDataContainer().set(FMM_ITEM_ID, PersistentDataType.INTEGER, 4);
        odd.setItemMeta(meta);
        assertFalse(WeaponIdentityResolver.hasFmmItemId(odd));

        String fromTheMeta;
        try {
            fromTheMeta = odd.getItemMeta().getPersistentDataContainer().get(FMM_ITEM_ID, PersistentDataType.STRING);
        } catch (RuntimeException refused) {
            assertThrowsExactly(refused.getClass(), () -> WeaponIdentityResolver.resolve(odd));
            return;
        }
        assertNull(fromTheMeta);
        assertEquals(WeaponIdentityResolver.resolve(new ItemStack(Material.DIAMOND_SWORD)),
                WeaponIdentityResolver.resolve(odd), "an absent id leaves the material to decide");
    }

    @Test
    void theSkillFollowsWhatFmmAnswersWhileTheServerRuns() {
        ItemStack relic = withFmmId("relic");
        var fmm = MockBukkit.createMockPlugin("FreeMinecraftModels");
        try (MockedStatic<MagicWeaponAPI> weapons = mockStatic(MagicWeaponAPI.class);
             MockedStatic<ScriptedItemAPI> known = mockStatic(ScriptedItemAPI.class)) {
            assertNull(WeaponIdentityResolver.progressionSkill(relic), "FMM does not know the item yet");
            known.when(() -> ScriptedItemAPI.isValidItemId("relic")).thenReturn(true);
            assertEquals(SkillType.SWORDS, WeaponIdentityResolver.progressionSkill(relic), "an FMM item that is no magic weapon");
            weapons.when(() -> MagicWeaponAPI.weaponKind("relic")).thenReturn(MagicWeaponKind.WAND);
            assertEquals(SkillType.WANDS, WeaponIdentityResolver.progressionSkill(relic));
            weapons.when(() -> MagicWeaponAPI.weaponKind("relic")).thenReturn(MagicWeaponKind.STAFF);
            assertEquals(SkillType.STAVES, WeaponIdentityResolver.progressionSkill(relic));
            MockBukkit.getMock().getPluginManager().disablePlugin(fmm);
            assertNull(WeaponIdentityResolver.progressionSkill(relic), "FMM was turned off");
        }
    }
}
