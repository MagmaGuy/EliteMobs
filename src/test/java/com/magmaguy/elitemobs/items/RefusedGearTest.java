package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.advancedcombat.abilities.ClassAbilityProjectileCarrier;
import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.combatsystem.WeaponOffenseCalculator;
import com.magmaguy.elitemobs.config.AdventurersGuildConfig;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.SkillsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfigFields;
import com.magmaguy.elitemobs.config.menus.premade.SkillBonusMenuConfig;
import com.magmaguy.elitemobs.items.customenchantments.SoulbindEnchantment;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.skills.SkillXPCalculator;
import com.magmaguy.elitemobs.utils.BossBarUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Trident;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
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
import static org.mockito.Mockito.*;

/**
 * Gear a player may not use counts for nothing at once, and leaves its slot a tick later. The server may hold its own
 * copy of an item while its events run, so a slot emptied by a read turned one thrown trident into two.
 */
class RefusedGearTest {
    private static final Material[] WORN = {Material.DIAMOND_BOOTS, Material.DIAMOND_LEGGINGS, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_HELMET, Material.IRON_SWORD};

    private final List<MockedStatic<?>> mocks = new ArrayList<>();
    private final Map<Field, Object> previous = new HashMap<>();
    private final List<ItemStack> ground = new ArrayList<>();
    private MockedStatic<SoulbindEnchantment> soulbind;
    private ServerMock server;
    private PlayerMock player;
    private PlayerInventory inventory;

    @BeforeEach
    void open() throws ReflectiveOperationException {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        WorldMock world = spy(new WorldMock());
        doAnswer(call -> {
            ground.add(((ItemStack) call.getArgument(1)).clone());
            return mock(Item.class);
        }).when(world).dropItem(any(), any());
        server.addWorld(world);
        player = server.addPlayer("Thrower");
        player.teleport(world.getSpawnLocation());
        inventory = player.getInventory();
        inventory.setHeldItemSlot(0);

        set("skillBasedGearRestriction", true);
        set("gearRestrictionMessage", "$itemLevel $skillLevel $skillType");
        var items = mockAll(EliteItemManager.class);
        items.when(() -> EliteItemManager.isEliteMobsItem(any())).thenReturn(true);
        items.when(() -> EliteItemManager.getRoundedItemLevel(any())).thenReturn(40);
        items.when(() -> EliteItemManager.getWeaponLevel(any())).thenReturn(40D);
        var tags = mockAll(ItemTagger.class);
        tags.when(() -> ItemTagger.getPotionEffects(any(), any())).thenAnswer(call -> new ArrayList<>());
        tags.when(() -> ItemTagger.getArrowWeaponLevel(any())).thenReturn(-1D);
        EnchantmentsConfigFields enabled = mock(EnchantmentsConfigFields.class);
        when(enabled.isEnabled()).thenReturn(true);
        mockAll(EnchantmentsConfig.class).when(() -> EnchantmentsConfig.getEnchantment(anyString())).thenReturn(enabled);
        soulbind = mockAll(SoulbindEnchantment.class);
        soulbind.when(() -> SoulbindEnchantment.isValidSoulbindUser(any(), any())).thenReturn(true);
        mockAll(SkillBonusMenuConfig.class).when(() -> SkillBonusMenuConfig.getSkillTypeDisplayName(any())).thenReturn("Tridents");
        mockAll(ItemSettingsConfig.class).when(ItemSettingsConfig::getNoItemDurabilityMessage).thenReturn("$item");
        for (Class<?> type : List.of(EliteEnchantmentCatalog.class, BossBarUtil.class, SkillsConfig.class, WeaponOffenseCalculator.class, ClassAbilityProjectileCarrier.class))
            mockAll(type);
        var data = mockAll(PlayerData.class);
        data.when(() -> PlayerData.isDataLoaded(any())).thenReturn(true);
        data.when(() -> PlayerData.getSkillXP(any(), any())).thenReturn(SkillXPCalculator.totalXPForLevel(1));
        // The last regular check saw empty hands.
        ElitePlayerInventory.getPlayer(player);
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        ElitePlayerInventory.shutdown();
        GearRestrictionHandler.shutdown();
        for (MockedStatic<?> mock : mocks) mock.close();
        for (Map.Entry<Field, Object> field : previous.entrySet()) field.getKey().set(null, field.getValue());
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    private <T> MockedStatic<T> mockAll(Class<T> type) {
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

    /** Paper 26.4 and 1.21.11: the trident that flies is a copy made before the event, and the hand gives one up after it. */
    @ParameterizedTest(name = "bound to somebody else: {0}")
    @ValueSource(booleans = {false, true})
    void aThrownTridentStaysOneTrident(boolean bound) throws ReflectiveOperationException {
        if (bound) bindToSomebodyElse();
        inventory.setItem(0, new ItemStack(Material.TRIDENT));

        ItemStack flying = inventory.getItemInMainHand().clone();
        launch(flying);
        if (inventory.getItemInMainHand().getType() == Material.TRIDENT) inventory.setItemInMainHand(null);
        server.getScheduler().performOneTick();

        assertEquals(1, flying.getAmount());
        assertEquals(0, carried(Material.TRIDENT), "the thrower must not keep a second one");
        assertEquals(0, onTheGround(Material.TRIDENT));
    }

    @ParameterizedTest(name = "bound to somebody else: {0}")
    @ValueSource(booleans = {false, true})
    void aReadLeavesEverySlotAloneAndTheNextTickTakesTheGearOff(boolean bound) {
        if (bound) bindToSomebodyElse();
        inventory.setItem(0, new ItemStack(Material.DIAMOND_SWORD));
        for (int i = 0; i < WORN.length; i++) inventory.setItem(36 + i, new ItemStack(WORN[i]));

        ElitePlayerInventory gear = ElitePlayerInventory.getPlayer(player);
        assertEquals(0, gear.getWeaponLevel(true), "a refused weapon has no level");
        readEverything(gear);
        assertEquals(Material.DIAMOND_SWORD, inventory.getItemInMainHand().getType());
        for (int i = 0; i < WORN.length; i++) assertEquals(WORN[i], inventory.getItem(36 + i).getType());
        assertEquals(List.of(), ground);

        server.getScheduler().performOneTick();
        assertTrue(isEmpty(inventory.getItemInMainHand()));
        for (int i = 0; i < WORN.length; i++) assertTrue(isEmpty(inventory.getItem(36 + i)), WORN[i] + " is still worn");
        assertOnce(Material.DIAMOND_SWORD, bound);
        for (Material material : WORN) assertOnce(material, bound);
    }

    @Test
    void anItemPutAwayBeforeTheNextTickStaysWhereItIs() {
        Inventory chest = Bukkit.createInventory(null, 27);
        refuseHeldTrident();
        chest.setItem(5, inventory.getItem(0));
        inventory.setItem(0, new ItemStack(Material.BREAD));
        server.getScheduler().performOneTick();

        assertEquals(1, chest.getItem(5).getAmount());
        assertEquals(0, carried(Material.TRIDENT) + onTheGround(Material.TRIDENT));
        assertEquals(1, carried(Material.BREAD));
        assertEquals(Material.BREAD, inventory.getItem(0).getType(), "another item in that slot is none of our business");
    }

    /** Hitting with a refused weapon and changing the slot in the same tick must not keep it at hand. */
    @Test
    void changingTheSlotDoesNotKeepTheItemAtHand() {
        refuseHeldTrident();
        inventory.setHeldItemSlot(3);
        server.getScheduler().performOneTick();

        assertTrue(isEmpty(inventory.getItem(0)));
        assertEquals(1, carried(Material.TRIDENT));
        assertEquals(List.of(), ground);
    }

    @Test
    void aDeadPlayersItemsAreLeftToTheDeath() {
        refuseHeldTrident();
        PlayerMock dead = spy(player);
        doReturn(true).when(dead).isDead();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS)) {
            bukkit.when(() -> Bukkit.getPlayer(player.getUniqueId())).thenReturn(dead);
            server.getScheduler().performOneTick();
        }
        assertEquals(Material.TRIDENT, inventory.getItem(0).getType());
        assertOnce(Material.TRIDENT, false);
    }

    @Test
    void aPlayerWhoLeftKeepsTheItemAsItWasSaved() {
        refuseHeldTrident();
        player.disconnect();
        server.getScheduler().performOneTick();

        assertEquals(Material.TRIDENT, inventory.getItem(0).getType());
        assertOnce(Material.TRIDENT, false);
    }

    private void refuseHeldTrident() {
        inventory.setItem(0, new ItemStack(Material.TRIDENT));
        assertEquals(0, ElitePlayerInventory.getPlayer(player).getWeaponLevel(true));
    }

    private void bindToSomebodyElse() {
        soulbind.when(() -> SoulbindEnchantment.isValidSoulbindUser(any(), any())).thenReturn(false);
    }

    private static void readEverything(ElitePlayerInventory gear) {
        gear.getEliteDamage(true);
        gear.getEliteEnchantmentDamage(true);
        gear.getEliteDefense(true);
        gear.getEliteProjectileProtection(true);
        gear.getContinuousPotionEffects(true);
        gear.getOnHitPotionEffects(true);
        gear.getHunterChance(true);
        gear.getLoudStrikesBonusMultiplier(true);
        gear.baseDamage();
    }

    private void launch(ItemStack flying) throws ReflectiveOperationException {
        Trident trident = mock(Trident.class);
        when(trident.getItem()).thenReturn(flying);
        when(trident.getShooter()).thenReturn(player);
        when(trident.getVelocity()).thenReturn(new Vector(1, 0, 0));
        var constructor = Class.forName("com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEventFilter").getDeclaredConstructor();
        constructor.setAccessible(true);
        Listener listener = (Listener) constructor.newInstance();
        var handler = listener.getClass().getDeclaredMethod("onPlayerShootArrow", ProjectileLaunchEvent.class);
        handler.setAccessible(true);
        handler.invoke(listener, new ProjectileLaunchEvent(trident));
    }

    private void assertOnce(Material material, boolean dropped) {
        assertEquals(dropped ? 0 : 1, carried(material), material + " in the inventory");
        assertEquals(dropped ? 1 : 0, onTheGround(material), material + " on the ground");
    }

    private int carried(Material material) {
        return count(java.util.Arrays.asList(inventory.getContents()), material);
    }

    private int onTheGround(Material material) {
        return count(ground, material);
    }

    private static int count(List<ItemStack> items, Material material) {
        int count = 0;
        for (ItemStack item : items) if (item != null && item.getType() == material) count += item.getAmount();
        return count;
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() == 0;
    }
}
