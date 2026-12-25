package com.magmaguy.elitemobs.explosionregen;

import com.magmaguy.elitemobs.EliteMobs;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DefaultConfig;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.FallingBlock;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/** On Spigot the contents of a chest lay on the ground after an elite's explosion, and were back in the regrown chest too. */
class ExplosionContainerTest {
    private final List<String> thrown = new ArrayList<>();
    private WorldMock world;
    private int spilled;
    private MockedStatic<DefaultConfig> config;

    @BeforeEach void open() {
        var server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        EliteMobs.worldGuardIsEnabled = false;
        world = spy(new WorldMock());
        // What Spigot does: the block at the starting place is dug out, and a container drops what it holds.
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        doAnswer(call -> {
            Location at = call.getArgument(0);
            if (at.getBlock().getState() instanceof Barrel barrel)
                for (ItemStack item : barrel.getInventory()) if (item != null) spilled += item.getAmount();
            at.getBlock().setType(Material.AIR);
            thrown.add(at.getX() + " " + at.getY() + " " + at.getZ() + " " + ((BlockData) call.getArgument(1)).getMaterial());
            FallingBlock block = mock(FallingBlock.class);
            when(block.getLocation()).thenReturn(at);
            when(block.getPersistentDataContainer()).thenReturn(data);
            return block;
        }).when(world).spawnFallingBlock(any(Location.class), any(BlockData.class));
        server.addWorld(world);
        config = mockStatic(DefaultConfig.class);
        config.when(DefaultConfig::isDoExplosionRegen).thenReturn(true);
        config.when(DefaultConfig::isDoRegenerateContainers).thenReturn(true);
    }

    @AfterEach void close() {
        Explosion.shutdown();
        config.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test void aContainerIsEmptyBeforeItsBlockFlies() {
        Block barrel = world.getBlockAt(0, 70, 0), planks = world.getBlockAt(1, 70, 0);
        barrel.setType(Material.BARREL);
        planks.setType(Material.OAK_PLANKS);
        ((Barrel) barrel.getState()).getInventory().addItem(new ItemStack(Material.DIAMOND, 7));
        Creeper creeper = mock(Creeper.class);
        when(creeper.getWorld()).thenReturn(world);
        when(creeper.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));

        Explosion.generateFakeExplosion(List.of(barrel, planks), creeper, null, new Location(world, 3, 70, 3));

        assertEquals(0, spilled, "it comes back with the regrown barrel");
        assertEquals(List.of("0.0 70.2 0.0 BARREL", "1.0 70.2 0.0 OAK_PLANKS"), thrown, "the same blocks fly from the same places");
        assertEquals(Material.AIR, barrel.getType());
    }

    /** Bukkit does not call these containers. Paper 26.4 drops what is in them when they are removed. */
    @Test void everythingThatHoldsItemsIsEmptyWhenItIsRemoved() {
        List<String> order = new ArrayList<>();
        List<Block> blocks = new ArrayList<>();
        int x = 0;
        for (Class<? extends BlockState> kind : List.of(DecoratedPot.class, ChiseledBookshelf.class, Lectern.class, Jukebox.class)) {
            BlockState state = mock(kind);
            Inventory inside = kind == Jukebox.class ? mock(JukeboxInventory.class) : kind == Lectern.class ? mock(LecternInventory.class)
                    : kind == ChiseledBookshelf.class ? mock(ChiseledBookshelfInventory.class) : mock(DecoratedPotInventory.class);
            doAnswer(ignored -> order.add("empty " + kind.getSimpleName())).when(inside).clear();
            doReturn(inside).when((BlockInventoryHolder) state).getInventory();
            blocks.add(block(state, x++, () -> order.add("remove " + kind.getSimpleName())));
        }
        Campfire campfire = mock(Campfire.class);
        when(campfire.getSize()).thenReturn(4);
        doAnswer(call -> order.add("empty Campfire " + call.getArgument(0))).when(campfire).setItem(anyInt(), isNull());
        when(campfire.update(true, false)).then(ignored -> order.add("write Campfire"));
        blocks.add(block(campfire, x, () -> order.add("remove Campfire")));
        Creeper creeper = mock(Creeper.class);
        when(creeper.getWorld()).thenReturn(world);
        when(creeper.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));

        Explosion.generateFakeExplosion(blocks, creeper, null, new Location(world, 3, 70, 3));

        assertEquals(List.of("empty DecoratedPot", "remove DecoratedPot", "empty ChiseledBookshelf", "remove ChiseledBookshelf",
                "empty Lectern", "remove Lectern", "empty Jukebox", "remove Jukebox", "empty Campfire 0", "empty Campfire 1",
                "empty Campfire 2", "empty Campfire 3", "write Campfire", "remove Campfire"), order);
    }

    private Block block(BlockState state, int x, Runnable removed) {
        Block block = mock(Block.class);
        Block nothing = world.getBlockAt(x, 100, 0);
        Location at = new Location(world, x, 70, 0);
        when(block.getType()).thenReturn(Material.STONE);
        when(block.getState()).thenReturn(state);
        when(block.getWorld()).thenReturn(world);
        when(block.getLocation()).thenReturn(at);
        when(block.getRelative(anyInt(), anyInt(), anyInt())).thenReturn(nothing);
        doAnswer(ignored -> {
            removed.run();
            return null;
        }).when(block).setType(Material.AIR);
        when(state.getBlock()).thenReturn(block);
        when(state.getWorld()).thenReturn(world);
        when(state.getX()).thenReturn(x);
        when(state.getY()).thenReturn(70);
        when(state.getLocation()).thenReturn(at);
        BlockData data = Material.STONE.createBlockData();
        when(state.getBlockData()).thenReturn(data);
        return block;
    }
}
