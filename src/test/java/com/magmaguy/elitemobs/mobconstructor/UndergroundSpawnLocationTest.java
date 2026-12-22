package com.magmaguy.elitemobs.mobconstructor;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfig;
import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfigFields;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** isUndergroundSpawn never settles for the surface, whatever random height the search starts from. */
class UndergroundSpawnLocationTest {
    private static final int SURFACE = 64;

    private MockedStatic<CustomSpawnConfig> configs;
    private WorldMock world;
    private CustomSpawn spawn;

    @BeforeEach
    void open() {
        var server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        world = spy(new WorldMock(Material.STONE, SURFACE));
        doReturn(true).when(world).isChunkLoaded(anyInt(), anyInt());
        doReturn(SURFACE).when(world).getHighestBlockYAt(any(Location.class), eq(HeightMap.MOTION_BLOCKING_NO_LEAVES));
        server.addWorld(world);
        server.addPlayer("Spelunker").teleport(new Location(world, 0, SURFACE + 1, 0));

        CustomSpawnConfigFields fields = new CustomSpawnConfigFields("underground.yml", true);
        fields.setUndergroundSpawn(true);
        fields.setCanSpawnInLight(true);
        // The mock world has no blocks below 0, where a server answers void air.
        fields.setLowestYLevel(1);
        configs = mockStatic(CustomSpawnConfig.class);
        configs.when(() -> CustomSpawnConfig.getCustomEvent("underground.yml")).thenReturn(fields);
        spawn = new CustomSpawn("underground.yml", mock(CustomBossEntity.class));
        spawn.setWorld(world);
    }

    @AfterEach
    void close() {
        configs.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void solidGroundOffersNoUndergroundLocation() {
        for (int i = 0; i < 100; i++) assertNull(spawn.generateRandomSpawnLocation());
    }

    @Test
    void aCaveIsFoundFromAnyStartingHeight() {
        for (int x = -128; x <= 128; x++)
            for (int z = -128; z <= 128; z++)
                for (int y = 20; y <= 22; y++) world.getBlockAt(x, y, z).setType(Material.AIR);
        int found = 0;
        for (int i = 0; i < 100; i++) {
            Location location = spawn.generateRandomSpawnLocation();
            if (location == null) continue;
            assertEquals(20, location.getBlockY());
            found++;
        }
        assertTrue(found > 50, "Only " + found + " of 100 searches reached the cave");
    }
}
