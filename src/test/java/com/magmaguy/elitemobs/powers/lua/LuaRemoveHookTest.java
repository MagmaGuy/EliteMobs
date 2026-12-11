package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.powers.LuaPowerConfigFields;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.MagmaCore;
import com.magmaguy.magmacore.scripting.ScriptDefinition;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins on_remove: it runs once, with the removal reason, for a removal other than death; never
 * for a death (on_death covers that) and never when the runtime only stops or restarts.
 */
class LuaRemoveHookTest {
    private static final String SCRIPT = """
            return {
              api_version = 1,
              on_remove = function(context)
                context.log.info("removed " .. context.event.reason .. " alive=" .. tostring(context.boss:is_alive()))
              end,
              on_death = function(context)
                context.log.info("died")
              end
            }
            """;
    private static final String FAILING_SCRIPT = """
            return {
              api_version = 1,
              on_remove = function(context)
                error("cleanup went wrong")
              end
            }
            """;

    private ServerMock server;
    private WorldMock world;
    private JavaPlugin previousPlugin;
    private final List<String> logLines = new ArrayList<>();
    private final Handler capture = new Handler() {
        @Override public void publish(LogRecord record) { logLines.add(record.getMessage()); }
        @Override public void flush() { }
        @Override public void close() { }
    };

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("world");
        previousPlugin = MetadataHandler.PLUGIN;
        MetadataHandler.PLUGIN = MockBukkit.loadWith(PluginMock.class, new ByteArrayInputStream("""
                name: LuaRemoveHookTest
                version: 1
                main: org.mockbukkit.mockbukkit.plugin.PluginMock
                """.getBytes(StandardCharsets.UTF_8)));
        MagmaCore.createInstance(MetadataHandler.PLUGIN);
        server.getLogger().addHandler(capture);
    }

    @AfterEach
    void tearDown() {
        server.getLogger().removeHandler(capture);
        MetadataHandler.PLUGIN = previousPlugin;
        MockBukkit.unmock();
    }

    private LuaElitePower startedPower(String source) {
        ScriptDefinition definition = ScriptDefinition.validate("remove_hook_test.lua", null, source,
                new EliteMobsScriptProvider(null));
        LuaElitePower power = new LuaElitePower(new LuaPowerConfigFields("remove_hook_test.lua", null, definition));
        Zombie body = world.spawn(world.getSpawnLocation(), Zombie.class);
        power.setOwnerEntity(new TestElite(body));
        power.startRuntimeOrThrow();
        return power;
    }

    private List<String> scriptLines() {
        return logLines.stream().filter(line -> line.contains("removed") || line.contains("died")
                || line.contains("cleanup went wrong")).toList();
    }

    @Test
    void aRemovalRunsOnRemoveOnceWithItsReasonWhileTheBodyIsStillThere() {
        LuaElitePower power = startedPower(SCRIPT);
        power.closeRuntime(RemovalReason.KILL_COMMAND);
        power.closeRuntime(RemovalReason.OTHER);
        power.closeRuntime();
        assertEquals(1, scriptLines().size(), scriptLines().toString());
        assertTrue(scriptLines().get(0).contains("removed KILL_COMMAND alive=true"), scriptLines().toString());
    }

    @Test
    void aDeathDoesNotRunOnRemove() {
        LuaElitePower power = startedPower(SCRIPT);
        power.closeRuntime(RemovalReason.DEATH);
        power.closeRuntime(RemovalReason.OTHER);
        assertEquals(List.of(), scriptLines());
    }

    @Test
    void stoppingTheRuntimeWithoutARemovalDoesNotRunOnRemove() {
        LuaElitePower power = startedPower(SCRIPT);
        power.closeRuntime();
        assertEquals(List.of(), scriptLines());
    }

    @Test
    void anErrorInOnRemoveIsLoggedAndTheRuntimeStillShutsDown() {
        LuaElitePower power = startedPower(FAILING_SCRIPT);
        power.closeRuntime(RemovalReason.OTHER);
        assertTrue(scriptLines().stream().anyMatch(line -> line.contains("cleanup went wrong")), logLines.toString());
        assertTrue(!power.isRuntimeActive());
    }

    private static final class TestElite extends EliteEntity {
        private TestElite(LivingEntity body) {
            this.livingEntity = body;
        }
    }
}
