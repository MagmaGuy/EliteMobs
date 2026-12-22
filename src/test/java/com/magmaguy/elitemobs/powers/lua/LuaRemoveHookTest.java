package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.api.EliteMobHealEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.powers.scripts.ScriptListener;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        power.getOwnerEntity().getElitePowers().add(power);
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

    @Test
    void healingDuringRemovalCannotRestartTheRuntimeOrDispatchAnotherHook() {
        server.getPluginManager().registerEvents(new ScriptListener(), MetadataHandler.PLUGIN);
        LuaElitePower power = startedPower("""
                return {
                  api_version = 1,
                  on_heal = function(context) context.log.info("unexpected heal") end,
                  on_remove = function(context)
                    context.boss:restore_health(1)
                    context.log.info("removed " .. context.event.reason)
                  end
                }
                """);
        power.getOwnerEntity().remove(RemovalReason.PHASE_BOSS_PHASE_END);
        assertFalse(power.isRuntimeActive());
        assertTrue(logLines.stream().noneMatch(line -> line.contains("unexpected heal")), logLines.toString());
        assertEquals(1, scriptLines().size(), logLines.toString());
        assertTrue(scriptLines().getFirst().contains("removed PHASE_BOSS_PHASE_END"), logLines.toString());
    }

    @Test
    void nestedRemoveAndDespawnInDeathHookDoNotDispatchRemoval() {
        server.getPluginManager().registerEvents(new ScriptListener(), MetadataHandler.PLUGIN);
        LuaElitePower power = startedPower("""
                return {
                  api_version = 1,
                  on_death = function(context)
                    context.boss:remove()
                    context.boss:despawn()
                    context.log.info("died")
                  end,
                  on_remove = function(context) context.log.info("removed") end
                }
                """);
        EliteMobDeathEvent.callAndRemove(power.getOwnerEntity());
        assertEquals(1, scriptLines().size(), logLines.toString());
        assertTrue(scriptLines().getFirst().contains("died"), logLines.toString());
        assertFalse(power.isRuntimeActive());
    }

    /** The interrupt a player holds on the boss ends with it, so on_death and what it schedules still run. */
    @Test
    void aBossKilledWhileInterruptedStillRunsItsDeathHook() {
        server.getPluginManager().registerEvents(new ScriptListener(), MetadataHandler.PLUGIN);
        LuaElitePower power = startedPower("""
                return {
                  api_version = 1,
                  on_death = function(context)
                    context.scheduler:run_after(5, function(context) context.log.info("died later") end)
                  end
                }
                """);
        var interrupt = power.getOwnerEntity().getPowerSuppression()
                .acquire(com.magmaguy.elitemobs.mobconstructor.ElitePowerPauseReason.INTERRUPT);
        EliteMobDeathEvent.callAndRemove(power.getOwnerEntity());
        interrupt.close();
        server.getScheduler().performTicks(10);
        assertEquals(1, scriptLines().size(), logLines.toString());
    }

    @Test
    void shutdownBlocksFreshAndSavedSpawnsButStillRunsSynchronousCleanup() {
        LuaElitePower power = startedPower("""
                local spawn
                return {
                  api_version = 1,
                  on_heal = function(context) spawn = context.world.spawn_entity_at_location end,
                  on_remove = function(context)
                    local pos = {x=2,y=62,z=1}
                    spawn("ZOMBIE",pos,{duration=10})
                    context.world:spawn_entity_at_location("ZOMBIE",pos,{duration=10})
                    context.boss:remove_tag("to_clear")
                    context.log.info("removed " .. context.event.reason)
                  end
                }
                """);
        EliteEntity owner = power.getOwnerEntity();
        owner.addTag("to_clear");
        power.check(new EliteMobHealEvent(owner, 1), owner, null);
        assertTrue(power.isRuntimeActive());
        int before = world.getEntities().size();
        power.closeRuntime(RemovalReason.SHUTDOWN);
        assertEquals(before, world.getEntities().size());
        assertFalse(owner.hasTag("to_clear"), logLines.toString());
        assertTrue(scriptLines().stream().anyMatch(line -> line.contains("removed SHUTDOWN")), logLines.toString());
        assertFalse(power.isRuntimeActive());
    }

    private static final class TestElite extends EliteEntity {
        private TestElite(LivingEntity body) {
            this.livingEntity = body;
            this.maxHealth = 20;
        }
    }
}
