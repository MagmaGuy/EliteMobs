package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobSpawnEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.powers.LuaPowerConfigFields;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.MagmaCore;
import com.magmaguy.magmacore.scripting.ScriptDefinition;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Calls whose result differed from what their arguments say. The boss stands at 0, 65, 0. */
class LuaBossScriptApiTest {
    private final List<String> log = new ArrayList<>();
    private final Handler capture = new Handler() {
        @Override public void publish(LogRecord record) { log.add(record.getMessage()); }
        @Override public void flush() { }
        @Override public void close() { }
    };
    private ServerMock server;
    private WorldMock world;
    private JavaPlugin previousPlugin;
    private TestElite boss;
    private LuaElitePower power;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("world");
        previousPlugin = MetadataHandler.PLUGIN;
        MetadataHandler.PLUGIN = MockBukkit.loadWith(PluginMock.class, new ByteArrayInputStream("""
                name: LuaBossScriptApiTest
                version: 1
                main: org.mockbukkit.mockbukkit.plugin.PluginMock
                """.getBytes(StandardCharsets.UTF_8)));
        MagmaCore.createInstance(MetadataHandler.PLUGIN);
        server.getLogger().addHandler(capture);
        boss = new TestElite(world.spawn(new Location(world, 0, 65, 0), Zombie.class));
    }

    @AfterEach
    void close() {
        if (power != null) power.closeRuntime();
        server.getLogger().removeHandler(capture);
        MetadataHandler.PLUGIN = previousPlugin;
        MockBukkit.unmock();
    }

    /** EliteMobs tracks a boss once its spawn event is over. */
    @Test
    void aBossKnowsItIsAnEliteWhileItSpawns() {
        onSpawn("""
                context.boss:set_healing(true)
                context.log.info("elite=" .. tostring(context.boss.is_elite) .. " healing=" .. tostring(context.boss:is_healing()))
                """);
        assertLogged("elite=true healing=true");
        assertTrue(boss.isHealing());
    }

    @Test
    void resettingTheNameOfAnOrdinaryMobDoesNotNameIt() {
        onSpawn("""
                context.world:spawn_entity_at_location("PIG", context.boss:get_location()):reset_custom_name()
                context.log.info("done")
                """);
        assertLogged("done");
        Entity pig = world.getEntities().stream().filter(entity -> entity.getType().name().equals("PIG")).findFirst().orElseThrow();
        assertNull(pig.getCustomName());
    }

    @ParameterizedTest
    @CsvSource({"'zone, \"FLAME\"',0.1", "'zone, \"FLAME\", 0.7',0.7"})
    void particlesTowardTheBossHaveADefaultSpeed(String arguments, double speed) {
        onSpawn("""
                local zone = { kind = "sphere", radius = 4, origin = context.boss:get_location() }
                local particles = context.boss:get_particles_toward_self(%s)
                context.log.info("speed=" .. particles[1].speed)
                """.formatted(arguments));
        assertLogged("speed=" + speed);
    }

    /** Yaw 0 faces +Z. */
    @Test
    void aZoneWithALengthReachesThatFarAhead() {
        onSpawn("""
                local origin = em.create_location(0, 65, 0, "world", 0, 0)
                local ray = { kind = "static_ray", origin = origin, length = 10, thickness = 0.5 }
                local cone = { kind = "cone", origin = origin, length = 10, radius = 3 }
                local function at(zone, z) return tostring(context.zones:zone_contains(zone, em.create_location(0, 65, z, "world"))) end
                context.log.info("ray " .. at(ray, 9) .. " " .. at(ray, 12) .. " cone " .. at(cone, 9) .. " " .. at(cone, 12))
                """);
        assertLogged("ray true false cone true false");
    }

    /** The origin moves from x 20 to x 30. The other end has no end location, so the pig there stays in the ray. */
    @Test
    void aTranslatingRayKeepsAnEndpointWithoutAnEndLocationWhereItIs() {
        world.spawn(new Location(world, 20, 65, 10), org.bukkit.entity.Pig.class);
        onSpawn("""
                context.zones:watch_zone({
                  kind = "translating_ray", thickness = 0.5, animation_duration = 5,
                  origin = em.create_location(20, 65, 0, "world"), origin_end = em.create_location(30, 65, 0, "world"),
                  destination = em.create_location(20, 65, 10, "world")
                }, {
                  on_enter = function() context.log.info("entered") end,
                  on_leave = function() context.log.info("left") end
                })
                """);
        server.getScheduler().performTicks(12);
        assertLogged("entered");
        assertTrue(log.stream().noneMatch(line -> line.contains("left")), log.toString());
    }

    /** Nothing cleans up after a script once the server stops, so on_remove cannot leave these behind. */
    @Test
    void theShutdownHookCannotLeaveAnythingInTheWorld() {
        power = power("""
                return {
                  api_version = 1,
                  on_remove = function(context)
                    local world = context.world
                    world:spawn_entity("PIG", 1, 65, 1)
                    world:drop_item(1, 65, 1, "DIAMOND", 1)
                    world:spawn_firework(1, 65, 1, {"RED"})
                    world:strike_lightning(1, 65, 1)
                    world:place_temporary_block(1, 65, 1, "STONE", 20)
                    context.log.info("cleaned up")
                  end
                }
                """);
        int before = world.getEntities().size();
        power.closeRuntime(RemovalReason.SHUTDOWN);
        assertLogged("cleaned up");
        server.getScheduler().performTicks(2);
        assertEquals(before, world.getEntities().size());
        assertTrue(world.getBlockAt(1, 65, 1).getType().isAir());
    }

    private void onSpawn(String body) {
        power = power("return { api_version = 1, on_spawn = function(context)\n" + body + "\nend }");
        power.check(new EliteMobSpawnEvent(boss), boss, null);
    }

    private LuaElitePower power(String source) {
        ScriptDefinition definition = ScriptDefinition.validate("api_test.lua", null, source, new EliteMobsScriptProvider(null));
        LuaElitePower created = new LuaElitePower(new LuaPowerConfigFields("api_test.lua", null, definition));
        created.setOwnerEntity(boss);
        boss.getElitePowers().add(created);
        created.startRuntimeOrThrow();
        return created;
    }

    private void assertLogged(String text) {
        assertTrue(log.stream().anyMatch(line -> line.contains(text)), log.toString());
    }

    private static final class TestElite extends EliteEntity {
        private TestElite(LivingEntity body) {
            livingEntity = body;
            maxHealth = 20;
        }
    }
}
