package com.magmaguy.elitemobs.scripting;

import com.magmaguy.magmacore.shaded.luaj.vm2.LuaTable;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaValue;
import com.magmaguy.magmacore.shaded.luaj.vm2.Varargs;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class FreeMinecraftModelsMobBehaviorsTest {
    private static final UUID BODY = UUID.fromString("0f0e0d0c-0b0a-4908-8706-050403020100");
    private static final UUID ELITE = UUID.fromString("11111111-2222-4333-8444-555555555555");

    /** Writes down what it is asked and answers as set. */
    private static final class Recorder implements FreeMinecraftModelsMobBehaviors.Gateway {
        final List<String> asked = new ArrayList<>();
        String refusal;
        boolean overridden;

        @Override
        public String override(LivingEntity mob, List<String> behaviors, UUID owner, long durationTicks,
                               Map<String, Map<String, Object>> settings) {
            asked.add("override " + behaviors + " owner=" + owner + " ticks=" + durationTicks + " " + settings);
            return refusal;
        }

        @Override
        public boolean restore(LivingEntity mob) {
            asked.add("restore");
            return overridden;
        }

        @Override
        public boolean overridden(Entity entity) {
            return overridden;
        }
    }

    private static LuaTable tableOf(LivingEntity mob, Recorder gateway, boolean managed) {
        LuaTable table = new LuaTable();
        FreeMinecraftModelsMobBehaviors.addTo(table, mob, gateway, entity -> managed);
        return table;
    }

    @Test
    void aScriptsCallReachesTheMobBehaviorsAsPlainValues() {
        Recorder gateway = new Recorder();
        LuaTable zombie = tableOf(mock(LivingEntity.class), gateway, false);
        LuaTable guardian = new LuaTable();
        guardian.set("chase_speed", 1.6);
        LuaTable settings = new LuaTable();
        settings.set("guardian", guardian);
        LuaTable options = new LuaTable();
        options.set("owner", BODY.toString());
        options.set("duration", 600);
        options.set("settings", settings);

        Varargs answer = zombie.invokemethod("override_ai", LuaValue.varargsOf(
                LuaValue.listOf(new LuaValue[]{LuaValue.valueOf("guardian"), LuaValue.valueOf("wander")}), options));

        assertTrue(answer.arg1().toboolean());
        assertEquals(1, answer.narg());
        assertEquals(List.of("override [guardian, wander] owner=" + BODY + " ticks=600 {guardian={chase_speed=1.6}}"),
                gateway.asked);
    }

    @Test
    void aRefusalComesBackAsFalseAndTheReason() {
        Recorder gateway = new Recorder();
        gateway.refusal = "There is no mob behavior 'gaurdian'";
        Varargs answer = tableOf(mock(LivingEntity.class), gateway, false)
                .invokemethod("override_ai", LuaValue.valueOf("gaurdian"));
        assertFalse(answer.arg1().toboolean());
        assertEquals("There is no mob behavior 'gaurdian'", answer.arg(2).tojstring());
    }

    @Test
    void anEliteOrNpcIsRefusedWithoutAskingFreeMinecraftModels() {
        Recorder gateway = new Recorder();
        Varargs answer = tableOf(mock(LivingEntity.class), gateway, true)
                .invokemethod("override_ai", LuaValue.valueOf("guardian"));
        assertFalse(answer.arg1().toboolean());
        assertEquals(FreeMinecraftModelsMobBehaviors.MANAGED, answer.arg(2).tojstring());
        assertTrue(gateway.asked.isEmpty());
    }

    @Test
    void aBossAsOwnerIsNamedByItsBodyNotItsEliteId() {
        Recorder gateway = new Recorder();
        // A boss table's uuid is the elite's own id; a boss power's entity table carries the body's beside it.
        LuaTable boss = new LuaTable();
        boss.set("uuid", ELITE.toString());
        boss.rawset("__bukkit_uuid", LuaValue.valueOf(BODY.toString()));
        LuaTable options = new LuaTable();
        options.set("owner", boss);
        tableOf(mock(LivingEntity.class), gateway, false)
                .invokemethod("override_ai", LuaValue.varargsOf(LuaValue.valueOf("guardian"), options));
        assertEquals(List.of("override [guardian] owner=" + BODY + " ticks=0 {}"), gateway.asked);

        // A table with only a uuid, as other EliteMobs scripts build them, is taken at its word.
        gateway.asked.clear();
        LuaTable plain = new LuaTable();
        plain.set("uuid", ELITE.toString());
        options.set("owner", plain);
        tableOf(mock(LivingEntity.class), gateway, false)
                .invokemethod("override_ai", LuaValue.varargsOf(LuaValue.valueOf("guardian"), options));
        assertEquals(List.of("override [guardian] owner=" + ELITE + " ticks=0 {}"), gateway.asked);
    }

    @Test
    void restoreAndTheOverriddenFlagFollowTheMobBehaviors() {
        Recorder gateway = new Recorder();
        LuaTable zombie = tableOf(mock(LivingEntity.class), gateway, false);
        assertFalse(zombie.get("ai_overridden").toboolean());
        assertFalse(zombie.invokemethod("restore_ai").arg1().toboolean());

        gateway.overridden = true;
        // Read afresh each time, not kept from when the table was built.
        assertTrue(zombie.get("ai_overridden").toboolean());
        assertTrue(zombie.invokemethod("restore_ai").arg1().toboolean());
    }

    @Test
    void anEliteCanStillBeGivenItsAiBack() {
        Recorder gateway = new Recorder();
        gateway.overridden = true;
        assertTrue(tableOf(mock(LivingEntity.class), gateway, true).invokemethod("restore_ai").arg1().toboolean());
    }

    @Test
    void aPlayersTableIsLeftAsItIs() {
        LuaTable table = tableOf(mock(Player.class), new Recorder(), false);
        assertTrue(table.get("override_ai").isnil());
        assertTrue(table.get("restore_ai").isnil());
        assertTrue(table.get("ai_overridden").isnil());
    }

    @Test
    void aBadlyShapedCallIsAnErrorForTheScript() {
        LuaTable zombie = tableOf(mock(LivingEntity.class), new Recorder(), false);
        assertThrows(RuntimeException.class, () -> zombie.invokemethod("override_ai", new LuaTable()));
    }

    // The by-name call into the other plugin's jar, against a class shaped like FreeMinecraftModels' API.

    public static final class FakeApi {
        static String lastCall;

        private FakeApi() {
        }

        public static String overrideAI(LivingEntity mob, List<String> behaviors, UUID owner, long durationTicks,
                                        Map<String, Map<String, Object>> settings) {
            lastCall = behaviors + " " + owner + " " + durationTicks;
            return behaviors.contains("missing") ? "There is no mob behavior 'missing'" : null;
        }

        public static boolean isAIOverridden(Entity entity) {
            return true;
        }

        public static boolean restoreAI(LivingEntity mob) {
            throw new IllegalArgumentException("the mob is gone");
        }
    }

    private static final Class<?>[] OVERRIDE =
            {LivingEntity.class, List.class, UUID.class, long.class, Map.class};

    private static FreeMinecraftModelsMobBehaviors.Answer call(String className, String method, Class<?>[] parameters,
                                                                Object... arguments) {
        return FreeMinecraftModelsMobBehaviors.call(
                FreeMinecraftModelsMobBehaviorsTest.class.getClassLoader(), className, method, parameters, arguments);
    }

    @Test
    void aMethodOfTheOtherJarIsCalledByNameWithPlainArguments() {
        FreeMinecraftModelsMobBehaviors.Answer accepted = call(FakeApi.class.getName(), "overrideAI", OVERRIDE,
                mock(LivingEntity.class), List.of("guardian"), BODY, 600L, Map.of());
        assertTrue(accepted.reached());
        assertNull(accepted.value());
        assertEquals("[guardian] " + BODY + " 600", FakeApi.lastCall);

        FreeMinecraftModelsMobBehaviors.Answer refused = call(FakeApi.class.getName(), "overrideAI", OVERRIDE,
                mock(LivingEntity.class), List.of("missing"), null, 0L, Map.of());
        assertEquals("There is no mob behavior 'missing'", refused.value());

        assertEquals(Boolean.TRUE, call(FakeApi.class.getName(), "isAIOverridden", new Class<?>[]{Entity.class},
                mock(Entity.class)).value());
    }

    @Test
    void aJarWithoutTheClassOrTheMethodIsNotReached() {
        // A FreeMinecraftModels from before mob behaviors: the class is absent. The test classpath's own FMM now has
        // MobBehaviorAPI, so the absent class is named here rather than borrowed from an old jar.
        assertFalse(call("com.magmaguy.freeminecraftmodels.api.AbsentMobBehaviorAPI", "overrideAI", OVERRIDE,
                mock(LivingEntity.class), List.of("guardian"), null, 0L, Map.of()).reached());
        assertFalse(call(FakeApi.class.getName(), "clearEverything", new Class<?>[0]).reached());
        assertFalse(call(FakeApi.class.getName(), "overrideAI", new Class<?>[]{LivingEntity.class},
                mock(LivingEntity.class)).reached());
    }

    @Test
    void aFailureInsideTheOtherPluginIsNotSwallowed() {
        IllegalStateException failure = assertThrows(IllegalStateException.class, () ->
                call(FakeApi.class.getName(), "restoreAI", new Class<?>[]{LivingEntity.class},
                        mock(LivingEntity.class)));
        assertTrue(failure.getMessage().contains("the mob is gone"), failure.getMessage());
        assertTrue(failure.getCause() instanceof IllegalArgumentException);
    }
}
