package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.commands.admin.KillHandler;
import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler;
import com.magmaguy.elitemobs.pathfinding.Navigation;
import com.magmaguy.elitemobs.powers.specialpowers.SpiritWalkSupport;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.util.HashMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** World Bosses whose body cannot run the native leash goals still have a leash, and /em kill counts as a kill. */
class RegionalBossLeashAndKillTest {
    private ServerMock server;
    private WorldMock world;
    private CustomBossesConfigFields fields;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        world = server.addSimpleWorld("arena");
        fields = new CustomBossesConfigFields("world_boss.yml", EntityType.WOLF, true, "World boss", "10");
        fields.setLeashRadius(20);
        fields.setSpawnCooldown(5);
    }

    @AfterEach
    void close() {
        RegionalBossEntity.regionalBossesShutdown();
        PersistentObjectHandler.shutdown();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @ParameterizedTest
    @CsvSource({"ZOMBIE,false,true", "WOLF,false,true", "WOLF,true,false", "ZOMBIE_VILLAGER,false,false",
            "GIANT,false,false", "BAT,false,false", "ENDER_DRAGON,false,true"})
    void onlyBodiesThatRunTheGoalsUseThem(EntityType type, boolean behavior, boolean expected) {
        LivingEntity body = mock(LivingEntity.class);
        when(body.getType()).thenReturn(type);
        RegionalBossEntity boss = mock(RegionalBossEntity.class);
        when(boss.getLivingEntity()).thenReturn(body);
        when(boss.isBehaviorControlled()).thenReturn(behavior);
        assertEquals(expected, Navigation.canUseLeashAI(boss));
    }

    /** MagmaCore has no leash for bodies that are not mobs. */
    @Test
    void aBodyWithoutALeashGoalSpawnsWithoutOne() {
        RegionalBossEntity boss = mock(RegionalBossEntity.class);
        when(boss.getLivingEntity()).thenReturn(mock(org.bukkit.entity.Zombie.class));
        try (var nms = mockStatic(com.magmaguy.easyminecraftgoals.NMSManager.class)) {
            nms.when(com.magmaguy.easyminecraftgoals.NMSManager::getAdapter)
                    .thenReturn(mock(com.magmaguy.easyminecraftgoals.NMSAdapter.class));
            assertDoesNotThrow(() -> Navigation.addSoftLeashAI(boss));
            assertDoesNotThrow(() -> Navigation.addHardLeashAI(boss));
        }
    }

    @Test
    void theLeashTaskBringsABossHomeOnlyFromBeyondItsRadius() {
        RegionalBossEntity boss = spy(new RegionalBossEntity(fields, new Location(world, 0, 64, 0), false, true));
        LivingEntity body = mock(LivingEntity.class);
        doReturn(true).when(boss).isValid();
        doReturn(body).when(boss).getLivingEntity();
        when(body.getLocation()).thenReturn(new Location(world, 15, 64, 0));
        try (var spiritWalk = mockStatic(SpiritWalkSupport.class)) {
            boss.checkLeash();
            server.getScheduler().performTicks(61);
            spiritWalk.verify(() -> SpiritWalkSupport.spiritWalkRegionalBossAnimation(any(), any(), any()), never());

            Location away = new Location(world, 25, 64, 0);
            when(body.getLocation()).thenReturn(away);
            server.getScheduler().performTicks(60);
            spiritWalk.verify(() -> SpiritWalkSupport.spiritWalkRegionalBossAnimation(
                    boss, away, new Location(world, 0, 64, 0)));
        }
    }

    @Test
    void aBossKilledByCommandStartsItsRespawnTimer() {
        RegionalBossEntity boss = new RegionalBossEntity(fields, new Location(world, 0, 64, 0), true, true);
        assertFalse(boss.isRespawning());
        long before = System.currentTimeMillis();
        boss.remove(RemovalReason.KILL_COMMAND);
        assertTrue(boss.isRespawning());
        long respawnsAt = Long.parseLong(boss.getConfigurationLocationString().split(":")[1]);
        assertTrue(respawnsAt >= before + 5 * 60_000L, "The five minute cooldown is saved");
    }

    @Test
    void theKillCommandLeavesBossesWithoutABodyAlone() {
        EliteEntity alive = mock(EliteEntity.class);
        when(alive.getLivingEntity()).thenReturn(mock(LivingEntity.class));
        EliteEntity waitingToRespawn = mock(EliteEntity.class);
        HashMap<UUID, EliteEntity> tracked = new HashMap<>();
        tracked.put(UUID.randomUUID(), alive);
        tracked.put(UUID.randomUUID(), waitingToRespawn);
        CommandSender sender = mock(CommandSender.class);
        try (var tracker = mockStatic(EntityTracker.class); var messages = mockStatic(CommandMessagesConfig.class)) {
            tracker.when(EntityTracker::getEliteMobEntities).thenReturn(tracked);
            messages.when(CommandMessagesConfig::getKilledElitesMessage).thenReturn("$count");
            KillHandler.killAggressiveMobs(sender);
        }
        verify(alive).remove(RemovalReason.KILL_COMMAND);
        verify(waitingToRespawn, never()).remove(any());
        verify(sender).sendMessage("1");
    }

    /** Its run only counts deaths, so a boss that is gone for good would leave the run without an end. */
    @Test
    void aDungeonBossKilledByCommandComesBackToItsRun() {
        InstancedBossEntity boss = spy(new InstancedBossEntity(fields, new Location(world, 0, 64, 0), 10));
        boss.spawn(true);
        assertTrue(boss.exists(), "It waits for its chunk");
        doReturn(mock(LivingEntity.class)).when(boss).getLivingEntity();
        HashMap<UUID, EliteEntity> tracked = new HashMap<>();
        tracked.put(boss.getEliteUUID(), boss);
        try (var tracker = mockStatic(EntityTracker.class); var messages = mockStatic(CommandMessagesConfig.class)) {
            tracker.when(EntityTracker::getEliteMobEntities).thenReturn(tracked);
            messages.when(CommandMessagesConfig::getKilledElitesMessage).thenReturn("$count");
            KillHandler.killAggressiveMobs(mock(CommandSender.class));
        }
        verify(boss).remove(any());
        assertTrue(boss.exists(), "It returns when its chunk loads again");
    }
}
