package com.magmaguy.elitemobs.api;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.combatsystem.LevelScaling;
import com.magmaguy.elitemobs.combatsystem.PlayerAttackCooldownTracker;
import com.magmaguy.elitemobs.combatsystem.antiexploit.AutoclickerThrottle;
import com.magmaguy.elitemobs.config.MobCombatSettingsConfig;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.items.ItemTagger;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.skills.SkillXPCalculator;
import com.magmaguy.elitemobs.utils.GameClock;
import org.bukkit.Material;
import org.bukkit.entity.Cow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.Answers;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * One swing of a sword is one click, however many elites it hits. Spigot reports every one of them as an ordinary
 * attack, and a calm swing into a group used to lock its player out of the fight as an autoclicker.
 */
@SuppressWarnings({"deprecation", "removal"})
class SwordSwingThrottleTest {
    private static final int LEVEL = 50;
    private static final int CLICKS_PER_SECOND = 5;

    private final List<MockedStatic<?>> mocks = new ArrayList<>();
    private final List<LivingEntity> crowd = new ArrayList<>();
    private ServerMock server;
    private PlayerMock player;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        var world = server.addSimpleWorld("world");
        player = server.addPlayer("Fighter");
        player.teleport(world.getSpawnLocation());
        player.getInventory().setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));

        var elites = open(EntityTracker.class);
        for (int i = 0; i < 9; i++) {
            LivingEntity body = world.spawn(player.getLocation(), Zombie.class);
            EliteEntity elite = mock(EliteEntity.class);
            when(elite.getLevel()).thenReturn(LEVEL);
            when(elite.isValid()).thenReturn(true);
            when(elite.getLivingEntity()).thenReturn(body);
            when(elite.getDamageMultiplier()).thenReturn(1D);
            elites.when(() -> EntityTracker.getEliteMobEntity(body)).thenReturn(elite);
            crowd.add(body);
        }
        open(ElitePlayerInventory.class).when(() -> ElitePlayerInventory.getPlayer(any())).thenReturn(mock(ElitePlayerInventory.class));
        open(PlayerData.class).when(() -> PlayerData.getSkillXP(any(), any())).thenReturn(SkillXPCalculator.totalXPForLevel(LEVEL));
        open(ItemTagger.class);
        var settings = open(MobCombatSettingsConfig.class);
        settings.when(MobCombatSettingsConfig::getDamageToEliteMultiplier).thenReturn(1D);
        settings.when(MobCombatSettingsConfig::isAutoclickerThrottleEnabled).thenReturn(true);
        settings.when(MobCombatSettingsConfig::getAutoclickerThrottleMaxHitsPerSecond).thenReturn(CLICKS_PER_SECOND);
        settings.when(MobCombatSettingsConfig::getAutoclickerThrottlePenaltySeconds).thenReturn(5);
        settings.when(MobCombatSettingsConfig::getAutoclickerThrottleMessage).thenReturn("too fast, $seconds");
        MockedStatic<EliteItemManager> items = mockStatic(EliteItemManager.class, Answers.CALLS_REAL_METHODS);
        mocks.add(items);
        items.when(() -> EliteItemManager.getAttackSpeed(any())).thenReturn(LevelScaling.REFERENCE_ATTACK_SPEED);
    }

    @AfterEach
    void close() {
        AutoclickerThrottle.shutdown();
        PlayerAttackCooldownTracker.shutdown();
        GameClock.shutdown();
        for (MockedStatic<?> mock : mocks) mock.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    private <T> MockedStatic<T> open(Class<T> type) {
        MockedStatic<T> mock = mockStatic(type);
        mocks.add(mock);
        return mock;
    }

    /** Spigot calls the side hits ordinary attacks, Paper calls them sweeps. */
    @ParameterizedTest
    @EnumSource(value = DamageCause.class, names = {"ENTITY_ATTACK", "ENTITY_SWEEP_ATTACK"})
    void aSwingIntoACrowdIsOneClick(DamageCause sideHits) {
        for (int swing = 0; swing < CLICKS_PER_SECOND; swing++) assertEquals(0, swing(9, sideHits), "swing " + swing);
        assertNull(player.nextMessage());
    }

    @Test
    void aFastClickerIsStillCaught() {
        int blocked = 0;
        for (int click = 0; click < 8; click++) blocked += swing(1, DamageCause.ENTITY_ATTACK);
        assertEquals(8 - CLICKS_PER_SECOND, blocked);
        assertTrue(player.nextMessage().startsWith("too fast"));
    }

    /** During the penalty the side hits deal nothing either, and a crowd does not hide the fast clicks. */
    @Test
    void aFastClickerInACrowdIsCaughtAsWell() {
        int blocked = 0;
        for (int click = 0; click < 8; click++) blocked += swing(4, DamageCause.ENTITY_ATTACK);
        assertEquals((8 - CLICKS_PER_SECOND) * 4, blocked);
    }

    /** A main hit on an ordinary animal is the click. The elites beside it are not clicks of their own. */
    @Test
    void theTargetOfTheSwingMayBeAnOrdinaryMob() {
        LivingEntity cow = player.getWorld().spawn(player.getLocation(), Cow.class);
        for (int swing = 0; swing < 2 * CLICKS_PER_SECOND; swing++) {
            new EliteMobDamagedByPlayerEventFilter().trackNonEliteMeleeAttack(
                    new EntityDamageByEntityEvent(player, cow, DamageCause.ENTITY_ATTACK, 1D));
            for (LivingEntity body : crowd) assertEquals(0, hit(body, DamageCause.ENTITY_ATTACK));
            server.getScheduler().performOneTick();
        }
    }

    /** One swing: the target first, then the enemies beside it, all in one tick. Returns how many hits were blocked. */
    private int swing(int enemies, DamageCause sideHits) {
        int blocked = 0;
        for (int i = 0; i < enemies; i++) blocked += hit(crowd.get(i), i == 0 ? DamageCause.ENTITY_ATTACK : sideHits);
        server.getScheduler().performOneTick();
        return blocked;
    }

    private int hit(LivingEntity body, DamageCause cause) {
        EntityDamageByEntityEvent hit = new EntityDamageByEntityEvent(player, body, cause, 1D);
        new EliteMobDamagedByPlayerEventFilter().onEliteMobAttacked(hit);
        return hit.isCancelled() ? 1 : 0;
    }
}
