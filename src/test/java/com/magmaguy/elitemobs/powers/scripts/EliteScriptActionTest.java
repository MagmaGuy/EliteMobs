package com.magmaguy.elitemobs.powers.scripts;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.api.EliteMobSpawnEvent;
import com.magmaguy.elitemobs.config.CustomConfigFields;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.ElitePowerPauseReason;
import com.magmaguy.elitemobs.powers.scripts.caching.EliteScriptBlueprint;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** What single EliteScript actions do to the world and to players. */
class EliteScriptActionTest {
    private ServerMock server;
    private PlayerMock player;
    private EliteEntity actor;
    private LivingEntity body;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        var world = server.addSimpleWorld("arena");
        player = server.addPlayer();
        player.teleport(new Location(world, 0, 65, 0));
        body = spy(world.spawn(new Location(world, 1, 65, 0), Zombie.class));
        actor = spy(new EliteEntity());
        doReturn(body).when(actor).getLivingEntity();
        doReturn(body).when(actor).getUnsyncedLivingEntity();
        doReturn(body.getLocation()).when(actor).getLocation();
        doReturn("Boss").when(actor).getName();
        doReturn(true).when(actor).isValid();
    }

    @AfterEach
    void close() {
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @ParameterizedTest(name = "{displayName} [{index}] {0} healed by {1} has {2}")
    @CsvSource({"35,1,36", "35,50,40", "40,5,40", "15,2,17", "30,-4,26"})
    void healingCountsArmorSkillHearts(double health, double amount, double expected) {
        player.getAttribute(Attribute.MAX_HEALTH).addModifier(new AttributeModifier(
                new NamespacedKey("elitemobs", "armor_skill_health"), 20,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        player.setHealth(health);
        run(Map.of("action", "HEAL", "amount", amount, "Target", Map.of("targetType", "DIRECT_TARGET")));
        assertEquals(expected, player.getHealth(), 1e-9);
    }

    @Test
    void aFireballWithoutVelocityStillEndsOnTime() {
        Fireball fireball = mock(Fireball.class);
        when(fireball.isValid()).thenReturn(true);
        doThrow(new NullPointerException("direction")).when(fireball).setDirection((Vector) null);
        doReturn(fireball).when(body).launchProjectile(any(), any());
        run(Map.of("action", "SUMMON_ENTITY", "sValue", "FIREBALL", "duration", 10,
                "Target", Map.of("targetType", "SELF")));
        server.getScheduler().performTicks(12);
        verify(fireball).remove();
    }

    /** Players could skip a death explosion or a second stage by killing the boss while it was stunned. */
    @ParameterizedTest
    @EnumSource(value = ElitePowerPauseReason.class, names = {"INTERRUPT", "ROOT"})
    void aBossKilledWhileControlledStillRunsItsDeathScripts(ElitePowerPauseReason control) {
        EliteScript script = script(Map.of("action", "MESSAGE", "sValue", "The gate opens",
                "Target", Map.of("targetType", "ALL_PLAYERS")), "EliteMobDeathEvent");
        actor.getElitePowers().add(script);
        server.getPluginManager().registerEvents(new ScriptListener(), MetadataHandler.PLUGIN);
        actor.getPowerSuppression().acquire(control);

        EliteMobDeathEvent.callAndRemove(actor);

        assertEquals("The gate opens", player.nextMessage());
        assertNull(player.nextMessage());
    }

    private void run(Map<String, Object> action) {
        script(action, "EliteMobSpawnEvent").check(new EliteMobSpawnEvent(actor), actor, player);
        server.getScheduler().performTicks(1);
    }

    private EliteScript script(Map<String, Object> action, String event) {
        var blueprint = new EliteScriptBlueprint(new CustomConfigFields("action_test.yml", true),
                new HashMap<>(Map.of("Events", List.of(event), "Actions", List.of(action))), "Script");
        EliteScript script = new EliteScript(blueprint, new LinkedHashMap<>(), actor);
        script.setOwnerEntity(actor);
        return script;
    }
}
