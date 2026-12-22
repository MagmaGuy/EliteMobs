package com.magmaguy.elitemobs.peacebanner;

import com.magmaguy.elitemobs.config.PeaceBannerConfig;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.WorldLoadEvent;

public class PeaceBannerListener implements Listener {

    private Location brokenBanner;

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!PeaceBannerConfig.isEnabled()) return;
        if (!PeaceBannerItem.isPeaceBanner(event.getItemInHand())) return;
        PeaceBannerManager.registerBanner(event.getBlock().getLocation());
        event.getPlayer().sendMessage(ChatColorConverter.convert(
                PeaceBannerConfig.getPlacedMessage()
                        .replace("$radius", String.valueOf(PeaceBannerConfig.getChunkRadius()))));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        brokenBanner = null;
        if (!PeaceBannerConfig.isEnabled()) return;
        Block block = event.getBlock();
        if (!block.getType().name().contains("BANNER")) return;
        if (PeaceBannerManager.unregisterBanner(block.getLocation())) {
            brokenBanner = block.getLocation();
            event.getPlayer().sendMessage(ChatColorConverter.convert(PeaceBannerConfig.getRemovedMessage()));
        }
    }

    // The drop keeps the banner's name but loses its tag, and without the tag it protects nothing when placed again.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBannerDrop(BlockDropItemEvent event) {
        if (!event.getBlock().getLocation().equals(brokenBanner)) return;
        brokenBanner = null;
        for (Item item : event.getItems())
            if (item.getItemStack().getType().name().endsWith("_BANNER"))
                item.setItemStack(PeaceBannerItem.createPeaceBanner());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        if (!PeaceBannerConfig.isEnabled()) return;
        PeaceBannerManager.validateChunk(event.getChunk());
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldLoad(WorldLoadEvent event) {
        if (PeaceBannerConfig.isEnabled()) PeaceBannerManager.activateWorld(event.getWorld());
    }

}
