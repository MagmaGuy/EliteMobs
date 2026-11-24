package com.magmaguy.elitemobs.combatsystem.displays;

import com.magmaguy.easyminecraftgoals.NMSAdapter;
import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.easyminecraftgoals.internal.FakeText;
import com.magmaguy.easyminecraftgoals.internal.FakeTextSettings;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.config.MobCombatSettingsConfig;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.util.HealthBarText;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The overhead health display draws its rows with MagmaCore's StackedText, which keeps one set of rows per viewer
 * and builds each row through the NMS adapter. Only that adapter is supplied here; the display, its master task and
 * StackedText run unchanged. A viewer who leaves range has their rows removed and gets new ones on return.
 */
class OverheadDisplayLifecycleTest {
    private static final double HEALTH = 20.0;

    private ServerMock server;
    private MockedStatic<MobCombatSettingsConfig> settings;
    private MockedStatic<NMSManager> nms;
    private final List<FakeText> emittedRows = new ArrayList<>();
    private PlayerMock viewer;
    private EliteEntity boss;
    private EliteMobDamagedByPlayerEvent hit;
    /** The rows one viewer gets for this boss: its bar lines, with the numeric line off. */
    private int rowsPerViewer;

    @BeforeEach void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin();
        var world = server.addSimpleWorld("display-lifecycle");
        viewer = server.addPlayer();
        viewer.teleport(new Location(world, 0, 65, 0));
        settings = mockStatic(MobCombatSettingsConfig.class);
        settings.when(MobCombatSettingsConfig::isDisplayVisualHealthBars).thenReturn(true);
        settings.when(MobCombatSettingsConfig::getCombatDisplayTimeoutSeconds).thenReturn(30);
        NMSAdapter adapter = mock(NMSAdapter.class);
        when(adapter.createFakeText(any(Location.class), any(FakeTextSettings.class))).thenAnswer(call -> {
            FakeText row = mock(FakeText.class);
            Location location = call.getArgument(0);
            when(row.getLocation()).thenAnswer(ignored -> location.clone());
            emittedRows.add(row);
            return row;
        });
        nms = mockStatic(NMSManager.class);
        nms.when(NMSManager::getAdapter).thenReturn(adapter);
        var body = mock(LivingEntity.class);
        when(body.getLocation()).thenAnswer(ignored -> new Location(world, 0, 65, 0));
        when(body.getEyeHeight()).thenReturn(1.6);
        boss = mock(EliteEntity.class);
        when(boss.getEliteUUID()).thenReturn(UUID.randomUUID());
        when(boss.isValid()).thenReturn(true);
        when(boss.getLivingEntity()).thenReturn(body);
        when(boss.getHealth()).thenReturn(HEALTH);
        when(boss.getMaxHealth()).thenReturn(HEALTH);
        when(boss.getHealthMultiplier()).thenReturn(1.0);
        hit = mock(EliteMobDamagedByPlayerEvent.class);
        when(hit.getEliteMobEntity()).thenReturn(boss);
        when(hit.getPlayer()).thenReturn(viewer);
        rowsPerViewer = HealthBarText.barLines(HEALTH, HEALTH, 1.0, false).size();
        BossHealthDisplay.startMasterUpdateTask();
    }

    @AfterEach void close() {
        BossHealthDisplay.shutdown();
        if (nms != null) nms.close();
        if (settings != null) settings.close();
        MockBukkit.unmock();
    }

    @Test void removedDisplayCannotReappearWhenTheSameLogicalBossHasANewPhase() {
        var displays = new BossHealthDisplay();
        displays.onDamage(hit);
        // Phase changes remove the display and synchronously respawn the same logical boss.
        BossHealthDisplay.removeDisplay(boss);
        displays.onDamage(hit);
        server.getScheduler().performOneTick();

        assertEquals(rowsPerViewer, emittedRows.size(), "Only the current phase's display may emit rows");
        for (FakeText row : emittedRows) verify(row).displayTo(viewer);
        BossHealthDisplay.removeDisplay(boss);
        for (FakeText row : emittedRows) verify(row).remove();
        server.getScheduler().performOneTick();
        assertEquals(rowsPerViewer, emittedRows.size(), "Cleanup must remain final after queued work drains");
    }

    @Test void shutdownInvalidatesAlreadyQueuedRefreshes() {
        new BossHealthDisplay().onDamage(hit);
        BossHealthDisplay.shutdown();
        server.getScheduler().performOneTick();
        assertEquals(0, emittedRows.size());
    }

    @Test void viewersEnteringAndLeavingRangeReconcileWithoutAnotherHealthChange() {
        new BossHealthDisplay().onDamage(hit);
        server.getScheduler().performOneTick();
        List<FakeText> firstRows = List.copyOf(emittedRows);
        assertEquals(rowsPerViewer, firstRows.size(), "A viewer in range gets the rows");
        var near = viewer.getLocation();

        viewer.teleport(near.clone().add(100, 0, 0));
        server.getScheduler().performOneTick();
        for (FakeText row : firstRows) verify(row).remove();
        assertEquals(rowsPerViewer, emittedRows.size(), "A viewer out of range gets no rows");

        viewer.teleport(near);
        server.getScheduler().performOneTick();
        List<FakeText> returnedRows = emittedRows.subList(rowsPerViewer, emittedRows.size());
        assertEquals(rowsPerViewer, returnedRows.size(), "A returning viewer gets the rows again, with no hit in between");
        for (FakeText row : returnedRows) verify(row).displayTo(viewer);
    }
}
