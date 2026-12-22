package com.magmaguy.elitemobs.gambling;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.block.BlockMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DebtCollectorFloorTest {
    private boolean built;

    @AfterEach void close() { MockBukkit.unmock(); }

    @Test void theCollectorAppearsOnThePlayersFloorAndNotOnTheRoofAbove() throws Exception {
        var server = MockBukkit.mock();
        // MockBukkit does not implement isPassable.
        var world = new WorldMock() {
            @Override public BlockMock getBlockAt(int x, int y, int z) {
                if (!built) return super.getBlockAt(x, y, z);
                var block = spy(super.getBlockAt(x, y, z));
                doReturn(!block.getType().isSolid()).when(block).isPassable();
                return block;
            }
        };
        world.setName("nether");
        server.addWorld(world);
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
            world.setType(x, 39, z, Material.NETHERRACK);
            world.setType(x, 60, z, Material.BEDROCK);
        }
        built = true;
        var player = server.addPlayer();
        player.teleport(new Location(world, 0.5, 40, 0.5));
        var find = DebtCollectorManager.class.getDeclaredMethod("findSpawnLocation", Player.class);
        find.setAccessible(true);
        var spot = (Location) find.invoke(null, player);
        assertNotNull(spot);
        assertEquals(40, spot.getBlockY());
    }
}
