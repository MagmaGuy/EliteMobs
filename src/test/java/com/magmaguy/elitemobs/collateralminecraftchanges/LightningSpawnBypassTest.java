package com.magmaguy.elitemobs.collateralminecraftchanges;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.combatsystem.EliteProjectile;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.powers.specialpowers.EnderDragonEmpoweredLightningSupport;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.LightningStrike;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Only a power's own strike passes region protection, never the lightning that comes after it. */
class LightningSpawnBypassTest {
    private final LightningSpawnBypass listener = new LightningSpawnBypass();
    private ServerMock server;
    private World world;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        world = mock(World.class);
    }

    @AfterEach
    void close() {
        listener.onLightningSpawn(protectedLightning());
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void aPowersOwnStrikePassesProtection() {
        EntitySpawnEvent own = protectedLightning();
        when(world.strikeLightning(any())).thenAnswer(ignored -> {
            listener.onLightningSpawn(own);
            return null;
        });
        dragonLightning();
        assertFalse(own.isCancelled());
        assertStillProtected();
    }

    /** A plugin that cancels LightningStrikeEvent stops the strike before anything spawns. */
    @Test
    void aStrikeThatNeverSpawnsDoesNotLetTheNextLightningThrough() {
        dragonLightning();
        assertStillProtected();
    }

    @Test
    void aFailingStrikeDoesNotLetTheNextLightningThrough() {
        when(world.strikeLightningEffect(any())).thenThrow(new IllegalStateException("chunk not loaded"));
        try {
            LightningSpawnBypass.strikeLightningIgnoreProtections(new Location(world, 0, 64, 0));
        } catch (IllegalStateException expected) {
            // The caller's problem; the flag must be off either way.
        }
        assertStillProtected();
    }

    private void dragonLightning() {
        when(world.spawnEntity(any(Location.class), any(EntityType.class))).thenReturn(mock(Fireball.class));
        try (var tracker = mockStatic(EntityTracker.class); var projectiles = mockStatic(EliteProjectile.class)) {
            EnderDragonEmpoweredLightningSupport.lightningTask(new Location(world, 0, 64, 0));
            server.getScheduler().performTicks(65);
        }
        verify(world).strikeLightning(any());
    }

    private void assertStillProtected() {
        EntitySpawnEvent natural = protectedLightning();
        listener.onLightningSpawn(natural);
        assertTrue(natural.isCancelled());
    }

    private static EntitySpawnEvent protectedLightning() {
        LightningStrike lightning = mock(LightningStrike.class);
        when(lightning.getType()).thenReturn(EntityType.LIGHTNING_BOLT);
        EntitySpawnEvent event = new EntitySpawnEvent(lightning);
        event.setCancelled(true);
        return event;
    }
}
