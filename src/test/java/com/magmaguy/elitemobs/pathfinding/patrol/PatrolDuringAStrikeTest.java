package com.magmaguy.elitemobs.pathfinding.patrol;

import com.magmaguy.easyminecraftgoals.NMSAdapter;
import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.easyminecraftgoals.PathfindingHandle;
import com.magmaguy.easyminecraftgoals.PathfindingStatus;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobRemoveEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockito.MockedStatic;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.*;

/** A guard that dies of Thorns in the middle of its own strike must not change the list Minecraft is going through. */
class PatrolDuringAStrikeTest {
    private final Set<Object> goals = new LinkedHashSet<>(List.of("strike"));
    private final CustomBossEntity boss = mock(CustomBossEntity.class);
    private final PathfindingHandle walk = mock(PathfindingHandle.class);
    private ServerMock server;
    private MockedStatic<NMSManager> nms;

    @BeforeEach void open() throws Exception {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        var world = server.addSimpleWorld("patrol_world");
        when(walk.moveTo(any(), anyDouble())).thenReturn(true);
        when(walk.status()).thenReturn(PathfindingStatus.MOVING);
        when(walk.routePreview()).thenReturn(List.of());
        doAnswer(ignored -> goals.remove(walk)).when(walk).close();
        NMSAdapter adapter = mock(NMSAdapter.class);
        when(adapter.createPathfindingHandle(any())).thenAnswer(ignored -> {
            goals.add(walk);
            goals.add("look around");
            return Optional.of(walk);
        });
        nms = mockStatic(NMSManager.class);
        nms.when(NMSManager::getAdapter).thenReturn(adapter);

        YamlConfiguration route = new YamlConfiguration();
        route.set("patrol.nodes", List.of("0,0,0", "20,0,0"));
        PatrolActor actor = mock(PatrolActor.class);
        when(actor.owner()).thenReturn(boss);
        when(actor.runtimeId()).thenReturn(UUID.randomUUID());
        when(actor.origin()).thenReturn(PatrolOrigin.from(new Location(world, 0, 5, 0), null));
        when(actor.route()).thenReturn(PatrolRoute.parse(route));
        when(actor.canonicalIdentity()).thenReturn("boss|guard.yml|patrol_world");
        when(actor.prepareBody()).thenReturn(true);
        when(actor.currentMovementSpeed()).thenReturn(0.25D);
        Zombie body = world.spawn(new Location(world, 2, 5, 0), Zombie.class);
        when(actor.body()).thenReturn(body);

        PatrolService.initialize();
        var register = PatrolService.class.getDeclaredMethod("register", PatrolActor.class);
        register.setAccessible(true);
        var instance = PatrolService.class.getDeclaredField("instance");
        instance.setAccessible(true);
        register.invoke(instance.get(null), actor);
        server.getScheduler().performTicks(2);
        assertTrue(goals.contains(walk), "it patrols");
    }

    @AfterEach void close() {
        PatrolService.shutdown();
        nms.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test void itsPatrolEndsOneTickLater() {
        for (Object goal : goals) if (goal.equals("strike"))
            server.getPluginManager().callEvent(new EliteMobRemoveEvent(boss, RemovalReason.DEATH));
        assertEquals(3, goals.size());
        server.getScheduler().performTicks(1);
        assertEquals(Set.of("strike", "look around"), goals);
        assertTrue(PatrolService.diagnostics(boss).isEmpty(), "nothing walks it any more");
    }
}
