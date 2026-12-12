package com.magmaguy.elitemobs.instanced;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobHealEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.config.customarenas.CustomArenasConfigFields;
import com.magmaguy.elitemobs.config.powers.LuaPowerConfigFields;
import com.magmaguy.elitemobs.config.powers.PowersConfig;
import com.magmaguy.elitemobs.config.powers.PowersConfigFields;
import com.magmaguy.elitemobs.instanced.arena.ArenaInstance;
import com.magmaguy.elitemobs.items.customloottable.CustomLootTable;
import com.magmaguy.elitemobs.mobconstructor.ElitePowerSuppression;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.powers.lua.EliteMobsScriptProvider;
import com.magmaguy.elitemobs.powers.lua.LuaElitePower;
import com.magmaguy.elitemobs.powers.scripts.EliteScript;
import com.magmaguy.elitemobs.powers.scripts.caching.EliteScriptBlueprint;
import com.magmaguy.magmacore.scripting.ScriptDefinition;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.magmaguy.elitemobs.instanced.InstancePlayerMovement.teleportFromScript;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Exercise the real arena, movement listener and Lua runtime, including revoked permissions. */
class ScriptPlayerMovementTest extends InstanceFixture {
    private static final String FILE = "arena_movement_test.lua";
    private ArenaInstance arena;
    private CustomBossEntity boss;
    private Zombie body;
    private LuaElitePower power;
    private PowersConfigFields previous;
    private Location destination;

    @BeforeEach
    void prepareArena() {
        previous = PowersConfig.getPowers().get(FILE);
        CustomArenasConfigFields fields = new CustomArenasConfigFields("movement.yml", true);
        fields.setArenaName("Ring");
        fields.setMaximumPlayerCount(4);
        fields.setWaveCount(1);
        fields.setDelayBetweenWaves(600);
        fields.setArenaRewards(mock(CustomLootTable.class));
        fields.setSpawnPoints(List.of("name=ring:location=em_instance,0.5,64,0.5"));
        fields.setBossList(List.of("wave=1:spawnPoint=ring:boss=test.yml"));
        arena = new ArenaInstance(fields, at(instanceWorld, -20, 0, -20), at(instanceWorld, 20, 100, 20), start(), exit());
        body = instanceWorld.spawn(start(), Zombie.class);
        boss = mock(CustomBossEntity.class);
        when(boss.getEliteUUID()).thenReturn(body.getUniqueId());
        when(boss.getLivingEntity()).thenReturn(body);
        when(boss.getLocation()).thenAnswer(invocation -> body.getLocation());
        when(boss.isValid()).thenAnswer(invocation -> body.isValid());
        when(boss.getElitePowers()).thenReturn(new HashSet<>());
        when(boss.getPowerSuppression()).thenReturn(mock(ElitePowerSuppression.class));
        arena.getCustomBosses().add(boss);
        destination = new Location(instanceWorld, 6.5, 40, 6.5, 90f, 15f);
        install("return { api_version = 1, on_heal = function(context) end }");
    }

    private void install(String source) {
        if (power != null) {
            power.closeRuntime();
            boss.getElitePowers().remove(power);
        }
        ScriptDefinition definition = ScriptDefinition.validate(FILE, null, source, new EliteMobsScriptProvider(null));
        LuaPowerConfigFields fields = new LuaPowerConfigFields(FILE, null, definition);
        PowersConfig.getPowers().put(FILE, fields);
        power = new LuaElitePower(fields);
        power.setOwnerEntity(boss);
        boss.getElitePowers().add(power);
        power.startRuntimeOrThrow();
    }

    @AfterEach
    void releaseArena() {
        if (power != null) power.closeRuntime();
        if (previous == null) PowersConfig.getPowers().remove(FILE);
        else PowersConfig.getPowers().put(FILE, previous);
        ArenaInstance.shutdown();
    }

    private void startArena() {
        assertTrue(arena.addNewPlayer(alex));
        ticks(1);
        arena.countdownMatch();
        ticks(41);
        assertEquals(MatchInstance.InstancedRegionState.ONGOING, arena.getState());
    }

    @Test
    void installedLuaCanMoveAndTurnTheActivePlayer() {
        startArena();
        install("""
                return {api_version = 1, on_heal = function(context)
                  local player = context.player
                  assert(player:teleport_in_match({x=6.5,y=40,z=6.5},90,15))
                  assert(not player:teleport_in_match({x=8,y=40}))
                  assert(not player:set_match_facing({x=0,y=0,z=0}))
                  local targets = context.script:target({targetType="DIRECT_TARGET"})
                  assert(context.script:set_match_facing(targets,{x=1,y=0,z=0}))
                  assert(player:set_match_facing({world="em_instance",x=6.5,y=40,z=8}))
                end}
                """);
        power.check(new EliteMobHealEvent(boss, 1), boss, alex);
        assertTrue(power.isRuntimeActive());
        assertEquals(destination.toVector(), alex.getLocation().toVector());
        assertEquals(0, alex.getLocation().getYaw(), 0.001);
        assertTrue(teleportFromScript(power, alex, destination));
        assertEquals(destination, alex.getLocation());
    }

    @Test
    void legacyLuaKeepsNilReturnsAndTheOrdinaryTeleportGuard() {
        startArena();
        install("""
                return {api_version = 1, on_heal = function(context)
                  local p = context.player
                  assert(p:teleport_to_location({world="world",x=7,y=64,z=2}) == nil)
                  assert(p:face_direction_or_location({x=1,y=0,z=0}) == nil)
                  assert(context.script:set_facing(nil,{x=1,y=0,z=0}) == nil)
                end}
                """);
        Location before = alex.getLocation();
        power.check(new EliteMobHealEvent(boss, 1), boss, alex);
        assertTrue(power.isRuntimeActive());
        assertEquals(before, alex.getLocation());
        power.check(new EliteMobHealEvent(boss, 1), boss, stranger);
        assertTrue(power.isRuntimeActive());
        assertEquals(at(overworld, 7, 64, 2).toVector(), stranger.getLocation().toVector());
    }

    @Test
    void onlyExplicitFacingFromTheCurrentBossBlueprintCanTurnThePlayer() {
        startArena();
        var config = new CustomBossesConfigFields("test.yml", true);
        when(boss.getCustomBossesConfigFields()).thenReturn(config);
        float originalYaw = alex.getLocation().getYaw();
        for (String action : List.of("SET_FACING", "SET_MATCH_FACING")) {
            var blueprint = new EliteScriptBlueprint(config, Map.of(
                    "Events", List.of("EliteMobHealEvent"),
                    "Actions", List.of(Map.of("action", action, "vValue", "1,0,0",
                            "Target", Map.of("targetType", "DIRECT_TARGET")))), "turn");
            var script = new EliteScript(blueprint, new HashMap<>(), boss);
            script.setOwnerEntity(boss);
            boss.getElitePowers().add(script);
            try {
                script.check(new EliteMobHealEvent(boss, 1), boss, alex);
                assertEquals(originalYaw, alex.getLocation().getYaw());
                config.getEliteScript().add(blueprint);
                script.check(new EliteMobHealEvent(boss, 1), boss, alex);
                if (action.equals("SET_FACING")) assertEquals(originalYaw, alex.getLocation().getYaw());
                else assertEquals(1, alex.getLocation().getDirection().getX(), 0.001);
            } finally {
                script.closeRuntime();
                boss.getElitePowers().remove(script);
            }
        }
    }

    @Test
    void directResetReleasesTheArenaEvenIfBossCleanupFails() {
        startArena();
        assertTrue(arena.getContainer().occupied());
        doThrow(new IllegalStateException("test teardown")).when(boss).remove(RemovalReason.ARENA_RESET);
        arena.destroy();
        assertFalse(arena.getContainer().occupied());
        assertTrue(arena.getCustomBosses().isEmpty());
        assertEquals(0, arena.getCurrentWave());
        assertEquals(MatchInstance.InstancedRegionState.WAITING, arena.getState());
        assertTrue(arena.addNewPlayer(bea));
    }

    @Test
    void sourceMustStillBelongToThisArenaAndBeInsideIt() {
        startArena();
        Location before = alex.getLocation();
        arena.getCustomBosses().remove(boss);
        assertFalse(teleportFromScript(power, alex, destination));
        arena.getCustomBosses().add(boss);
        body.teleport(at(instanceWorld, 40, 64, 0));
        assertFalse(teleportFromScript(power, alex, destination));
        body.teleport(overworld.getSpawnLocation());
        assertFalse(teleportFromScript(power, alex, destination));
        assertEquals(before, alex.getLocation());
    }

    @Test
    void rejectsOtherWorldOutOfBoundsAndNonFiniteDestinations() {
        startArena();
        Location before = alex.getLocation();
        assertFalse(teleportFromScript(power, alex, overworld.getSpawnLocation()));
        assertFalse(teleportFromScript(power, alex, at(instanceWorld, 40.5, 64, 0.5)));
        assertFalse(teleportFromScript(power, alex, at(instanceWorld, Double.NaN, 64, 0.5)));
        assertEquals(before, alex.getLocation());
    }

    @Test
    void nonMembersWaitingPlayersAndStaffSpectatorsHaveNoFallback() {
        assertTrue(arena.addNewPlayer(alex));
        ticks(1);
        assertFalse(teleportFromScript(power, alex, destination));
        arena.countdownMatch();
        ticks(41);
        assertEquals(MatchInstance.InstancedRegionState.ONGOING, arena.getState());
        stranger.setLocation(start());
        assertFalse(teleportFromScript(power, stranger, destination));
        alex.setOp(true);
        alex.setGameMode(GameMode.SPECTATOR);
        assertFalse(teleportFromScript(power, alex, destination));
        alex.setGameMode(GameMode.SURVIVAL);
        alex.setHealth(0);
        assertFalse(teleportFromScript(power, alex, destination));
    }

    @Test
    void cancellingTheFirstAttemptIsFinalEvenForStaff() {
        startArena();
        alex.setOp(true);
        AtomicInteger attempts = new AtomicInteger();
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler public void cancel(PlayerTeleportEvent event) {
                if (event.getPlayer() == alex && attempts.incrementAndGet() == 1) event.setCancelled(true);
            }
        }, MetadataHandler.PLUGIN);
        Location before = alex.getLocation();
        assertFalse(teleportFromScript(power, alex, destination));
        assertEquals(1, attempts.get());
        assertEquals(before, alex.getLocation());
    }

    @Test
    void pluginRuntimeWithTheSameFilenameAndDetachedOrClosedPowersAreDenied() {
        startArena();
        LuaPowerConfigFields installed = power.getLuaPowerConfigFields();
        PowersConfig.getPowers().put(FILE, new LuaPowerConfigFields(FILE, null, installed.getLuaPowerDefinition()));
        assertFalse(teleportFromScript(power, alex, destination));
        PowersConfig.getPowers().put(FILE, installed);
        boss.getElitePowers().remove(power);
        assertFalse(teleportFromScript(power, alex, destination));
        boss.getElitePowers().add(power);
        power.setRuntimePaused(true);
        assertFalse(teleportFromScript(power, alex, destination));
        power.setRuntimePaused(false);
        assertTrue(teleportFromScript(power, alex, destination));
        power.closeRuntime();
        assertFalse(teleportFromScript(power, alex, start()));
    }
}
