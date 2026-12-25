package com.magmaguy.elitemobs.advancedcombat.abilities;

import com.magmaguy.easyminecraftgoals.NMSAdapter;
import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.easyminecraftgoals.TransientMovementOverride;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobRemoveEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import org.bukkit.Location;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.*;

/** A frightened mob flees by a goal of its own. It must not leave the list while Minecraft goes through it. */
class FearDuringAStrikeTest {
    private final Set<Object> goals = new LinkedHashSet<>(List.of("strike"));
    private final EliteEntity elite = mock(EliteEntity.class);
    private ServerMock server;
    private PlayerMock player;
    private EliteCrowdControlRuntime control;
    private MockedStatic<NMSManager> nms;

    @BeforeEach void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        var world = server.addSimpleWorld("fear_world");
        player = server.addPlayer();
        player.teleport(new Location(world, 0, 5, 0));
        Zombie body = world.spawn(new Location(world, 2, 5, 0), Zombie.class);
        when(elite.getLivingEntity()).thenReturn(body);
        when(elite.getUnsyncedLivingEntity()).thenReturn(body);
        TransientMovementOverride flight = mock(TransientMovementOverride.class);
        when(flight.isActive()).thenReturn(true);
        when(flight.retarget(any())).thenReturn(true);
        doAnswer(ignored -> goals.remove(flight)).when(flight).close();
        NMSAdapter adapter = mock(NMSAdapter.class);
        when(adapter.beginFlee(any(), any(), anyDouble())).thenAnswer(ignored -> {
            goals.add(flight);
            goals.add("look around");
            return Optional.of(flight);
        });
        nms = mockStatic(NMSManager.class);
        nms.when(NMSManager::getAdapter).thenReturn(adapter);
        control = new EliteCrowdControlRuntime(MetadataHandler.PLUGIN);
        assertTrue(control.fear(player, elite, 100));
        assertEquals(3, goals.size());
    }

    @AfterEach void close() {
        control.close();
        nms.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test void itDiesInTheMiddleOfItsStrike() {
        strike(() -> server.getPluginManager().callEvent(new EliteMobRemoveEvent(elite, RemovalReason.DEATH)));
    }

    @Test void itKillsThePlayerWhoFrightenedIt() {
        strike(() -> control.clearSource(player.getUniqueId()));
    }

    private void strike(Runnable whatHappens) {
        for (Object goal : goals) if (goal.equals("strike")) whatHappens.run();
        server.getScheduler().performTicks(1);
        assertEquals(Set.of("strike", "look around"), goals, "the fear still ends");
    }
}
