package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.easyminecraftgoals.NMSAdapter;
import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobDamagedEvent;
import com.magmaguy.elitemobs.api.EliteMobRemoveEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** What a boss carries through a phase switch, and what the next fight must not inherit from the last one. */
class PhaseSwitchContinuityTest {
    private static final String SONG_A = "name=song.a length=1000";
    private static final String SONG_B = "name=song.b length=1000";

    private ServerMock server;
    private WorldMock world;
    private MockedStatic<CustomBossesConfig> configs;
    private MockedStatic<NMSManager> nms;
    private final AtomicReference<Location> spawnLocation = new AtomicReference<>();
    private final AtomicReference<CustomMusic> music = new AtomicReference<>();
    private CustomBossesConfigFields first;
    private CustomBossesConfigFields second;
    private CustomBossesConfigFields third;
    private CustomBossEntity boss;
    private double health;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        first = phase("first.yml");
        when(first.getPhases()).thenReturn(List.of("second.yml:0.5", "third.yml:0.2"));
        second = phase("second.yml");
        third = phase("third.yml");
        configs = mockStatic(CustomBossesConfig.class);
        configs.when(() -> CustomBossesConfig.getCustomBoss("second.yml")).thenReturn(second);
        configs.when(() -> CustomBossesConfig.getCustomBoss("third.yml")).thenReturn(third);
        NMSAdapter adapter = mock(NMSAdapter.class);
        when(adapter.isPositionEntityTicking(any())).thenReturn(true);
        nms = mockStatic(NMSManager.class);
        nms.when(NMSManager::getAdapter).thenReturn(adapter);

        // MockBukkit has no plugin chunk tickets; a phase destination holds one.
        world = spy(new WorldMock());
        world.setName("arena");
        doReturn(List.of()).when(world).getPluginChunkTickets(anyInt(), anyInt());
        doReturn(true).when(world).addPluginChunkTicket(anyInt(), anyInt(), any());
        doReturn(true).when(world).removePluginChunkTicket(anyInt(), anyInt(), any());
        server.addWorld(world);
        spawnLocation.set(new Location(world, 0, 64, 0));
        music.set(null);
        health = 1000;

        boss = mock(CustomBossEntity.class);
        when(boss.getCustomBossesConfigFields()).thenReturn(first);
        when(boss.getLocation()).thenAnswer(ignored -> new Location(world, 5, 64, 5));
        when(boss.getSpawnLocation()).thenAnswer(ignored -> spawnLocation.get().clone());
        doAnswer(call -> {
            spawnLocation.set(call.getArgument(0));
            return null;
        }).when(boss).setSpawnLocation(any());
        when(boss.getBossMusic()).thenAnswer(ignored -> music.get());
        doAnswer(call -> {
            music.set(call.getArgument(0));
            return null;
        }).when(boss).setBossMusic(any());
        when(boss.getMaxHealth()).thenReturn(1000D);
        when(boss.getHealth()).thenAnswer(ignored -> health);
        when(boss.isValid()).thenReturn(true);
    }

    @AfterEach
    void close() {
        CustomBossEntity.trackableCustomBosses.clear();
        PersistentObjectHandler.shutdown();
        nms.close();
        configs.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @ParameterizedTest
    @EnumSource(value = RemovalReason.class, names = {"PHASE_BOSS_PHASE_END", "PHASE_BOSS_RESET"})
    void aBossThatIsNotPersistentKeepsItsTimeoutAndTracking(RemovalReason phaseChange) {
        CustomBossEntity real = new CustomBossEntity(new CustomBossesConfigFields(
                "event_boss.yml", EntityType.ZOMBIE, true, "Event boss", "10"));
        assertFalse(real.getIsPersistent());
        real.escapeMechanism = server.getScheduler().scheduleSyncDelayedTask(MetadataHandler.PLUGIN, () -> { }, 1000L);
        CustomBossEntity.trackableCustomBosses.add(real);

        real.remove(phaseChange);
        assertTrue(server.getScheduler().isQueued(real.escapeMechanism), "The boss can still escape");
        assertTrue(CustomBossEntity.trackableCustomBosses.contains(real), "The boss can still be tracked");

        real.remove(RemovalReason.BOSS_TIMEOUT);
        assertFalse(server.getScheduler().isQueued(real.escapeMechanism));
        assertFalse(CustomBossEntity.trackableCustomBosses.contains(real));
    }

    @Test
    void aBodyThatCannotSpawnEndsABossThatIsNotPersistent() {
        PhaseBossEntity phases = new PhaseBossEntity(boss);
        doAnswer(ignored -> {
            when(boss.isValid()).thenReturn(false);
            return null;
        }).when(boss).spawn(true);
        hit(phases, 600);
        verify(boss).remove(RemovalReason.OTHER);
    }

    @ParameterizedTest
    @EnumSource(value = RemovalReason.class, names = {"DEATH", "KILL_COMMAND"})
    void theNextFightStartsAtTheOriginalSpawnPoint(RemovalReason end) {
        when(second.getPhaseSpawnLocation()).thenReturn("arena,100.0,64.0,100.0,0.0,0.0");
        PhaseBossEntity phases = new PhaseBossEntity(boss);
        when(boss.getPhaseBossEntity()).thenReturn(phases);
        hit(phases, 600);
        assertEquals(100, spawnLocation.get().getX(), 1e-9);
        health = 500;
        hit(phases, 400);
        assertEquals(100, spawnLocation.get().getX(), 1e-9, "A later phase without its own location stays");

        EliteMobRemoveEvent removal = mock(EliteMobRemoveEvent.class);
        when(removal.getEliteMobEntity()).thenReturn(boss);
        when(removal.getRemovalReason()).thenReturn(end);
        new PhaseBossEntity.PhaseBossEntityListener().onEliteRemove(removal);

        assertTrue(phases.isInFirstPhase());
        assertEquals(new Location(world, 0, 64, 0), spawnLocation.get());
    }

    @Test
    void aSongReplacesTheOneStillPlayingFromTwoPhasesAgo() {
        when(first.getSong()).thenReturn(SONG_A);
        when(third.getSong()).thenReturn(SONG_B);
        CustomMusic songA = mock(CustomMusic.class);
        music.set(songA);
        PhaseBossEntity phases = new PhaseBossEntity(boss);

        hit(phases, 600);
        verify(songA, never()).stop();
        health = 500;
        hit(phases, 400);
        verify(songA).stop();
        assertEquals("song.b", music.get().getName());

        phases.silentReset();
        assertEquals("song.a", music.get().getName(), "The next fight starts with its own song");
    }

    @Test
    void theSameSongPlaysOnThroughASilentPhase() {
        when(first.getSong()).thenReturn(SONG_A);
        when(third.getSong()).thenReturn(SONG_A);
        CustomMusic songA = mock(CustomMusic.class);
        music.set(songA);
        PhaseBossEntity phases = new PhaseBossEntity(boss);
        hit(phases, 600);
        health = 500;
        hit(phases, 400);
        verify(songA, never()).stop();
        assertEquals(songA, music.get());
    }

    @Test
    void theCombatModeAnArenaSetHoldsThroughPhases() {
        CustomBossesConfigFields fields = new CustomBossesConfigFields(
                "arena_boss.yml", EntityType.ZOMBIE, true, "Arena boss", "10");
        CustomBossEntity arenaBoss = new CustomBossEntity(fields);
        arenaBoss.setCustomBossesConfigFields(fields);
        assertFalse(arenaBoss.isNormalizedCombat());
        arenaBoss.setNormalizedCombat();
        arenaBoss.setCustomBossesConfigFields(fields);
        assertTrue(arenaBoss.isNormalizedCombat());
    }

    @Test
    void aNewLevelKeepsTheShareOfHealthLeft() {
        CustomBossEntity leveled = spy(new CustomBossEntity(new CustomBossesConfigFields(
                "dynamic_boss.yml", EntityType.ZOMBIE, true, "Dynamic boss", "dynamic")));
        doNothing().when(leveled).setNormalizedMaxHealth();
        doReturn(4000D).when(leveled).getMaxHealth();
        leveled.setNormalizedCombat();
        leveled.setNormalizedHealth(0.25);
        verify(leveled).setHealth(1000D);
    }

    @Test
    void damageThatIsNotANumberDoesNotEndThePhase() {
        PhaseBossEntity phases = new PhaseBossEntity(boss);
        EliteMobDamagedEvent event = mock(EliteMobDamagedEvent.class);
        when(event.getDamage()).thenReturn(Double.NaN);
        phases.checkPhaseBossSwitch(event);
        verify(event, never()).setCancelled(true);
        assertTrue(phases.isInFirstPhase());
    }

    private void hit(PhaseBossEntity phases, double damage) {
        EliteMobDamagedEvent event = mock(EliteMobDamagedEvent.class);
        when(event.getDamage()).thenReturn(damage);
        phases.checkPhaseBossSwitch(event);
        verify(event).setCancelled(true);
    }

    private static CustomBossesConfigFields phase(String filename) {
        CustomBossesConfigFields fields = mock(CustomBossesConfigFields.class);
        when(fields.getFilename()).thenReturn(filename);
        when(fields.getPhases()).thenReturn(List.of());
        return fields;
    }
}
