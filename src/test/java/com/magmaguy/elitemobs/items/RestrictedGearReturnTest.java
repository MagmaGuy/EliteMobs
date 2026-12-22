package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.MetadataHandler;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

/** Gear above the player's skill level leaves its equipment slot without being lost to lava, the void or a passer-by. */
class RestrictedGearReturnTest {
    private WorldMock world;
    private Item dropped;
    private PlayerMock player;
    private PlayerInventory inventory;

    @BeforeEach
    void open() {
        var server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        dropped = mock(Item.class);
        world = spy(new WorldMock());
        doReturn(dropped).when(world).dropItem(any(), any());
        server.addWorld(world);
        player = server.addPlayer("Novice");
        player.teleport(world.getSpawnLocation());
        inventory = player.getInventory();
    }

    @AfterEach
    void close() {
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void armorGoesBackIntoTheInventory() {
        inventory.setHelmet(new ItemStack(Material.DIAMOND_HELMET));
        GearRestrictionHandler.unequip(player, inventory.getHelmet());

        assertTrue(isEmpty(inventory.getHelmet()));
        assertEquals(1, count(Material.DIAMOND_HELMET));
        verify(world, never()).dropItem(any(), any());
    }

    /** The held slot is the first free one after the item leaves it, and would only get it refused again. */
    @Test
    void aHeldWeaponLeavesTheHeldSlot() {
        inventory.setHeldItemSlot(0);
        inventory.setItem(0, new ItemStack(Material.DIAMOND_SWORD));
        GearRestrictionHandler.unequip(player, inventory.getItemInMainHand());

        assertTrue(isEmpty(inventory.getItemInMainHand()));
        assertEquals(1, count(Material.DIAMOND_SWORD));
        verify(world, never()).dropItem(any(), any());
    }

    @Test
    void aFullInventoryDropsItForItsOwnerOnly() {
        inventory.setHeldItemSlot(4);
        for (int slot = 0; slot < 36; slot++) inventory.setItem(slot, new ItemStack(Material.DIRT, 64));
        inventory.setItem(4, new ItemStack(Material.DIAMOND_SWORD));
        GearRestrictionHandler.unequip(player, inventory.getItemInMainHand());

        assertTrue(isEmpty(inventory.getItemInMainHand()));
        assertEquals(0, count(Material.DIAMOND_SWORD));
        verify(world).dropItem(any(), argThat(item -> item.getType() == Material.DIAMOND_SWORD && item.getAmount() == 1));
        verify(dropped).setOwner(player.getUniqueId());
    }

    private int count(Material material) {
        int count = 0;
        for (ItemStack item : inventory.getStorageContents())
            if (item != null && item.getType() == material) count += item.getAmount();
        return count;
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() == 0;
    }
}
