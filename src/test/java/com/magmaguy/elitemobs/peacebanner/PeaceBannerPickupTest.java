package com.magmaguy.elitemobs.peacebanner;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.PeaceBannerConfig;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PeaceBannerPickupTest {
    @AfterEach void close() { MockBukkit.unmock(); }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void onlyABrokenPeaceBannerDropsAsAPeaceBanner(boolean peaceful) {
        var player = MockBukkit.mock().addPlayer();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        var block = player.getWorld().getBlockAt(1, 10, 1);
        block.setType(Material.BLUE_BANNER);
        Item drop = player.getWorld().dropItem(block.getLocation(), new ItemStack(Material.BLUE_BANNER));
        var working = new ItemStack(Material.LIGHT_BLUE_BANNER);
        var listener = new PeaceBannerListener();
        try (var config = mockStatic(PeaceBannerConfig.class); var manager = mockStatic(PeaceBannerManager.class);
             var items = mockStatic(PeaceBannerItem.class)) {
            config.when(PeaceBannerConfig::isEnabled).thenReturn(true);
            config.when(PeaceBannerConfig::getRemovedMessage).thenReturn("removed");
            manager.when(() -> PeaceBannerManager.unregisterBanner(any())).thenReturn(peaceful);
            items.when(PeaceBannerItem::createPeaceBanner).thenReturn(working);
            listener.onBlockBreak(new BlockBreakEvent(block, player));
            listener.onBannerDrop(new BlockDropItemEvent(block, block.getState(), player, List.of(drop)));
        }
        assertEquals(peaceful ? working.getType() : Material.BLUE_BANNER, drop.getItemStack().getType());
    }
}
