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
import org.mockbukkit.mockbukkit.block.BlockMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

/** isUndergroundSpawn never settles for the surface, whatever random height the search starts from. */
class UndergroundSpawnLocationTest {
    private static final int SURFACE = 64;

    private MockedStatic<CustomSpawnConfig> configs;
    private boolean cave;
    private CustomSpawn spawn;

    @BeforeEach
    void open() {
        var server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        cave = false;
        // Solid ground up to the surface, with a cave two layers high under all of it when a test asks for one.
        WorldMock world = new WorldMock(Material.STONE, SURFACE) {
            @Override public boolean isChunkLoaded(int x, int z) { return true; }
            @Override public int getHighestBlockYAt(Location location, HeightMap heightMap) { return SURFACE; }
            @Override public BlockMock getBlockAt(int x, int y, int z) {
                BlockMock block = super.getBlockAt(x, y, z);
                if (cave && y >= 20 && y <= 21) block.setType(Material.AIR);
                return block;
            }
        };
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
        cave = true;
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
