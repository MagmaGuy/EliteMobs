package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobSpawnEvent;
import com.magmaguy.elitemobs.config.powers.LuaPowerConfigFields;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.MagmaCore;
import com.magmaguy.magmacore.scripting.ScriptDefinition;
import com.magmaguy.magmacore.scripting.ScriptInstance;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaString;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaTable;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaValue;
import org.bukkit.Location;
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
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every read of context.boss makes a table of its own, which a script may change and keep. */
class LuaBossTableTest {
    private final List<String> log = new ArrayList<>();
    private final Handler capture = new Handler() {
        @Override public void publish(LogRecord record) { log.add(record.getMessage()); }
        @Override public void flush() { }
        @Override public void close() { }
    };
    private ServerMock server;
    private JavaPlugin previousPlugin;
    private TestElite boss;
    private LuaElitePower power;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        WorldMock world = server.addSimpleWorld("world");
        previousPlugin = MetadataHandler.PLUGIN;
        MetadataHandler.PLUGIN = MockBukkit.loadWith(PluginMock.class, new ByteArrayInputStream("""
                name: LuaBossTableTest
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

    @Test
    void twoBossTablesListTheSameMembersAndShareNone() {
        ScriptableBoss scriptable = new ScriptableBoss(boss);
        ScriptInstance instance = new ScriptInstance(definition("return { api_version = 1, on_spawn = function() end }"), scriptable);
        LuaTable first = scriptable.buildContextTable(instance), second = scriptable.buildContextTable(instance);
        assertArrayEquals(names(first), names(second));
        assertTrue(names(first).length > 100);
        for (LuaValue name : first.keys()) {
            LuaValue member = first.get(name);
            if (member.isfunction() || member.istable()) assertNotSame(member, second.get(name), name.tojstring());
        }
        first.set("name", LuaValue.valueOf("changed"));
        first.set("get_location", LuaValue.NIL);
        assertFalse(second.get("name").raweq(LuaValue.valueOf("changed")));
        assertTrue(second.get("get_location").isfunction());
    }

    /** The answers the death-phase guard remembers are per member name, and hold nothing of the boss they came from. */
    @Test
    void theDeathPhaseGuardRemembersOnlyMemberNames() throws ReflectiveOperationException {
        ScriptableBoss scriptable = new ScriptableBoss(boss);
        LuaTable table = scriptable.buildContextTable(new ScriptInstance(
                definition("return { api_version = 1, on_spawn = function() end }"), scriptable));
        Field field = LuaBossTableBuilder.class.getDeclaredField("RUNS_IN_DEATH_PHASE");
        field.setAccessible(true);
        Map<?, ?> remembered = (Map<?, ?>) field.get(null);
        assertTrue(remembered.containsKey(LuaValue.valueOf("get_location")));
        remembered.forEach((name, runs) -> {
            assertSame(LuaString.class, name.getClass());
            assertEquals(LuaBossTableBuilder.runsInDeathPhase(((LuaString) name).tojstring()), runs);
            assertTrue(table.get((LuaString) name).isfunction(), name.toString());
        });
    }

    @Test
    void aTableAScriptKeptStillAnswersOnceTheBossIsGone() {
        power = power("""
                return {
                  api_version = 1,
                  on_spawn = function(context)
                    local kept = context.boss
                    kept.note = "mine"
                    context.scheduler:run_after(5, function(later)
                      context.log.info("note=" .. kept.note .. " fresh=" .. tostring(later.boss.note)
                        .. " alive=" .. tostring(kept:is_alive()) .. " same=" .. tostring(kept == later.boss))
                    end)
                  end
                }
                """);
        power.check(new EliteMobSpawnEvent(boss), boss, null);
        boss.getLivingEntity().remove();
        server.getScheduler().performTicks(8);
        assertTrue(log.stream().anyMatch(line -> line.contains("note=mine fresh=nil alive=false same=false")), log.toString());
    }

    private static String[] names(LuaTable table) {
        LuaValue[] keys = table.keys();
        String[] names = new String[keys.length];
        for (int i = 0; i < keys.length; i++) names[i] = keys[i].tojstring();
        return names;
    }

    private static ScriptDefinition definition(String source) {
        return ScriptDefinition.validate("table_test.lua", null, source, new EliteMobsScriptProvider(null));
    }

    private LuaElitePower power(String source) {
        LuaElitePower created = new LuaElitePower(new LuaPowerConfigFields("table_test.lua", null, definition(source)));
        created.setOwnerEntity(boss);
        boss.getElitePowers().add(created);
        created.startRuntimeOrThrow();
        return created;
    }

    private static final class TestElite extends EliteEntity {
        private TestElite(LivingEntity body) {
            livingEntity = body;
            maxHealth = 20;
        }
    }
}
