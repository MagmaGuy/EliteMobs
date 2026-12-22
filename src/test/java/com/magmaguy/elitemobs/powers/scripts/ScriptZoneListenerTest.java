package com.magmaguy.elitemobs.powers.scripts;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.ScriptZoneEnterEvent;
import com.magmaguy.elitemobs.api.ScriptZoneLeaveEvent;
import com.magmaguy.elitemobs.config.CustomConfigFields;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.powers.scripts.caching.EliteScriptBlueprint;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;

/** A zone event can remove the boss the zone belongs to. */
class ScriptZoneListenerTest {
    private final List<LivingEntity> entered = new ArrayList<>();
    private final List<LivingEntity> left = new ArrayList<>();
    private boolean removeOnEnter;
    private boolean removeOnLeave;
    private ServerMock server;
    private WorldMock world;
    private EliteScript script;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        world = server.addSimpleWorld("arena");
        var body = world.spawn(new Location(world, 0, 65, 0), Zombie.class);
        EliteEntity boss = spy(new EliteEntity());
        doReturn(body).when(boss).getLivingEntity();
        doReturn(body).when(boss).getUnsyncedLivingEntity();
        doReturn(body.getLocation()).when(boss).getLocation();
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onEnter(ScriptZoneEnterEvent event) {
                entered.add(event.getEntity());
                if (removeOnEnter) script.closeRuntime();
            }

            @EventHandler
            public void onLeave(ScriptZoneLeaveEvent event) {
                left.add(event.getEntity());
                if (removeOnLeave) script.closeRuntime();
            }
        }, MetadataHandler.PLUGIN);
        var blueprint = new EliteScriptBlueprint(new CustomConfigFields("zone_test.yml", true), new HashMap<>(Map.of(
                "Events", List.of("ZoneEnterEvent", "ZoneLeaveEvent"),
                "Zone", Map.of("shape", "SPHERE", "radius", 5, "filter", "PLAYER", "Target", Map.of("targetType", "SELF")),
                "Actions", List.of(Map.of("action", "MESSAGE", "sValue", "")))), "Gate");
        script = new EliteScript(blueprint, new LinkedHashMap<>(), boss);
        script.initializeCustomEvents(boss);
    }

    @AfterEach
    void close() {
        script.closeRuntime();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void aBossRemovedByTheFirstLeaverReportsNobodyElse() {
        for (int i = 0; i < 3; i++) server.addPlayer().teleport(new Location(world, 1, 65, 0));
        server.getScheduler().performTicks(3);
        assertEquals(3, entered.size());
        assertEquals(0, left.size());

        removeOnLeave = true;
        server.getOnlinePlayers().forEach(player -> player.teleport(new Location(world, 50, 65, 0)));
        try (var logger = mockStatic(Logger.class)) {
            server.getScheduler().performTicks(3);
            logger.verify(() -> Logger.warn(anyString()), never());
        }
        assertEquals(1, left.size());
    }

    @Test
    void aBossRemovedByTheFirstArrivalReportsNobodyElse() {
        removeOnEnter = true;
        for (int i = 0; i < 3; i++) server.addPlayer().teleport(new Location(world, 1, 65, 0));
        server.getScheduler().performTicks(3);
        assertEquals(1, entered.size());
    }
}
