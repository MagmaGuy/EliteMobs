package com.magmaguy.elitemobs.mobconstructor;

import com.magmaguy.elitemobs.EliteMobs;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.PeaceBannerConfig;
import com.magmaguy.elitemobs.config.ValidWorldsConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfig;
import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfigFields;
import com.magmaguy.elitemobs.dungeons.EliteMobsWorld;
import com.magmaguy.elitemobs.events.MoonPhaseDetector;
import com.magmaguy.elitemobs.events.TimedEvent;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.peacebanner.PeaceBannerManager;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.thirdparty.worldguard.WorldGuardFlagChecker;
import com.magmaguy.magmacore.match.Match;
import com.magmaguy.magmacore.match.MatchCore;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

public class CustomSpawn {

    private static final int MAX_LOCATION_ATTEMPTS = 100;
    private static final int LOCATION_ATTEMPTS_PER_TICK = 1;

    @Getter
    private final CustomSpawnConfigFields customSpawnConfigFields;
    @Getter
    private final ArrayList<CustomBossEntity> customBossEntities = new ArrayList<>();
    @Getter
    @Setter
    private boolean isEvent = false;
    @Getter
    @Setter
    private World world;
    private TimedEvent timedEvent;
    private BukkitTask spawnLocationSearchTask;
    private BukkitTask spawnTask;
    @Getter
    @Setter
    private Location spawnLocation;
    private boolean keepTrying = true;

    /**
     * Checks if mob spawning is disabled in the world.
     * Handles the GameRule rename from DO_MOB_SPAWNING (pre-1.21.11) to SPAWN_MOBS (1.21.11+).
     *
     * @param world The world to check
     * @return true if mob spawning is disabled, false otherwise
     */
    private static boolean isMobSpawningDisabled(World world) {
        Boolean spawnMobs = getMobSpawningRuleValue(world, SpawnMobsRule.RULE);
        if (spawnMobs != null) {
            return Boolean.FALSE.equals(spawnMobs);
        }
        Boolean legacyRule = getMobSpawningRuleValue(world, DoMobSpawningRule.RULE);
        return Boolean.FALSE.equals(legacyRule);
    }

    /*
    The game rule constants are looked up by name once instead of by reflection for every player on every location
    attempt. Each holder resolves on first use, so the legacy rule is only looked up when the new one is missing.
     */
    private static final class SpawnMobsRule {
        private static final GameRule<?> RULE = resolveGameRule("SPAWN_MOBS");
    }

    private static final class DoMobSpawningRule {
        private static final GameRule<?> RULE = resolveGameRule("DO_MOB_SPAWNING");
    }

    private static GameRule<?> resolveGameRule(String fieldName) {
        try {
            Object fieldValue = GameRule.class.getField(fieldName).get(null);
            return fieldValue instanceof GameRule<?> gameRule ? gameRule : null;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Boolean getMobSpawningRuleValue(World world, GameRule<?> gameRule) {
        if (gameRule == null) return null;
        return world.getGameRuleValue((GameRule<Boolean>) gameRule);
    }

    /**
     * Used by the TimedEvent system to find valid locations
     */
    public CustomSpawn(String customSpawnConfig, List<String> customBossesFilenames, TimedEvent timedEvent) {
        this.customSpawnConfigFields = CustomSpawnConfig.getCustomEvent(customSpawnConfig);
        this.timedEvent = timedEvent;

        if (customSpawnConfigFields == null) {
            Logger.warn("Invalid custom spawn detected for file " + customSpawnConfig + " in event " + timedEvent.getCustomEventsConfigFields().getFilename());
            return;
        }

        customBossesFilenames.forEach(bossString -> {
            CustomBossesConfigFields customBossesConfigFields = CustomBossesConfig.getCustomBoss(bossString);
            if (customBossesConfigFields == null) {
                Logger.warn("Attempted to pass invalid boss into CustomSpawn: " + bossString);
                return;
            }
            CustomBossEntity customBossEntity = CustomBossEntity.forEvent(customBossesConfigFields);
            customBossEntities.add(customBossEntity);
            customBossEntity.setCustomSpawn(this);
        });
    }

    public CustomSpawn(String customSpawnConfig, CustomBossEntity customBossEntity) {
        this.customSpawnConfigFields = CustomSpawnConfig.getCustomEvent(customSpawnConfig);
        if (customSpawnConfigFields == null) {
            Logger.warn("Invalid custom spawn detected for file " + customSpawnConfig);
            return;
        }
        customBossEntities.add(customBossEntity);
        customBossEntity.setCustomSpawn(this);
    }

    public void setKeepTrying(boolean keepTrying) {
        this.keepTrying = keepTrying;
        if (keepTrying) return;
        if (spawnLocationSearchTask != null) {
            spawnLocationSearchTask.cancel();
            spawnLocationSearchTask = null;
        }
        if (spawnTask != null) {
            spawnTask.cancel();
            spawnTask = null;
        }
        releaseSummoningEntities();
    }

    /** Returns the first usable feet height, or Integer.MIN_VALUE if no height fits. */
    public static int getHighestValidBlock(Location location, int highestYLevel) {
        World world = location.getWorld();
        if (world == null) return Integer.MIN_VALUE;
        int maximum = Math.min(highestYLevel, world.getMaxHeight() - 2);
        for (int height = Math.max(location.getBlockY(), world.getMinHeight() + 1); height <= maximum; height++) {
            if (world.getBlockAt(location.getBlockX(), height - 1, location.getBlockZ()).isPassable()) continue;
            if (!world.getBlockAt(location.getBlockX(), height, location.getBlockZ()).getType().isAir()) continue;
            if (!world.getBlockAt(location.getBlockX(), height + 1, location.getBlockZ()).getType().isAir()) continue;
            return height;
        }
        return Integer.MIN_VALUE;
    }

    /**
     * Returns where a mob stands on the column's surface, or null if that surface is a treetop, lava or water
     * (unless water is allowed), or something solid fills the two blocks above it.
     */
    private static Location getSurfaceLocation(Location location, boolean canSpawnOnWater) {
        //The no-leaves heightmap skips tree canopies, so a forest column resolves to the forest floor
        Block ground = location.getWorld().getHighestBlockAt(location, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        //Non-solid blocks in this heightmap are fluids: water, lava and water plants
        if (!ground.getType().isSolid() && !(canSpawnOnWater && ground.getType() == Material.WATER)) return null;
        //Under a canopy or at the top of a trunk the leaves fill the space above the ground
        Block feet = ground.getRelative(BlockFace.UP);
        if (feet.getType().isSolid() || feet.getRelative(BlockFace.UP).getType().isSolid()) return null;
        return feet.getLocation().add(0.5, 0, 0.5);
    }

    public void queueSpawn() {
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, this::queueSpawn);
            return;
        }
        if (!keepTrying) return;
        if (spawnLocation == null) generateCustomSpawn();
        else spawn();
    }

    private void spawn() {
        if (!keepTrying || spawnTask != null) return;
        spawnTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (spawnLocation == null || spawnLocation.getWorld() == null) {
                    scheduleLocationSearchRetry(1L);
                    stopSpawning();
                    return;
                }

                World spawnWorld = spawnLocation.getWorld();
                if (spawnWorld.getTime() < customSpawnConfigFields.getEarliestTime() ||
                        spawnWorld.getTime() > customSpawnConfigFields.getLatestTime())
                    return;

                if (customSpawnConfigFields.getMoonPhase() != null)
                    if (!MoonPhaseDetector.detectMoonPhase(spawnLocation.getWorld()).equals(customSpawnConfigFields.getMoonPhase()))
                        return;

                if (!keepTrying) {
                    stopSpawning();
                    releaseSummoningEntities();
                    return;
                }
                if (timedEvent == null) spawnPreparedBosses();
                else timedEvent.trySpawn(this::spawnPreparedBosses);
            }

            private void spawnPreparedBosses() {
                //One last check
                //Last line of defense - spawn a test mob. If some unknown protection system prevents spawning it should prevent this
                LivingEntity testEntity = spawnLocation.getWorld().spawn(spawnLocation, Zombie.class, spawnEntity -> spawnEntity.setAdult());
                if (!testEntity.isValid()) {
                    spawnLocation = null;
                    //Run 1 tick later to make sure it doesn't get stuck trying over and over again in the same tick
                    scheduleLocationSearchRetry(1L);
                    stopSpawning();
                    return;
                }
                testEntity.remove();

                if (!keepTrying) {
                    stopSpawning();
                    releaseSummoningEntities();
                    return;
                }

                if (PeaceBannerConfig.isSuppressEvents() && PeaceBannerManager.isProtected(spawnLocation)) {
                    stopSpawning();
                    if (timedEvent != null) timedEvent.queueEvent();
                    else setKeepTrying(false);
                    return;
                }

                for (CustomBossEntity customBossEntity : customBossEntities) {
                    if (!customBossEntity.exists())
                        customBossEntity.spawn(spawnLocation, isEvent);
                    if (!keepTrying || (timedEvent == null && !customBossEntity.exists())) {
                        customBossEntity.remove(RemovalReason.REINFORCEMENT_CULL);
                        break;
                    }
                }

                stopSpawning();

                if (timedEvent != null)
                    timedEvent.queueEvent();
            }

            private void stopSpawning() {
                cancel();
                spawnTask = null;
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 0, 1);
    }

    private void generateCustomSpawn() {
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, this::generateCustomSpawn);
            return;
        }
        if (spawnLocationSearchTask != null) return;
        if (!keepTrying) {
            releaseSummoningEntities();
            return;
        }
        if (timedEvent != null && (!timedEvent.startConditions.areValid()
                || System.currentTimeMillis() < TimedEvent.getNextEventStartMinimum())) {
            scheduleLocationSearchRetry();
            return;
        }

        spawnLocationSearchTask = new BukkitRunnable() {
            private int attempts;

            @Override
            public void run() {
                if (!keepTrying) {
                    stopSearch();
                    releaseSummoningEntities();
                    return;
                }

                for (int attempt = 0; attempt < LOCATION_ATTEMPTS_PER_TICK && attempts < MAX_LOCATION_ATTEMPTS; attempt++) {
                    attempts++;
                    spawnLocation = generateRandomSpawnLocation();
                    if (!keepTrying) return;
                    if (spawnLocation != null) {
                        stopSearch();
                        spawn();
                        return;
                    }
                }

                if (attempts >= MAX_LOCATION_ATTEMPTS) {
                    stopSearch();
                    scheduleLocationSearchRetry();
                }
            }

            private void stopSearch() {
                cancel();
                spawnLocationSearchTask = null;
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 0L, 1L);
    }

    private void scheduleLocationSearchRetry() {
        scheduleLocationSearchRetry(20L * 60L);
    }

    private void scheduleLocationSearchRetry(long delay) {
        if (!keepTrying || spawnLocationSearchTask != null) return;
        spawnLocationSearchTask = Bukkit.getScheduler().runTaskLater(MetadataHandler.PLUGIN, () -> {
            spawnLocationSearchTask = null;
            generateCustomSpawn();
        }, delay);
    }

    private void releaseSummoningEntities() {
        for (CustomBossEntity customBossEntity : customBossEntities)
            if (customBossEntity.summoningEntity != null)
                customBossEntity.summoningEntity.removeReinforcement(customBossEntity);
    }

    public Location generateRandomSpawnLocation() {
        if (customSpawnConfigFields == null) {
            Logger.warn("Something tried to spawn but has invalid custom spawn config fields! This isn't good.", true);
            Logger.warn("Bosses: ");
            getCustomBossEntities().forEach((customBossEntity) -> {
                if (customBossEntity != null)
                    if (customBossEntity.getName() != null)
                        Logger.warn(customBossEntity.getCustomBossesConfigFields().getName());
            });
            if (timedEvent != null) {
                Logger.warn("Event: " + timedEvent.getCustomEventsConfigFields().getFilename());
                timedEvent.end();
            }
            return null;
        }

        //If there are no players online, don't spawn anything - this condition shouldn't be reachable in the first place
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            setKeepTrying(false);
            if (timedEvent != null)
                timedEvent.end();
            return null;
        }

        //Go through online players and select the ones in valid worlds
        List<Player> validPlayers = new ArrayList<>();
        if (world == null)
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!PlayerData.isInMemory(player.getUniqueId())) continue;
                Location playerLocation = player.getLocation();
                if (!ValidWorldsConfig.getValidWorlds().contains(playerLocation.getWorld().getName()))
                    continue;
                boolean isInMatch = false;
                for (Match match : MatchCore.matches())
                    if (match.contains(playerLocation)) {
                        isInMatch = true;
                        break;
                    }
                if (isInMatch) continue;
                if (timedEvent != null && EliteMobsWorld.isEliteMobsWorld(player.getWorld().getUID())) continue;
                if (isMobSpawningDisabled(playerLocation.getWorld()))
                    continue;
                if (!customSpawnConfigFields.getValidWorlds().isEmpty())
                    if (!customSpawnConfigFields.getValidWorlds().contains(playerLocation.getWorld()))
                        continue;
                if (!customSpawnConfigFields.getValidWorldEnvironments().isEmpty())
                    if (!customSpawnConfigFields.getValidWorldEnvironments().contains(Objects.requireNonNull(playerLocation.getWorld()).getEnvironment()))
                        continue;
                // Guild rank peaceful mode checks removed
                validPlayers.add(player);
            }
        else
            validPlayers.addAll(world.getPlayers());

        //If there are no players in valid worlds, skip
        if (validPlayers.isEmpty())
            return null;

        //Select a random player
        Player selectedPlayer = validPlayers.get(ThreadLocalRandom.current().nextInt(validPlayers.size()));

        //Randomize vector between 24 and 128 block away from a source location
        Vector randomizedVector = new Vector(ThreadLocalRandom.current().nextInt(24, 128),
                0, //this doesn't really matter, it likely gets modified later
                ThreadLocalRandom.current().nextInt(24, 128));

        //Allow negative X and Z values
        if (ThreadLocalRandom.current().nextBoolean())
            randomizedVector.setX(randomizedVector.getX() * -1);
        if (ThreadLocalRandom.current().nextBoolean())
            randomizedVector.setZ(randomizedVector.getZ() * -1);

        //Temp location - do not run checks on it yet
        Location location = selectedPlayer.getLocation().clone().add(randomizedVector);
        //This doesn't matter too much since it will be parsed later, also these values are already tweaked for 1.18.
        location.setY(ThreadLocalRandom.current().nextInt(-0, 256));
        World world = location.getWorld();
        //Reject candidates in unloaded chunks so the checks below never force a synchronous chunk load
        if (world == null || !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4))
            return null;

        if (!customSpawnConfigFields.getValidBiomes().isEmpty() && !customSpawnConfigFields.getValidBiomes().contains(location.getBlock().getBiome()))
            return null;

        //Set Y level - Location isn't final yet
        if (customSpawnConfigFields.isSurfaceSpawn()) {
            //this won't work for Nether environments, but who wants surface spawns on the Nether?
            location = getSurfaceLocation(location, customSpawnConfigFields.isCanSpawnOnWater());
            if (location == null) return null;
        } else if (customSpawnConfigFields.isUndergroundSpawn()) {
            // Leaves don't count, so the ground under a tree is still the surface.
            int highestBlockYAt = Objects.requireNonNull(location.getWorld()).getHighestBlockYAt(location, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            Location undergroundLocation = null;
            //Let's hope there's caves
            if (location.getY() > highestBlockYAt ||
                    location.getY() > highestBlockYAt / 2D) {
                // Never from above the terrain, where the surface itself would be the first match on the way down.
                for (int y = Math.min((int) location.getY(), highestBlockYAt); y > -64; y--) {
                    Location tempLocation = location.clone();
                    tempLocation.setY(y);
                    if (tempLocation.getBlock().getType().equals(Material.VOID_AIR)) return null;
                    if (y < customSpawnConfigFields.getLowestYLevel()) return null;
                    Block groundBlock = tempLocation.clone().subtract(new Vector(0, 1, 0)).getBlock();
                    if (!groundBlock.getType().isSolid()) continue;
                    //Check temp location block
                    if (!tempLocation.getBlock().getType().isAir()) continue;
                    //Check block above temp location
                    if (!tempLocation.clone().add(new Vector(0, 1, 0)).getBlock().getType().isAir()) continue;
                    undergroundLocation = tempLocation;
                    break;
                }
            } else {
                for (int y = (int) location.getY(); y < highestBlockYAt; y++) {
                    Location tempLocation = location.clone();
                    tempLocation.setY(y);
                    if (tempLocation.getBlock().getType().equals(Material.VOID_AIR)) return null;
                    if (y < customSpawnConfigFields.getLowestYLevel()) return null;
                    Block groundBlock = tempLocation.clone().subtract(new Vector(0, 1, 0)).getBlock();
                    if (!groundBlock.getType().isSolid()) continue;
                    //Check temp location block
                    if (!tempLocation.getBlock().getType().isAir()) continue;
                    //Check block above temp location
                    if (!tempLocation.clone().add(new Vector(0, 1, 0)).getBlock().getType().isAir()) continue;
                    undergroundLocation = tempLocation;
                    break;
                }
            }
            if (undergroundLocation == null) return null;
            location = undergroundLocation;
        } else {
            //Straight upwards check
            int height = getHighestValidBlock(location, customSpawnConfigFields.getHighestYLevel());
            if (height == Integer.MIN_VALUE) return null;
            location.setY(height);
        }

        //Prevent spawning right on top of players
        assert world != null;
        for (Player player : world.getPlayers())
            if (player.getLocation().distanceSquared(location) < Math.pow(24, 2))
                return null;

        //Nether ceiling check
        if (location.getY() > 127 && world.getEnvironment().equals(World.Environment.NETHER))
            return null;

        //Custom height check
        if (location.getY() > customSpawnConfigFields.getHighestYLevel() || location.getY() < customSpawnConfigFields.getLowestYLevel())
            return null;

        //Check WorldGuard flags
        if (EliteMobs.worldGuardIsEnabled) {
            if (!WorldGuardFlagChecker.doEventFlag(location))
                return null;

            if (!WorldGuardFlagChecker.doEliteMobsSpawnFlag(location))
                return null;

            if (!WorldGuardFlagChecker.doMobSpawnFlag(location))
                return null;
        }

        //Light level check - following 1.18 rules
        if (!customSpawnConfigFields.isCanSpawnInLight())
            if (location.getBlock().getLightLevel() > 8)
                return null;

        return location;
    }

}
