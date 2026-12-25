package com.magmaguy.elitemobs.explosionregen;

import com.magmaguy.elitemobs.EliteMobs;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteExplosionEvent;
import com.magmaguy.elitemobs.combatsystem.EliteProjectile;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.powers.PowersConfig;
import com.magmaguy.elitemobs.config.powers.PowersConfigFields;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.thirdparty.worldguard.WorldGuardFlagChecker;
import com.magmaguy.elitemobs.utils.EntityFinder;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.scheduler.BukkitTask;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.magmacore.util.Logger;
import com.magmaguy.magmacore.util.EntityMovementPath;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;

import java.util.*;

public class Explosion {

    private static final HashSet<Explosion> explosions = new HashSet<>();
    private final Deque<BlockState> detonatedBlocks = new ArrayDeque<>();
    private BukkitTask task;
    private World world;
    private final int delayBeforeRegen = 1;
    /** How far above a regrowing block a sealed-in mob is looked for room to stand. */
    private static final int SURFACE_SEARCH_BLOCKS = 24;
    private UUID worldUUID;
    private boolean shuttingDown;

    public Explosion(List<BlockState> detonatedBlocks) {
        if (detonatedBlocks == null || detonatedBlocks.isEmpty()) return;
        Map<BlockPosition, BlockState> unique = new LinkedHashMap<>();
        for (BlockState block : detonatedBlocks) unique.putIfAbsent(BlockPosition.of(block), block);
        unique.values().stream().sorted(java.util.Comparator.comparingInt(BlockState::getY)).forEach(this.detonatedBlocks::addLast);
        world = this.detonatedBlocks.getFirst().getWorld();
        worldUUID = world.getUID();

        explosions.add(this);
        regenerate();
    }

    public static void shutdown() {
        regenerateAllPendingBlocks();
    }

    private static void regenerateAllPendingBlocks() {
        for (Explosion explosion : List.copyOf(explosions)) {
            explosion.shuttingDown = true;
            explosion.resetAllBlocks();
            explosion.placeRemainingBlocks();
        }
    }

    public static void generateFakeExplosion(List<Block> blockList, Entity entity, PowersConfigFields powersConfigFields, Location explosionSourceLocation) {
        generateExplosion(blockList, entity, powersConfigFields, explosionSourceLocation);
    }

    private static void generateExplosion(EntityExplodeEvent event) {
        Generation result = generateExplosion(event.blockList(), event.getEntity(), null, event.getEntity().getLocation());
        if (result == Generation.CANCELLED) event.setCancelled(true);
        else if (result == Generation.APPLIED) event.blockList().clear();
    }

    private enum Generation { BYPASS, CANCELLED, APPLIED }

    private static Generation generateExplosion(List<Block> blockList, Entity entity, PowersConfigFields powersConfigFields, Location explosionSource) {
        if (!DefaultConfig.isDoExplosionRegen()) return Generation.BYPASS;
        if (EliteMobs.worldGuardIsEnabled &&
                explosionSource != null &&
                !WorldGuardFlagChecker.doExplosionRegenFlag(explosionSource))
            return Generation.BYPASS;

        Map<BlockPosition, BlockState> captured = new LinkedHashMap<>();
        Set<BlockPosition> visited = new HashSet<>();
        for (Block block : blockList) {
            if (block.getType().isAir() ||
                    block.getType().equals(Material.FIRE) ||
                    block.isLiquid() ||
                    EntityTracker.isTemporaryBlock(block))
                continue;
            nearbyBlockScan(captured, visited, block.getState());
        }
        ArrayList<BlockState> blockStates = new ArrayList<>(captured.values());

        Entity shooter = EntityFinder.filterRangedDamagers(entity);
        EliteEntity eliteEntity = null;
        if (shooter != null)
            eliteEntity = EntityTracker.getEliteMobEntity(shooter);

        EliteExplosionEvent eliteExplosionEvent = null;

        //for projectiles
        if (entity instanceof Projectile) {
            eliteExplosionEvent = new EliteExplosionEvent(
                    eliteEntity,
                    powersConfigFields = PowersConfig.getPower(EliteProjectile.readExplosivePower((Projectile) entity)),
                    entity.getLocation(),
                    blockStates);
        } else {
            eliteExplosionEvent = new EliteExplosionEvent(
                    eliteEntity,
                    powersConfigFields,
                    entity.getLocation(),
                    blockStates);
        }
        if (explosionSource != null) eliteExplosionEvent.setExplosionSourceLocation(explosionSource);
        Bukkit.getPluginManager().callEvent(eliteExplosionEvent);
        if (eliteExplosionEvent.isCancelled()) return Generation.CANCELLED;
        // Honor listener edits while retaining each position's first authoritative snapshot.
        Map<BlockPosition, BlockState> approved = new LinkedHashMap<>();
        for (BlockState state : blockStates) {
            if (state == null || !state.getWorld().equals(entity.getWorld())) continue;
            if (EntityTracker.isTemporaryBlock(state.getBlock())) continue;
            if (!DefaultConfig.isDoRegenerateContainers() && state instanceof Container) continue;
            approved.putIfAbsent(BlockPosition.of(state), state);
        }
        blockStates.clear();
        blockStates.addAll(approved.values());
        for (BlockState blockState : blockStates) {
            empty(blockState.getBlock().getState());
            blockState.getBlock().setType(Material.AIR);
            blockState.getBlock().getState().update(true);
        }

        new Explosion(blockStates);
        // Spigot deletes the block a thrown one starts from. A chest that still stands there would spill what it holds,
        // and hold it again once the crater regrows.
        eliteExplosionEvent.visualExplosionEffect(powersConfigFields);
        return Generation.APPLIED;
    }

    /**
     * Takes out what a block holds, because it regrows with all of it. Pots, shelves, lecterns and the like are no
     * containers for Bukkit, and Paper 26.4 drops what is in them when they are removed.
     */
    private static void empty(BlockState live) {
        if (live instanceof Chest chest) chest.getBlockInventory().clear();
        else if (live instanceof BlockInventoryHolder holder) holder.getInventory().clear();
        else if (live instanceof Campfire campfire) {
            for (int slot = 0; slot < campfire.getSize(); slot++) campfire.setItem(slot, null);
            campfire.update(true, false);
        }
    }

    /**
     * This scans the blocks adjacent to the block getting blown up. This is because certain blocks like ladders will break
     * when lacking the support of the source block
     *
     * @param blockState
     */
    private record BlockPosition(UUID world, int x, int y, int z) {
        static BlockPosition of(BlockState state) {
            return new BlockPosition(state.getWorld().getUID(), state.getX(), state.getY(), state.getZ());
        }
    }

    private static void nearbyBlockScan(Map<BlockPosition, BlockState> states, Set<BlockPosition> visited, BlockState start) {
        Deque<BlockState> pending = new ArrayDeque<>();
        pending.add(start);
        while (!pending.isEmpty()) {
            BlockState state = pending.removeFirst();
            BlockPosition key = BlockPosition.of(state);
            if (!visited.add(key)) continue;
            if (EntityTracker.isTemporaryBlock(state.getBlock())) continue;
            if (!DefaultConfig.isDoRegenerateContainers() && state instanceof Container) continue;
            states.putIfAbsent(key, state);
            for (int x = -1; x <= 1; x++)
                for (int y = -1; y <= 1; y++)
                    for (int z = -1; z <= 1; z++) {
                        if (x == 0 && y == 0 && z == 0) continue;
                        BlockPosition neighbor = new BlockPosition(key.world, key.x + x, key.y + y, key.z + z);
                        if (visited.contains(neighbor)) continue;
                        //The type decides codependency, so only qualifying neighbors pay for a full state snapshot
                        Block adjacent = state.getBlock().getRelative(x, y, z);
                        if (isCodependentBlock(adjacent.getType(), y)) pending.addLast(adjacent.getState());
                    }
        }
    }

    private static boolean isCodependentBlock(Material type, int y) {
        //Getter for blocks that will break if the block below breaks
        if (y == 1) {
            switch (type) {
                case SUGAR_CANE:
                case STRUCTURE_BLOCK:
                case TALL_GRASS:

                case BLACK_CARPET:
                case BLUE_CARPET:
                case BROWN_CARPET:
                case CYAN_CARPET:
                case GRAY_CARPET:
                case GREEN_CARPET:
                case LIGHT_BLUE_CARPET:
                case LIGHT_GRAY_CARPET:
                case LIME_CARPET:
                case MAGENTA_CARPET:
                case ORANGE_CARPET:
                case CARVED_PUMPKIN:
                case PINK_CARPET:
                case PURPLE_CARPET:
                case RED_CARPET:
                case WHITE_CARPET:
                case YELLOW_CARPET:

                case DARK_OAK_DOOR:
                case ACACIA_DOOR:
                case BIRCH_DOOR:
                case CRIMSON_DOOR:
                case IRON_DOOR:
                case JUNGLE_DOOR:
                case OAK_DOOR:
                case SPRUCE_DOOR:
                case WARPED_DOOR:


                case SUNFLOWER:
                case WHEAT:
                case BROWN_MUSHROOM:
                case RED_MUSHROOM:
                case DANDELION:
                case NETHER_WART:


                case REDSTONE:
                case COMPARATOR:
                case REPEATER:

                case TORCH:
                case REDSTONE_TORCH:

                    return true;
            }
        }

        //Getter for blocks that will break if the block above goes away
        if (y == -1) {
            if (type == Material.VINE) {
                return true;
            }
        }

        //Generic getter for codependent blocks, blocks that would break if the adjacent block breaks
        switch (type) {
            case PAINTING:
            case LADDER:
            case LANTERN:
            case VINE:
            case SOUL_LANTERN:

            case TRIPWIRE:
            case TRIPWIRE_HOOK:

            case REDSTONE_WALL_TORCH:
            case WALL_TORCH:

            case ACACIA_TRAPDOOR:
            case BIRCH_TRAPDOOR:
            case CRIMSON_TRAPDOOR:
            case DARK_OAK_TRAPDOOR:
            case IRON_TRAPDOOR:
            case JUNGLE_TRAPDOOR:
            case OAK_TRAPDOOR:
            case SPRUCE_TRAPDOOR:
            case WARPED_TRAPDOOR:

            case COCOA_BEANS:
                return true;

            default:
                return false;
        }
    }

    public void resetAllBlocks() {
        // A block that cannot return stays queued, but it must not hold back the others.
        for (Iterator<BlockState> iterator = detonatedBlocks.iterator(); iterator.hasNext(); ) {
            try {
                if (fullBlockRestore(iterator.next())) iterator.remove();
            } catch (RuntimeException failure) {
                Logger.warn("Could not restore an exploded block: " + failure);
            }
        }
        if (detonatedBlocks.isEmpty()) discard();
    }

    /**
     * The queue is lost when the plugin stops, so what is left returns even around an occupant that has nowhere to go:
     * it can dig itself out, but nobody could bring back a block or the contents of a container.
     */
    private void placeRemainingBlocks() {
        if (detonatedBlocks.isEmpty()) return;
        if (Bukkit.getWorld(worldUUID) != world) return;
        for (BlockState state : detonatedBlocks) {
            try {
                state.update(true, false);
            } catch (RuntimeException failure) {
                Logger.warn("Could not restore an exploded block: " + failure);
            }
        }
        discard();
    }

    public void regenerate() {
        if (task != null || detonatedBlocks.isEmpty()) return;
        task = Bukkit.getScheduler().runTaskTimer(MetadataHandler.PLUGIN, () -> {
            if (Bukkit.getWorld(worldUUID) != world) {
                task.cancel();
                task = null;
                Logger.warn("Explosion recovery suspended: original world " + worldUUID + " is unavailable.");
                return;
            }
            if (detonatedBlocks.isEmpty()) { discard(); return; }
            if (fullBlockRestore(detonatedBlocks.getFirst())) detonatedBlocks.removeFirst();
            if (detonatedBlocks.isEmpty()) discard();
        }, 20L * 60 * delayBeforeRegen, 1L);
    }

    private boolean fullBlockRestore(BlockState state) {
        World restorationWorld = world;
        if (restorationWorld == null || Bukkit.getWorld(worldUUID) != restorationWorld) return false;
        BoundingBox restoredVolume = new BoundingBox(state.getX(), state.getY(), state.getZ(),
                state.getX() + 1, state.getY() + 1, state.getZ() + 1);
        for (Entity entity : restorationWorld.getNearbyEntities(restoredVolume)) {
            // Keep the snapshot queued when the occupant has nowhere to go.
            Location destination = occupantDestination(entity, restoredVolume.getMaxY());
            if (destination == null || !entity.teleport(destination)) return false;
        }
        // Teleport listeners can redirect an occupant or move another entity into the hole.
        if (world != restorationWorld || Bukkit.getWorld(worldUUID) != restorationWorld
                || !restorationWorld.getNearbyEntities(restoredVolume).isEmpty()) return false;
        // Tile snapshots carry their saved inventory. Never substitute the live empty inventory.
        return state.update(true, false);
    }

    /**
     * Where an occupant of a regrowing block goes: onto that block, or, for a mob whose way up has
     * regrown, the first room above it. Null when it has to stay, which keeps the block queued.
     */
    private Location occupantDestination(Entity entity, double regrownTop) {
        // A head or large body may intersect from more than one block below.
        Location lifted = entity.getLocation().clone().add(0, regrownTop - entity.getBoundingBox().getMinY(), 0);
        // Regrowth raises an occupant inside the column it already stands in. The claim guard is for pulls
        // that take mobs out of protected areas, and it kept every dungeon mob in its crater.
        if (EntityMovementPath.isClearIgnoringProtection(entity, lifted)) return lifted;
        // A player walks out. A mob may be unable to: craters of other explosions regrow over the one it
        // stands in and seal it under the floor, so it surfaces through them. So does a player when the plugin stops.
        if (entity instanceof Player && !shuttingDown) return null;
        for (int blocks = 1; blocks <= SURFACE_SEARCH_BLOCKS; blocks++) {
            Location candidate = lifted.clone();
            candidate.setY(Math.floor(regrownTop) + blocks);
            if (EntityMovementPath.fitsAt(entity, candidate)) return candidate;
        }
        return null;
    }

    private void discard() {
        if (task != null) task.cancel();
        task = null;
        detonatedBlocks.clear();
        explosions.remove(this);
        world = null;
    }

    /** Only the instance retirement owner calls this after a disposable world actually unloads. */
    public static void discardForWorld(UUID worldId) {
        for (Explosion explosion : List.copyOf(explosions))
            if (worldId.equals(explosion.worldUUID)) explosion.discard();
    }

    public static class ExplosionEvent implements Listener {
        @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
        public void onWorldUnload(WorldUnloadEvent event) {
            UUID worldId = event.getWorld().getUID();
            if (DungeonInstance.isWorldRetiring(worldId)) return;
            for (Explosion explosion : List.copyOf(explosions)) {
                if (!worldId.equals(explosion.worldUUID)) continue;
                try { explosion.resetAllBlocks(); }
                catch (RuntimeException failure) {
                    Logger.warn("Could not finish explosion recovery before world unload: " + failure.getMessage());
                }
                if (!explosion.detonatedBlocks.isEmpty()) {
                    event.setCancelled(true);
                    Logger.warn("World unload postponed until pending explosion blocks can be restored.");
                }
            }
        }

        @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
        public void entityExplodeEvent(EntityExplodeEvent event) {
            Entity entity = event.getEntity();
            if (entity instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity shooter)
                entity = shooter;
            EliteEntity eliteEntity = EntityTracker.getEliteMobEntity(entity);
            if (eliteEntity != null) {
                generateExplosion(event);
                return;
            }
            if (EntityTracker.isProjectileEntity(event.getEntity()))
                generateExplosion(event);
            //binder of worlds fight bypass, set in the custom reinforcements
            if (event.getEntity().getPersistentDataContainer().has(new NamespacedKey(MetadataHandler.PLUGIN, "eliteCrystal"), PersistentDataType.STRING))
                generateExplosion(event);
        }
    }

}
