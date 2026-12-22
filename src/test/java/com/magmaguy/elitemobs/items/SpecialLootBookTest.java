package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.SpecialItemSystemsConfig;
import com.magmaguy.elitemobs.items.customitems.CustomItem;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Mending is disabled by default, which left its special loot book without any enchantment. */
class SpecialLootBookTest {
    private PlayerMock player;

    @BeforeEach void open() {
        player = MockBukkit.mock().addPlayer();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        player.getInventory().clear();
    }

    @AfterEach void close() { MockBukkit.unmock(); }

    private void drop(ItemStack item) {
        var special = mock(CustomItem.class);
        when(special.generateItemStack(anyInt(), any(), any())).thenReturn(item);
        var weights = new HashMap<CustomItem, Double>();
        weights.put(special, 10D);
        try (var specials = mockStatic(SpecialItemSystemsConfig.class); var settings = mockStatic(ItemSettingsConfig.class)) {
            specials.when(SpecialItemSystemsConfig::getSpecialValues).thenReturn(weights);
            settings.when(ItemSettingsConfig::isPutLootDirectlyIntoPlayerInventory).thenReturn(true);
            LootTables.generateSpecialLoot(player, 0, null);
        }
    }

    @Test void aBlankBookIsNotHandedOut() {
        drop(new ItemStack(Material.ENCHANTED_BOOK));
        assertFalse(player.getInventory().contains(Material.ENCHANTED_BOOK));
    }

    @Test void booksWithAnEnchantmentAndOtherItemsStillDrop() {
        var book = new ItemStack(Material.ENCHANTED_BOOK);
        var meta = (EnchantmentStorageMeta) book.getItemMeta();
        meta.addStoredEnchant(Enchantment.SHARPNESS, 1, true);
        book.setItemMeta(meta);
        drop(book);
        drop(new ItemStack(Material.PAPER));
        assertTrue(player.getInventory().contains(Material.ENCHANTED_BOOK));
        assertTrue(player.getInventory().contains(Material.PAPER));
    }
}
