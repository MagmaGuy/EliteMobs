package com.magmaguy.elitemobs;

import com.magmaguy.elitemobs.utils.ChunkVectorizer;
import com.magmaguy.elitemobs.utils.PersistentVanillaData;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CrashFix implements Listener {

    private static final HashSet<ChunkVectorizer.Key> temporarilyCachedChunks = new HashSet<>();
    public static String key = "EliteMobsCullable";
    public static String fallingBlocksKey = "VisualFallingBlocks";
    public static HashSet<ChunkVectorizer.Key> knownSessionChunks = new HashSet<>();
    // Keep references to the same keys by world so retiring a copy never scans the server's whole history.
    private static final Map<UUID, List<ChunkVectorizer.Key>> chunksByWorld = new HashMap<>();

    public static void persistentTracker(Entity entity) {
        PersistentVanillaData.write(entity, key, "delete_me");
    }

    public static void registerVisualFallingBlock(Entity entity) {
        PersistentVanillaData.write(entity, fallingBlocksKey, "delete_me");
    }

    public static boolean isPersistentEntity(Entity entity) {
        return PersistentVanillaData.hasString(entity, key);
    }

    public static boolean isVisualFallingBlock(Entity entity) {
        return PersistentVanillaData.hasString(entity, fallingBlocksKey);
    }

    public static void shutdown() {
        temporarilyCachedChunks.clear();
        knownSessionChunks.clear();
        chunksByWorld.clear();
    }

    private static boolean remember(ChunkVectorizer.Key chunk) {
        if (!knownSessionChunks.add(chunk)) return false;
        chunksByWorld.computeIfAbsent(chunk.worldId(), ignored -> new ArrayList<>()).add(chunk);
        return true;
    }

    /** A retired dungeon copy has a unique world ID. No later copy can reuse its crash scan. */
    public static void forgetInstance(UUID worldId) {
        if (Bukkit.getWorld(worldId) != null) return;
        List<ChunkVectorizer.Key> chunks = chunksByWorld.remove(worldId);
        if (chunks == null) return;
        for (ChunkVectorizer.Key chunk : chunks) {
            knownSessionChunks.remove(chunk);
            temporarilyCachedChunks.remove(chunk);
        }
    }

    public static void startupCheck() {
        for (World world : Bukkit.getWorlds())
            for (Chunk chunk : world.getLoadedChunks()) {
                chunkCheck(chunk);
                remember(ChunkVectorizer.key(chunk));
            }
    }

    private static void chunkCheck(Chunk chunk) {
        for (Entity entity : chunk.getEntities())
            if (isPersistentEntity(entity))
                entity.remove();
    }

    /**
     * This runs during startup. There is currently an issue with entities not getting scanned correctly when the chunk
     * loads, as well as an issue with double chunk loading. Additionally, since all elites are initialized during startup,
     * delaying the chunk by 1 tick causes the valid entities to be deleted as soon as they load in. To fix this, entities
     * that exist in a chunk when it is loaded are instead cached, and the chunk getting loaded is cached as well. The
     * chunk cache prevents a double check from happening, and entity cache prevents the plugin from scanning entities
     * other than the ones that persisted through a restart.
     *
     * @param chunk
     */
    private static void delayedChunkCheck(Chunk chunk, ChunkVectorizer.Key hashedChunk) {
        Entity[] entities = chunk.getEntities().clone();
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!temporarilyCachedChunks.remove(hashedChunk)) return;
                for (Entity entity : entities)
                    if (isPersistentEntity(entity))
                        entity.remove();
            }
        }.runTaskLater(MetadataHandler.PLUGIN, 1);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChunkLoad(ChunkLoadEvent event) {
        ChunkVectorizer.Key hashedChunk = ChunkVectorizer.key(event.getChunk());
        //For some reason there is double chunk loading going on, and entities aren't getting detected correctly
        if (!remember(hashedChunk) || !temporarilyCachedChunks.add(hashedChunk)) return;
        delayedChunkCheck(event.getChunk(), hashedChunk);
    }

}
