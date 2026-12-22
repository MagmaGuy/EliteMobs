package com.magmaguy.elitemobs.explosionregen;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.magmacore.util.EntityMovementPath;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.mockito.MockedStatic;

import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** One exploded block that cannot return does not cost the others, nor itself when the plugin stops. */
class ExplosionStopRecoveryTest {
    private WorldMock world;
    private PlayerMock boxedIn;
    private boolean present = true;
    private MockedStatic<EntityMovementPath> movement;
    private MockedStatic<DungeonInstance> dungeons;
    private MockedStatic<Logger> logger;

    @BeforeEach void open() {
        var server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin();
        world = new WorldMock() {
            @Override public Collection<Entity> getNearbyEntities(BoundingBox box) {
                return present && box.getMinY() == 10 ? List.of(boxedIn) : List.of();
            }
        };
        world.setName("crater");
        server.addWorld(world);
        boxedIn = server.addPlayer();
        movement = mockStatic(EntityMovementPath.class);
        dungeons = mockStatic(DungeonInstance.class);
        logger = mockStatic(Logger.class);
    }

    @AfterEach void close() {
        present = false;
        Explosion.shutdown();
        logger.close();
        dungeons.close();
        movement.close();
        MockBukkit.unmock();
    }

    private BlockState block(int y) {
        var state = mock(BlockState.class);
        when(state.getWorld()).thenReturn(world);
        when(state.getY()).thenReturn(y);
        when(state.update(true, false)).thenReturn(true);
        return state;
    }

    @Test void everyBlockReturnsWhenThePluginStops() {
        var occupied = block(10);
        var above = block(11);
        var chest = block(12);
        new Explosion(List.of(occupied, above, chest));

        Explosion.shutdown();

        for (var state : List.of(occupied, above, chest)) verify(state, times(1)).update(true, false);
    }

    @Test void aBlockThatFailsToReturnDoesNotStopTheRest() {
        present = false;
        var broken = block(10);
        when(broken.update(true, false)).thenThrow(new IllegalStateException("broken"));
        var chest = block(11);
        new Explosion(List.of(broken, chest));

        Explosion.shutdown();

        verify(chest, times(1)).update(true, false);
    }

    @Test void aWorldWaitsOnlyForTheBlockThatCannotReturnYet() {
        var occupied = block(10);
        var chest = block(11);
        new Explosion(List.of(occupied, chest));

        var unload = new WorldUnloadEvent(world);
        new Explosion.ExplosionEvent().onWorldUnload(unload);

        assertTrue(unload.isCancelled());
        verify(chest, times(1)).update(true, false);
        verify(occupied, never()).update(anyBoolean(), anyBoolean());

        present = false;
        unload = new WorldUnloadEvent(world);
        new Explosion.ExplosionEvent().onWorldUnload(unload);
        assertFalse(unload.isCancelled());
        verify(occupied, times(1)).update(true, false);
        verify(chest, times(1)).update(true, false);
    }
}
