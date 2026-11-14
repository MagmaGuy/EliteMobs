package com.magmaguy.elitemobs.scripting;

import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.magmacore.ai.overlay.MindOverlayRequest;
import com.magmaguy.magmacore.scripting.tables.LuaTableSupport;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaTable;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaValue;
import com.magmaguy.magmacore.shaded.luaj.vm2.Varargs;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Gives EliteMobs Lua scripts FreeMinecraftModels' mob behaviors: {@code mob:override_ai(behaviors, options)},
 * {@code mob:restore_ai()} and {@code mob.ai_overridden} on the entity table of every mob that is not a player, in
 * boss powers and in every other EliteMobs script. A boss can make the zombies around it its guardians, with
 * {@code zombie:override_ai('guardian', { owner = context.boss, duration = 600 })}.
 *
 * <p>FreeMinecraftModels runs the behaviors, from its {@code mob_behaviors} folder. Elites and EliteMobs NPCs are
 * refused: their AI is EliteMobs' own to switch, and an elite whose AI a script took over would stop fighting
 * back. Only mobs EliteMobs does not manage can be overridden from here.</p>
 *
 * <p>EliteMobs compiles against a FreeMinecraftModels API older than {@code MobBehaviorAPI}, so that class's
 * methods are looked up by name on the running jar, as {@code EliteMobs.unregisterModelsDungeonLocator} does. A
 * server without FreeMinecraftModels, or with one that has no mob behaviors, gets the reason back from
 * {@code override_ai} instead. Nothing of the other plugin is kept between calls, so either plugin can be reloaded
 * or swapped.</p>
 */
public final class FreeMinecraftModelsMobBehaviors {
    static final String NEEDS_MODELS = "Mob behaviors need FreeMinecraftModels, in a version that has them";
    static final String MANAGED = "EliteMobs elites and NPCs keep their own AI: only mobs EliteMobs does not manage"
            + " can be overridden";

    private static final String MODELS_PLUGIN = "FreeMinecraftModels";
    private static final String API_CLASS = "com.magmaguy.freeminecraftmodels.api.MobBehaviorAPI";
    // The real Bukkit id on a boss power's entity table, whose "uuid" is the elite's own id on a boss table.
    private static final String BUKKIT_UUID = "__bukkit_uuid";
    private static final Gateway MODELS = new Gateway() {
        @Override
        public String override(LivingEntity mob, List<String> behaviors, UUID owner, long durationTicks,
                               Map<String, Map<String, Object>> settings) {
            Answer answer = callModels("overrideAI",
                    new Class<?>[]{LivingEntity.class, List.class, UUID.class, long.class, Map.class},
                    mob, behaviors, owner, durationTicks, settings);
            return answer.reached() ? (String) answer.value() : NEEDS_MODELS;
        }

        @Override
        public boolean restore(LivingEntity mob) {
            Answer answer = callModels("restoreAI", new Class<?>[]{LivingEntity.class}, mob);
            return answer.reached() && Boolean.TRUE.equals(answer.value());
        }

        @Override
        public boolean overridden(Entity entity) {
            Answer answer = callModels("isAIOverridden", new Class<?>[]{Entity.class}, entity);
            return answer.reached() && Boolean.TRUE.equals(answer.value());
        }
    };

    private FreeMinecraftModelsMobBehaviors() {
    }

    /** Adds the three members to the entity table of a mob. A player's table is left as it is. */
    public static void addTo(LuaTable table, LivingEntity mob) {
        addTo(table, mob, MODELS, FreeMinecraftModelsMobBehaviors::managed);
    }

    static void addTo(LuaTable table, LivingEntity mob, Gateway gateway, Predicate<Entity> managed) {
        if (mob instanceof Player) return;
        LuaTableSupport.lazyField(table, "ai_overridden", () -> LuaValue.valueOf(gateway.overridden(mob)));
        table.set("override_ai", LuaTableSupport.tableMethod(table, args -> {
            MindOverlayRequest request = MindOverlayRequest.fromLua(args);
            String problem = managed.test(mob) ? MANAGED : gateway.override(
                    mob, request.behaviors(), owner(args, request.owner()), request.durationTicks(), request.settings());
            return problem == null ? LuaValue.TRUE : LuaValue.varargsOf(LuaValue.FALSE, LuaValue.valueOf(problem));
        }));
        table.set("restore_ai", LuaTableSupport.tableMethod(table, args -> LuaValue.valueOf(gateway.restore(mob))));
    }

    /** Whether EliteMobs manages the entity's AI itself. */
    private static boolean managed(Entity entity) {
        return EntityTracker.isEliteMob(entity) || EntityTracker.isNPCEntity(entity);
    }

    /**
     * The owner a script named, as the id of its Bukkit entity. A boss table's {@code uuid} is the elite's own id,
     * which is not always its body's; boss power tables carry the body's id beside it.
     */
    private static UUID owner(Varargs args, UUID parsed) {
        if (!args.arg(2).istable()) return parsed;
        LuaValue owner = args.arg(2).get("owner");
        if (!owner.istable()) return parsed;
        LuaValue body = owner.rawget(BUKKIT_UUID);
        if (body.type() != LuaValue.TSTRING) return parsed;
        try {
            return UUID.fromString(body.tojstring());
        } catch (IllegalArgumentException notAnId) {
            return parsed;
        }
    }

    private static Answer callModels(String method, Class<?>[] parameters, Object... arguments) {
        Plugin models = Bukkit.getPluginManager().getPlugin(MODELS_PLUGIN);
        if (models == null || !models.isEnabled()) return Answer.UNREACHED;
        return call(models.getClass().getClassLoader(), API_CLASS, method, parameters, arguments);
    }

    /**
     * Calls a public static method of a class in another plugin's jar by name.
     *
     * @return what it returned, or {@link Answer#UNREACHED} when that jar has no such class or method
     * @throws IllegalStateException when the method itself failed, with its failure as the cause
     */
    static Answer call(ClassLoader loader, String className, String method, Class<?>[] parameters,
                       Object... arguments) {
        try {
            return new Answer(true,
                    Class.forName(className, true, loader).getMethod(method, parameters).invoke(null, arguments));
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError older) {
            return Answer.UNREACHED;
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause() == null ? failure : failure.getCause();
            throw new IllegalStateException(className + "." + method + " failed: " + cause, cause);
        } catch (IllegalAccessException closed) {
            return Answer.UNREACHED;
        }
    }

    /** What reaches the mob behaviors; the running FreeMinecraftModels outside tests. */
    interface Gateway {
        /** Null when the mob now runs the behaviors, otherwise why it does not. */
        String override(LivingEntity mob, List<String> behaviors, UUID owner, long durationTicks,
                        Map<String, Map<String, Object>> settings);

        boolean restore(LivingEntity mob);

        boolean overridden(Entity entity);
    }

    /** @param reached whether the method was there to call; {@code value} is what it returned when it was */
    record Answer(boolean reached, Object value) {
        static final Answer UNREACHED = new Answer(false, null);
    }
}
