package com.magmaguy.elitemobs.npcs;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.npcs.NPCsConfigFields;
import com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler;
import com.magmaguy.elitemobs.npcs.scripts.EliteMobsNPCScriptProvider;
import com.magmaguy.elitemobs.npcs.scripts.NPCScriptManager;
import com.magmaguy.magmacore.MagmaCore;
import com.magmaguy.magmacore.scripting.ScriptDefinition;
import org.bukkit.Location;
import org.bukkit.entity.Villager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Starting an NPC's scripts and what /em remove writes. No world is loaded, so these NPCs don't spawn by themselves. */
class NPCLifecycleTest {
    private static final Location UNLOADED = new Location(null, 1, 64, 1);

    private final List<String> log = new ArrayList<>();
    private final Handler capture = new Handler() {
        @Override public void publish(LogRecord record) { log.add(record.getMessage()); }
        @Override public void flush() { }
        @Override public void close() { }
    };
    private ServerMock server;
    private JavaPlugin previousPlugin;
    private NPCsConfigFields fields;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        previousPlugin = MetadataHandler.PLUGIN;
        MetadataHandler.PLUGIN = MockBukkit.loadWith(PluginMock.class, new ByteArrayInputStream("""
                name: NPCLifecycleTest
                version: 1
                main: org.mockbukkit.mockbukkit.plugin.PluginMock
                """.getBytes(StandardCharsets.UTF_8)));
        MagmaCore.createInstance(MetadataHandler.PLUGIN);
        server.getLogger().addHandler(capture);
        fields = mock(NPCsConfigFields.class);
        when(fields.isEnabled()).thenReturn(true);
        when(fields.getFilename()).thenReturn("guide.yml");
        when(fields.getInteractionType()).thenReturn(NPCInteractions.NPCInteractionType.NONE);
    }

    @AfterEach
    void close() {
        server.getLogger().removeHandler(capture);
        PersistentObjectHandler.shutdown();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = previousPlugin;
    }

    @Test
    void aScriptWithOnlyATickHookTicks() throws ReflectiveOperationException {
        ScriptDefinition definition = ScriptDefinition.validate("ticker.lua", null, """
                return {
                  api_version = 1,
                  on_game_tick = function(context) context.log.info("tick") end
                }
                """, new EliteMobsNPCScriptProvider(null));
        when(fields.getScripts()).thenReturn(List.of("ticker"));
        NPCEntity npc = new NPCEntity(fields, UNLOADED);
        Villager body = mock(Villager.class);
        when(body.isValid()).thenReturn(true);
        Field villager = NPCEntity.class.getDeclaredField("villager");
        villager.setAccessible(true);
        villager.set(npc, body);
        try (var scripts = mockStatic(NPCScriptManager.class)) {
            scripts.when(() -> NPCScriptManager.getDefinition("ticker.lua")).thenReturn(definition);
            Method initialize = NPCEntity.class.getDeclaredMethod("initializeScripts");
            initialize.setAccessible(true);
            initialize.invoke(npc);
        }
        server.getScheduler().performTicks(5);
        assertTrue(log.stream().anyMatch(line -> line.contains("tick")), log.toString());

        npc.remove(RemovalReason.SHUTDOWN);
        log.clear();
        server.getScheduler().performTicks(5);
        assertEquals(List.of(), log);
    }

    /** The file describes the NPC of every later instance too. */
    @Test
    void removingADungeonCopyLeavesTheFileAlone() {
        new NPCEntity(fields, UNLOADED).remove(RemovalReason.REMOVE_COMMAND);

        when(fields.getLocations()).thenReturn(new ArrayList<>(List.of("dungeon,1,64,1,0,0")));
        new NPCEntity(fields, UNLOADED).remove(RemovalReason.REMOVE_COMMAND);

        verify(fields, never()).setEnabled(anyBoolean());
        verify(fields, never()).removeNPC(any());
    }

    @Test
    void removingAPlacedNpcStillDeletesItsPlacement() {
        when(fields.getLocations()).thenReturn(new ArrayList<>(List.of("village,1,64,1,0,0")));
        new NPCEntity(fields, "village,1,64,1,0,0").remove(RemovalReason.REMOVE_COMMAND);
        verify(fields).removeNPC("village,1,64,1,0,0");

        when(fields.getLocations()).thenReturn(null);
        new NPCEntity(fields, "village,1,64,1,0,0").remove(RemovalReason.REMOVE_COMMAND);
        verify(fields).setEnabled(false);
    }
}
