package com.magmaguy.elitemobs.events;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.EventsConfig;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfig;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfigFields;
import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfig;
import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfigFields;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.utils.CommandRunner;
import com.magmaguy.magmacore.util.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The setup turns events on and off without a reload, and an event that never started ends without a trace. */
class EventSettingChangeTest {
    private ServerMock server;
    private final List<AutoCloseable> statics = new ArrayList<>();
    private MockedStatic<EventsConfig> settings;
    private MockedStatic<CommandRunner> commands;

    @BeforeEach void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        settings = track(mockStatic(EventsConfig.class));
        commands = track(mockStatic(CommandRunner.class));
        track(mockStatic(Logger.class));
        var configs = new HashMap<String, CustomEventsConfigFields>();
        configs.put("raid.yml", fields("raid.yml", CustomEvent.EventType.TIMED));
        configs.put("mine.yml", fields("mine.yml", CustomEvent.EventType.BREAK_BLOCK));
        MockedStatic<CustomEventsConfig> events = track(mockStatic(CustomEventsConfig.class));
        events.when(CustomEventsConfig::getCustomEvents).thenReturn(configs);
        MockedStatic<CustomSpawnConfig> spawns = track(mockStatic(CustomSpawnConfig.class));
        spawns.when(() -> CustomSpawnConfig.getCustomEvent("surface.yml")).thenReturn(mock(CustomSpawnConfigFields.class));
        MockedStatic<CustomBossesConfig> bosses = track(mockStatic(CustomBossesConfig.class));
        bosses.when(() -> CustomBossesConfig.getCustomBoss("raider.yml")).thenReturn(mock(CustomBossesConfigFields.class));
        MockedStatic<CustomBossEntity> entities = track(mockStatic(CustomBossEntity.class));
        entities.when(() -> CustomBossEntity.forEvent(any())).thenReturn(mock(CustomBossEntity.class));
    }

    private <T extends AutoCloseable> T track(T mocked) {
        statics.add(mocked);
        return mocked;
    }

    @AfterEach void close() throws Exception {
        TimedEvent.shutdown();
        ActionEvent.shutdown();
        for (AutoCloseable mocked : statics) mocked.close();
        MockBukkit.unmock();
    }

    private static CustomEventsConfigFields fields(String filename, CustomEvent.EventType type) {
        var fields = mock(CustomEventsConfigFields.class);
        when(fields.isEnabled()).thenReturn(true);
        when(fields.getFilename()).thenReturn(filename);
        when(fields.getEventType()).thenReturn(type);
        when(fields.getSpawnType()).thenReturn("surface.yml");
        when(fields.getBossFilenames()).thenReturn(List.of("raider.yml"));
        when(fields.getEventEndCommands()).thenReturn(List.of("say over"));
        return fields;
    }

    private void enable(boolean enabled) {
        settings.when(EventsConfig::isTimedEventsEnabled).thenReturn(enabled);
        settings.when(EventsConfig::isActionEventsEnabled).thenReturn(enabled);
        ActionEvent.initializeBlueprintEvents();
        TimedEvent.initializeBlueprintEvents();
    }

    @Test void theSettingAppliesBothWaysWithoutAReload() {
        enable(false);
        assertTrue(TimedEvent.getBlueprintEvents().isEmpty());

        enable(true);
        enable(true);
        assertEquals(1, TimedEvent.getBlueprintEvents().size());
        int tasks = server.getScheduler().getPendingTasks().size();

        enable(false);
        assertTrue(TimedEvent.getBlueprintEvents().isEmpty());
        assertEquals(tasks - 1, server.getScheduler().getPendingTasks().stream()
                .filter(task -> !task.isCancelled()).count(), "the event picker stopped");
    }

    @Test void anEventThatNeverStartedRunsNoEndCommands() {
        enable(true);
        server.setPlayers(0);
        var blueprint = TimedEvent.getBlueprintEvents().get(0);
        assertEquals(TimedEvent.EventStartResult.SUCCESS, blueprint.instantiateEvent());
        assertEquals(1, TimedEvent.timedEvents.size());

        server.getScheduler().performTicks(5); // Nobody is online, so the search for a place gives up.

        assertTrue(TimedEvent.timedEvents.isEmpty());
        commands.verifyNoInteractions();
    }
}
