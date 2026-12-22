package com.magmaguy.elitemobs.playerdata;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.config.AdventurersGuildConfig;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfigFields;
import com.magmaguy.elitemobs.config.menus.premade.SkillBonusMenuConfig;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.items.EliteEnchantmentCatalog;
import com.magmaguy.elitemobs.items.GearRestrictionHandler;
import com.magmaguy.elitemobs.items.ItemTagger;
import com.magmaguy.elitemobs.items.customenchantments.SoulbindEnchantment;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.skills.SkillXPCalculator;
import com.magmaguy.elitemobs.utils.BossBarUtil;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

/**
 * What makes PlayerItem read a slot again, and what it does then. Item values come from EliteItemManager, which
 * MockBukkit's items cannot feed, so that and the other sources of state are mocked; the slot logic is the real one.
 */
class PlayerItemRefreshTest {
    private static final int ITEM_LEVEL = 40;

    private final List<MockedStatic<?>> mocks = new ArrayList<>();
    private final Map<Field, Object> previous = new HashMap<>();
    private MockedStatic<EliteItemManager> items;
    private MockedStatic<EliteEnchantmentCatalog> catalog;
    private MockedStatic<PlayerData> playerData;
    private MockedStatic<SoulbindEnchantment> soulbind;
    private MockedStatic<BossBarUtil> bars;
    private EnchantmentsConfigFields soulbindConfig;
    private PlayerMock player;
    private ItemStack sword;

    @BeforeEach
    void open() throws ReflectiveOperationException {
        player = MockBukkit.mock().addPlayer();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        set("skillBasedGearRestriction", true);
        set("gearRestrictionMessage", "$itemLevel $skillLevel $skillType");
        items = open(EliteItemManager.class);
        items.when(() -> EliteItemManager.isEliteMobsItem(any())).thenReturn(true);
        items.when(() -> EliteItemManager.getRoundedItemLevel(any())).thenReturn(ITEM_LEVEL);
        items.when(() -> EliteItemManager.getWeaponLevel(any())).thenReturn((double) ITEM_LEVEL);
        open(ItemTagger.class).when(() -> ItemTagger.getPotionEffects(any(), any())).thenAnswer(call -> new ArrayList<>());
        catalog = open(EliteEnchantmentCatalog.class);
        soulbindConfig = mock(EnchantmentsConfigFields.class);
        open(EnchantmentsConfig.class).when(() -> EnchantmentsConfig.getEnchantment(anyString())).thenReturn(soulbindConfig);
        soulbind = open(SoulbindEnchantment.class);
        soulbind.when(() -> SoulbindEnchantment.isValidSoulbindUser(any(), any())).thenReturn(true);
        open(SkillBonusMenuConfig.class).when(() -> SkillBonusMenuConfig.getSkillTypeDisplayName(any())).thenReturn("Swords");
        open(ItemSettingsConfig.class).when(ItemSettingsConfig::getNoItemDurabilityMessage).thenReturn("$item");
        bars = open(BossBarUtil.class);
        playerData = open(PlayerData.class);
        skill(true, 50);
        sword = new ItemStack(Material.DIAMOND_SWORD);
        rename(sword, "Relic");
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        GearRestrictionHandler.shutdown();
        for (MockedStatic<?> mock : mocks) mock.close();
        for (Map.Entry<Field, Object> field : previous.entrySet()) field.getKey().set(null, field.getValue());
        MockBukkit.unmock();
    }

    private <T> MockedStatic<T> open(Class<T> type) {
        MockedStatic<T> mock = mockStatic(type);
        mocks.add(mock);
        return mock;
    }

    private void set(String name, Object value) throws ReflectiveOperationException {
        Field field = AdventurersGuildConfig.class.getDeclaredField(name);
        field.setAccessible(true);
        previous.putIfAbsent(field, field.get(null));
        field.set(null, value);
    }

    private void skill(boolean loaded, int level) {
        playerData.when(() -> PlayerData.isDataLoaded(any())).thenReturn(loaded);
        playerData.when(() -> PlayerData.getSkillXP(any(), any())).thenReturn(SkillXPCalculator.totalXPForLevel(level));
    }

    private static void rename(ItemStack item, String name) {
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        item.setItemMeta(meta);
    }

    private PlayerItem equip() {
        return new PlayerItem(sword, PlayerItem.EquipmentSlot.MAINHAND, player);
    }

    private void assertReads(int times) {
        items.verify(() -> EliteItemManager.getWeaponLevel(any()), times(times));
    }

    @Test
    void theGearRestrictionIsWorkedOutOncePerRead() {
        PlayerItem slot = equip();
        assertEquals(ITEM_LEVEL, slot.getTier(sword, false));
        playerData.verify(() -> PlayerData.getSkillXP(any(), any()), times(1));
    }

    @Test
    void anUnchangedItemIsReadOnce() {
        PlayerItem slot = equip();
        for (int i = 0; i < 5; i++) assertEquals(ITEM_LEVEL, slot.getTier(sword, true));
        assertReads(1);
    }

    @Test
    void anItemEditedInPlaceIsReadAgain() {
        PlayerItem slot = equip();
        rename(sword, "Prestige relic");
        slot.getTier(sword, true);
        assertReads(2);
        // Only the skill's unchanged-item shortcut separates these two, so check it again after it was taken.
        slot.getTier(sword, true);
        slot.getTier(sword, true);
        rename(sword, "Relic again");
        slot.getTier(sword, true);
        assertReads(3);
    }

    @Test
    void gearWornWhilePlayerDataLoadsIsJudgedOnceItHasLoaded() {
        skill(false, 1);
        PlayerItem slot = equip();
        assertEquals(ITEM_LEVEL, slot.getTier(sword, true), "allowed while the skill level is unknown");
        skill(true, 10);
        assertEquals(0, slot.getTier(sword, true), "level 10 cannot hold a level 40 sword");
        assertEquals(0, sword.getAmount(), "taken from the slot");
        assertTrue(player.getInventory().contains(Material.DIAMOND_SWORD), "and returned to the inventory");
    }

    @Test
    void aSkillLevelChangeIsJudgedOnAnUnchangedItem() {
        PlayerItem slot = equip();
        for (int i = 0; i < 3; i++) assertEquals(ITEM_LEVEL, slot.getTier(sword, true));
        skill(true, 60);
        assertEquals(ITEM_LEVEL, slot.getTier(sword, true));
        assertReads(2);
        skill(true, ITEM_LEVEL - 1);
        assertEquals(0, slot.getTier(sword, true));
    }

    @Test
    void turningTheRestrictionOffAndOnAgainIsNoticed() throws ReflectiveOperationException {
        skill(true, 10);
        set("skillBasedGearRestriction", false);
        PlayerItem slot = equip();
        assertEquals(ITEM_LEVEL, slot.getTier(sword, true));
        set("skillBasedGearRestriction", true);
        assertEquals(0, slot.getTier(sword, true));
    }

    @Test
    void aReloadOfTheEnchantmentsReadsTheItemAgain() {
        PlayerItem slot = equip();
        catalog.when(EliteEnchantmentCatalog::revision).thenReturn(7L);
        slot.getTier(sword, true);
        slot.getTier(sword, true);
        assertReads(2);
    }

    @Test
    void enteringALevelSyncedDungeonCapsTheItemAndLeavingRestoresIt() {
        PlayerItem slot = equip();
        DungeonInstance dungeon = mock(DungeonInstance.class);
        when(dungeon.getLevelSync()).thenReturn(15);
        playerData.when(() -> PlayerData.getMatchInstance(any())).thenReturn(dungeon);
        assertEquals(15, slot.getTier(sword, true));
        playerData.when(() -> PlayerData.getMatchInstance(any())).thenReturn(null);
        assertEquals(ITEM_LEVEL, slot.getTier(sword, true));
    }

    @Test
    void anotherPlayersSoulboundItemIsDroppedWhenSoulbindIsOn() {
        soulbind.when(() -> SoulbindEnchantment.isValidSoulbindUser(any(), any())).thenReturn(false);
        PlayerItem slot = equip();
        assertEquals(ITEM_LEVEL, slot.getTier(sword, true), "soulbind is off");
        when(soulbindConfig.isEnabled()).thenReturn(true);
        assertEquals(0, slot.getTier(sword, true));
        assertEquals(0, sword.getAmount());
    }

    @Test
    void theBrokenItemBarShowsOnceAndLeavesWithARepairOrTheItem() {
        PlayerItem slot = equip();
        items.when(() -> EliteItemManager.isOnLastDamage(any())).thenReturn(true);
        rename(sword, "Worn relic");
        assertEquals(0, slot.getTier(sword, true));
        slot.getTier(sword, true);
        bars.verify(() -> BossBarUtil.DisplayBrokenItemBossBar(any(), any(), any()), times(1));
        bars.verify(() -> BossBarUtil.HideBrokenItemBossBar(any(), any()), never());
        items.when(() -> EliteItemManager.isOnLastDamage(any())).thenReturn(false);
        assertEquals(ITEM_LEVEL, slot.getTier(sword, true));
        bars.verify(() -> BossBarUtil.HideBrokenItemBossBar(any(), any()), times(1));

        items.when(() -> EliteItemManager.isOnLastDamage(any())).thenReturn(true);
        rename(sword, "Worn again");
        slot.getTier(sword, true);
        slot.getTier(null, true);
        bars.verify(() -> BossBarUtil.HideBrokenItemBossBar(any(), any()), times(2));
    }
}
