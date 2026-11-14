package com.magmaguy.elitemobs.mobconstructor.custombosses.transitiveblocks;

import com.magmaguy.elitemobs.api.EliteMobRemoveEvent;
import com.magmaguy.elitemobs.api.EliteMobSpawnEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.mobconstructor.custombosses.RegionalBossEntity;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public class TransitiveBossBlock implements Listener {

    private static void setBlockData(TransitiveBlock transitiveBlock, Location spawnLocation) {
        BlockData blockData = transitiveBlock.getBlockData().clone();
        Location location = spawnLocation.clone().add(transitiveBlock.getRelativeLocation());

        // Load the target chunk before applying the transition, even when the spawn chunk is unloaded.
        Block block = location.getChunk().getBlock(location.getBlockX() & 15, location.getBlockY(), location.getBlockZ() & 15);
        //Minor optimization, does not replace blocks that are already identical
        if (!block.getBlockData().equals(blockData))
            block.setBlockData(blockData, blockData.getMaterial() == Material.WATER || blockData.getMaterial() == Material.LAVA);

    }

    @EventHandler(ignoreCancelled = true)
    public void onBossSpawn(EliteMobSpawnEvent event) {
        if (!(event.getEliteMobEntity() instanceof RegionalBossEntity regionalBossEntity)) return;
        if (regionalBossEntity.getOnSpawnTransitiveBlocks() != null && !regionalBossEntity.getOnSpawnTransitiveBlocks().isEmpty())
            for (TransitiveBlock transitiveBlock : regionalBossEntity.getOnSpawnTransitiveBlocks())
                setBlockData(transitiveBlock, regionalBossEntity.getSpawnLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBossRemove(EliteMobRemoveEvent event) {
        if (!(event.getEliteMobEntity() instanceof RegionalBossEntity regionalBossEntity)) return;
        // Only apply the on-remove blocks when the boss is actually DEFEATED. EliteMobRemoveEvent
        // also fires for SHUTDOWN/reload, BOSS_TIMEOUT, ARENA_RESET and admin removal (see
        // CustomBossEntity.remove); applying the "cleared" block state on those meant a server
        // restart (or despawn) would save the world with the boss's structure wrongly cleared
        // even though it was never killed, and it would then rebuild via onSpawn on the next
        // spawn — the "order of clearing on boss deaths" bug. Death/kill are the only genuine
        // defeats, so the clearing must be gated to them.
        RemovalReason reason = event.getRemovalReason();
        if (reason != RemovalReason.DEATH && reason != RemovalReason.KILL_COMMAND) return;
        clearPhaseBlocks(regionalBossEntity);
    }

    /** Called before an advancing phase replaces its outgoing block configuration. */
    public static void clearPhaseBlocks(RegionalBossEntity regionalBossEntity) {
        if (regionalBossEntity.getOnRemoveTransitiveBlocks() != null && !regionalBossEntity.getOnRemoveTransitiveBlocks().isEmpty())
            for (TransitiveBlock transitiveBlock : regionalBossEntity.getOnRemoveTransitiveBlocks())
                setBlockData(transitiveBlock, regionalBossEntity.getSpawnLocation());
    }
}
