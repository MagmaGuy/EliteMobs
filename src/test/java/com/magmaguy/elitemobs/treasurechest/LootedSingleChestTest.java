package com.magmaguy.elitemobs.treasurechest;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.SoundsConfig;
import com.magmaguy.elitemobs.config.customtreasurechests.CustomTreasureChestConfigFields;
import com.magmaguy.elitemobs.items.customloottable.CustomLootTable;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.block.BlockMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.mockito.MockedStatic;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** A looted SINGLE chest is gone until it restocks; a block built in its place is neither the chest nor lost. */
class LootedSingleChestTest {
    private final TreasureChest.TreasureChestEvents events = new TreasureChest.TreasureChestEvents();
    private ServerMock server;
    private PlayerMock player;
    private Location spot;
    private CustomLootTable loot;
    private CustomTreasureChestConfigFields fields;
    private MockedStatic<PlayerData> playerData;
    private String previousSound;

    @BeforeEach void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin();
        player = server.addPlayer();
        // MockBukkit removes a broken block without dropping it, so the tests ask the block whether it was broken.
        var world = new WorldMock() {
            private BlockMock block;

            @Override public BlockMock getBlockAt(int x, int y, int z) {
                if (x != 3 || y != 10 || z != 3) return super.getBlockAt(x, y, z);
                if (block == null) block = spy(super.getBlockAt(x, y, z));
                return block;
            }
        };
        world.setName("chests");
        server.addWorld(world);
        spot = new Location(world, 3, 10, 3);
        spot.getChunk().load();
        previousSound = SoundsConfig.treasureChestOpenSound;
        SoundsConfig.treasureChestOpenSound = "minecraft:block.chest.open";
        playerData = mockStatic(PlayerData.class);
        loot = mock(CustomLootTable.class);
        fields = mock(CustomTreasureChestConfigFields.class);
        when(fields.isEnabled()).thenReturn(true);
        when(fields.getChestMaterial()).thenReturn(Material.CHEST);
        when(fields.getFacing()).thenReturn(BlockFace.NORTH);
        when(fields.getDropStyle()).thenReturn(TreasureChest.DropStyle.SINGLE);
        when(fields.getRestockTimer()).thenReturn(1);
        when(fields.getCustomLootTable()).thenReturn(loot);
    }

    @AfterEach void close() {
        TreasureChest.shutdown();
        com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler.shutdown();
        playerData.close();
        SoundsConfig.treasureChestOpenSound = previousSound;
        MockBukkit.unmock();
    }

    private void place(long restockTime) {
        new TreasureChest(fields, spot.getWorld().getName() + ",3,10,3,0,0", restockTime);
        server.getScheduler().performTicks(2);
    }

    private PlayerInteractEvent click() {
        var event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, null, spot.getBlock(), BlockFace.UP);
        events.onPlayerInteract(event);
        return event;
    }

    private void verifyLooted(int times) {
        verify(loot, times(times)).treasureChestDropScalableToPlayerLevel(any(), anyInt(), anyInt(), any());
    }

    @Test void aBlockBuiltWhereTheChestWasIsNotTheChest() {
        place(0);
        assertEquals(Material.CHEST, spot.getBlock().getType());
        click();
        verifyLooted(1);
        assertEquals(Material.AIR, spot.getBlock().getType());

        spot.getBlock().setType(Material.DIRT);
        for (int i = 0; i < 3; i++) assertNotEquals(org.bukkit.event.Event.Result.DENY, click().useInteractedBlock());

        verifyLooted(1);
        assertEquals(Material.DIRT, spot.getBlock().getType());
        var broken = new BlockBreakEvent(spot.getBlock(), player);
        events.onBreak(broken);
        assertFalse(broken.isCancelled(), "the player can take the block back");
    }

    @Test void aChestStillWaitingAfterARestartCannotBeLootedEither() {
        place(Instant.now().getEpochSecond() + 600);
        spot.getBlock().setType(Material.CHEST);
        click();
        verifyLooted(0);
        assertEquals(Material.CHEST, spot.getBlock().getType());
    }

    @Test void aFullContainerIsNotSwallowedWhenTheWaitEndedWhileTheServerWasOff() {
        spot.getBlock().setType(Material.CHEST);
        ((Container) spot.getBlock().getState()).getInventory().addItem(new ItemStack(Material.EMERALD));
        place(1);
        verifyBroken(1);
        assertEquals(Material.CHEST, spot.getBlock().getType());
        click();
        verifyLooted(1);
    }

    @Test void aChestThatWasNeverLootedOrIsStillThereIsNotBroken() {
        place(0);
        place(1);
        verifyBroken(0);
    }

    @Test void aPlayersChestBesideTheTreasureChestDoesNotCountAsBuiltOver() {
        spot.getBlock().setType(Material.CHEST);
        // Both halves of a double chest share one inventory.
        var chest = mock(org.bukkit.block.Chest.class);
        var own = mock(org.bukkit.inventory.Inventory.class);
        when(own.isEmpty()).thenReturn(true);
        when(chest.getBlockInventory()).thenReturn(own);
        when(chest.getInventory()).thenReturn(mock(org.bukkit.inventory.Inventory.class));
        doReturn(chest).when((BlockMock) spot.getBlock()).getState();
        place(1);
        verifyBroken(0);
    }

    @Test void aChestThatIsBackIsNotCheckedAgainWhenItsChunkReloads() {
        place(1);
        ((Container) spot.getBlock().getState()).getInventory().addItem(new ItemStack(Material.EMERALD));
        TreasureChest.getTreasureChest(spot).chunkLoad();
        server.getScheduler().performTicks(2);
        verifyBroken(0);
    }

    @Test void removingALootedChestLeavesTheBlockBuiltThere() {
        when(fields.getFilename()).thenReturn("chest.yml");
        place(0);
        click();
        spot.getBlock().setType(Material.DIRT);
        try (var config = mockStatic(com.magmaguy.elitemobs.config.customtreasurechests.CustomTreasureChestsConfig.class)) {
            config.when(() -> com.magmaguy.elitemobs.config.customtreasurechests.CustomTreasureChestsConfig
                    .removeTreasureChestEntry(any(), any())).thenReturn(true);
            assertTrue(TreasureChest.getTreasureChest(spot).removeTreasureChest());
        }
        assertEquals(Material.DIRT, spot.getBlock().getType());
    }

    private void verifyBroken(int times) {
        verify(spot.getBlock(), times(times)).breakNaturally();
    }

    @Test void restockingDropsTheBlockInTheWayAndBringsTheChestBack() {
        place(0);
        click();
        spot.getBlock().setType(Material.DIAMOND_BLOCK);

        server.getScheduler().performTicks(60 * 20 + 2);

        assertEquals(Material.CHEST, spot.getBlock().getType());
        verifyBroken(1);
        click();
        verifyLooted(2);
        var broken = new BlockBreakEvent(spot.getBlock(), player);
        place(0);
        events.onBreak(broken);
        assertTrue(broken.isCancelled(), "a present chest stays protected");
    }
}
