package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.easyminecraftgoals.NMSAdapter;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobDamagedEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import org.bukkit.Location;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** A phase boss's fight health adds up every phase it went through, each at its own maximum health. */
class PhaseEncounterHealthTest {
    private MockedStatic<CustomBossesConfig> configs;
    private MockedStatic<NMSManager> nms;
    private ServerMock server;
    private NMSAdapter adapter;
    private boolean destinationTicking = true;
    private CustomBossEntity boss;
    private PhaseBossEntity phases;
    private double maxHealth;
    private double health;

    @BeforeEach void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        CustomBossesConfigFields first = phase("first.yml");
        when(first.getPhases()).thenReturn(List.of("second.yml:0.5", "third.yml:0.2"));
        CustomBossesConfigFields second = phase("second.yml");
        CustomBossesConfigFields third = phase("third.yml");
        configs = mockStatic(CustomBossesConfig.class);
        configs.when(() -> CustomBossesConfig.getCustomBoss("second.yml")).thenReturn(second);
        configs.when(() -> CustomBossesConfig.getCustomBoss("third.yml")).thenReturn(third);

        adapter = mock(NMSAdapter.class);
        when(adapter.isPositionEntityTicking(any())).thenAnswer(ignored -> destinationTicking);
        nms = mockStatic(NMSManager.class);
        nms.when(NMSManager::getAdapter).thenReturn(adapter);

        // MockBukkit has no plugin chunk tickets; a phase destination holds one.
        WorldMock world = spy(new WorldMock());
        doReturn(List.of()).when(world).getPluginChunkTickets(anyInt(), anyInt());
        doReturn(true).when(world).addPluginChunkTicket(anyInt(), anyInt(), any());
        doReturn(true).when(world).removePluginChunkTicket(anyInt(), anyInt(), any());
        server.addWorld(world);
        Location location = new Location(world, 0, 64, 0);

        boss = mock(CustomBossEntity.class);
        when(boss.getCustomBossesConfigFields()).thenReturn(first);
        when(boss.getLocation()).thenAnswer(ignored -> location.clone());
        when(boss.getSpawnLocation()).thenAnswer(ignored -> location.clone());
        when(boss.getMaxHealth()).thenAnswer(ignored -> maxHealth);
        when(boss.getHealth()).thenAnswer(ignored -> health);
        when(boss.isValid()).thenReturn(true);
        phases = new PhaseBossEntity(boss);
    }

    @AfterEach void close() {
        phases.silentReset();
        nms.close();
        configs.close();
        MockBukkit.unmock();
    }

    @Test void aBossWithoutPhaseSwitchesIsItsOwnMaxHealth() {
        maxHealth = 1000;
        assertEquals(1000, phases.getEncounterMaxHealth(), 1e-9);
    }

    @Test void eachFinishedPhaseCountsTheHealthItHeldAtItsOwnMaximum() {
        // The first phase, 1,000 health, gives way at half: 500 of the fight.
        maxHealth = 1000;
        health = 1000;
        hit(600);
        maxHealth = 4000;
        // The second phase starts at half of its 4,000.
        assertEquals(500 + 2000, phases.getEncounterMaxHealth(), 1e-9);

        // It gives way at a fifth: 1,200 more, and the third phase starts at a fifth of its 500.
        health = 2000;
        hit(1300);
        maxHealth = 500;
        assertEquals(500 + 1200 + 100, phases.getEncounterMaxHealth(), 1e-9);
    }

    @Test void aFreshFightStartsFromTheFirstPhaseAgain() {
        maxHealth = 1000;
        health = 1000;
        hit(600);
        maxHealth = 4000;
        phases.resetToFirstPhase();
        maxHealth = 1000;
        assertEquals(1000, phases.getEncounterMaxHealth(), 1e-9);

        hit(600);
        maxHealth = 4000;
        phases.silentReset();
        maxHealth = 1000;
        assertEquals(1000, phases.getEncounterMaxHealth(), 1e-9);
    }

    /**
     * A boss that is not persistent ends its instance when the phase switch removes the outgoing body, and that
     * silently resets the phases; the finished phase must still count.
     */
    @Test void aNonPersistentBossKeepsItsFinishedPhases() {
        doAnswer(ignored -> {
            phases.silentReset();
            return null;
        }).when(boss).remove(RemovalReason.PHASE_BOSS_PHASE_END);
        maxHealth = 1000;
        health = 1000;
        hit(600);
        maxHealth = 4000;
        assertEquals(500 + 2000, phases.getEncounterMaxHealth(), 1e-9);

        health = 2000;
        hit(1300);
        maxHealth = 500;
        assertEquals(500 + 1200 + 100, phases.getEncounterMaxHealth(), 1e-9);
    }

    /** A phase switch that waits for its destination chunk counts the finished phase once it happens. */
    @Test void aDeferredSwitchCountsTheFinishedPhaseWhenItCompletes() {
        maxHealth = 1000;
        health = 1000;
        destinationTicking = false;
        hit(600);
        assertEquals(1000, phases.getEncounterMaxHealth(), 1e-9);

        destinationTicking = true;
        server.getScheduler().performOneTick();
        maxHealth = 4000;
        assertEquals(500 + 2000, phases.getEncounterMaxHealth(), 1e-9);
    }

    /** A refused switch keeps the boss in its phase, so nothing is added. */
    @Test void aRefusedSwitchAddsNothing() {
        maxHealth = 1000;
        health = 1000;
        nms.when(NMSManager::getAdapter).thenReturn(null);
        hit(600);
        assertEquals(1000, phases.getEncounterMaxHealth(), 1e-9);
    }

    /** Damage cleared mid-fight counts from zero again, so it is measured from the current phase only. */
    @Test void forgettingFinishedPhasesLeavesTheCurrentPhase() {
        maxHealth = 1000;
        health = 1000;
        hit(600);
        maxHealth = 4000;
        phases.forgetFinishedPhases();
        assertEquals(2000, phases.getEncounterMaxHealth(), 1e-9);
    }

    /** The custom boss reports the fight's health; one without phases keeps its max health. */
    @Test void customBossesReportTheirFightsHealth() {
        maxHealth = 1000;
        health = 1000;
        hit(600);
        maxHealth = 4000;
        CustomBossEntity phased = mock(CustomBossEntity.class, CALLS_REAL_METHODS);
        phased.phaseBossEntity = phases;
        assertEquals(2500, phased.getEncounterMaxHealth(), 1e-9);

        CustomBossEntity plain = mock(CustomBossEntity.class, CALLS_REAL_METHODS);
        doReturn(321D).when(plain).getMaxHealth();
        assertEquals(321, plain.getEncounterMaxHealth(), 1e-9);
    }

    private void hit(double damage) {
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
