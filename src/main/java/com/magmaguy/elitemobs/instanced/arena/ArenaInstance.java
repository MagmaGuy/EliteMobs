package com.magmaguy.elitemobs.instanced.arena;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.ArenaCompleteEvent;
import com.magmaguy.elitemobs.api.ArenaStartEvent;
import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.AdventurersGuildConfig;
import com.magmaguy.elitemobs.config.ArenasConfig;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.customarenas.CustomArenasConfigFields;
import com.magmaguy.elitemobs.instanced.MatchInstance;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.thirdparty.mythicmobs.MythicMobsInterface;
import com.magmaguy.elitemobs.utils.ConfigurationLocation;
import com.magmaguy.elitemobs.utils.EventCaller;

import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.scheduler.BukkitRunnable;


import java.util.*;
import java.util.concurrent.ConcurrentHashMap;


public class ArenaInstance extends MatchInstance {

    @Getter
    private static final HashMap<String, ArenaInstance> arenaInstances = new HashMap<>();
    private static final Map<String, ArenaContainer> containers = new HashMap<>();
    // Keyed by the filename of the arena whose lock is shared: see lockDefinition.
    private static final Map<String, ArenaLock> locks = new HashMap<>();

    // Arenas whose configured worlds aren't loaded yet. On every WorldLoadEvent we
    // try to drain matches whose corner1 world name equals the freshly-loaded
    // world's name. Keyed by world name (lower-case) for deterministic lookup
    // even when worlds are registered under odd-cased filenames. Multimap shape
    // because multiple arenas can live in the same world.
    private static final Map<String, List<CustomArenasConfigFields>> pendingArenas = new ConcurrentHashMap<>();

    public static void shutdown() {
        arenaInstances.clear();
        pendingArenas.clear();
        containers.clear();
        locks.clear();
    }

    @Getter
    private final HashSet<CustomBossEntity> customBosses = new HashSet<>();
    private final HashSet<Entity> nonEliteMobsEntities = new HashSet<>();
    private final HashMap<Integer, String> waveMessage = new HashMap<>();
    @Getter
    private final HashMap<Player, Double> roundDamage = new HashMap<>();

    @Getter
    private CustomArenasConfigFields customArenasConfigFields;
    @Getter
    private ArenaWaves arenaWaves;
    @Getter
    private final ArenaContainer container;
    @Getter
    private int currentWave = 0;
    @Getter
    private ArenaState arenaState = ArenaState.IDLE;

    private int highestArenaMobLevel = -1;

    public ArenaInstance(CustomArenasConfigFields customArenasConfigFields, Location corner1, Location corner2, Location startLocation, Location exitLocation) {
        this(customArenasConfigFields, new ArenaContainer(customArenasConfigFields, corner1, corner2, startLocation, exitLocation));
    }

    public ArenaInstance(CustomArenasConfigFields customArenasConfigFields, ArenaContainer container) {
        this(customArenasConfigFields, container, prepareWaves(customArenasConfigFields, container));
    }

    private static ArenaWaves prepareWaves(CustomArenasConfigFields fields, ArenaContainer container) {
        ArenaWaves waves = new ArenaWaves(fields.getBossList());
        waves.validate(fields.getWaveCount(), container);
        return waves;
    }

    private ArenaInstance(CustomArenasConfigFields customArenasConfigFields, ArenaContainer container, ArenaWaves waves) {
        super(container.start(), container.exit(), customArenasConfigFields.getMinimumPlayerCount(), customArenasConfigFields.getMaximumPlayerCount());
        this.container = container;
        if (cancelled) return;
        super.lobbyLocation = container.lobby();
        this.world = container.start().getWorld();
        this.state = InstancedRegionState.WAITING;

        this.customArenasConfigFields = customArenasConfigFields;
        this.arenaWaves = waves;


        arenaInstances.put(customArenasConfigFields.getFilename(), this);
        arenaWatchdog();
        for (String string : customArenasConfigFields.getArenaMessages()) {
            String message = "";
            int wave = 0;
            int start = 0;
            while (start < string.length()) {
                int end = string.indexOf(':', start);
                String subString = end < 0 ? string.substring(start) : string.substring(start, end);
                String[] finalString = subString.split("=", 2);
                if (finalString.length < 2) {
                    Logger.warn("Failed to parse arena message entry " + subString + " for arena " + customArenasConfigFields.getFilename());
                } else {
                    String key = ChatColor.stripColor(finalString[0]).toLowerCase(Locale.ROOT);
                    switch (key) {
                        case "wave":
                            try {
                                wave = Integer.parseInt(finalString[1]);
                            } catch (Exception ex) {
                                Logger.warn("Failed to parse wave for entry " + subString + " for arena " + customArenasConfigFields.getFilename());
                            }
                            break;
                        case "message":
                            // Message text may contain colons (translations often add one); it runs until a following
                            // wave field or the end of the entry.
                            int textStart = start + subString.indexOf('=') + 1;
                            int nextWave = string.toLowerCase(Locale.ROOT).indexOf(":wave=", textStart);
                            end = nextWave;
                            message = nextWave < 0 ? string.substring(textStart) : string.substring(textStart, nextWave);
                            break;
                        default:
                            Logger.warn("Failed to parse arena message entry " + subString + " for arena " + customArenasConfigFields.getFilename());
                    }
                }
                if (end < 0) break;
                start = end + 1;
            }
            if (!message.isEmpty() && wave > 0) waveMessage.put(wave, ChatColorConverter.convert(message));
        }

        super.permission = customArenasConfigFields.getPermission();
    }

    public static void initializeArena(CustomArenasConfigFields customArenasConfigFields) {
        if (!Bukkit.isPrimaryThread()) {
            // MatchInstance's constructor fires the synchronous MatchInstantiateEvent,
            // which Bukkit refuses off the main thread, and pendingArenas is otherwise
            // only touched on the main thread. Async initialization — e.g. the reload
            // right after a DLC install when the arena's world is already loaded —
            // must hop before constructing anything.
            Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN,
                    () -> initializeArena(customArenasConfigFields));
            return;
        }
        if (arenaInstances.containsKey(customArenasConfigFields.getFilename())) return;
        CustomArenasConfigFields geometry;
        CustomArenasConfigFields lockOwner;
        try {
            geometry = geometryDefinition(customArenasConfigFields);
            lockOwner = lockDefinition(customArenasConfigFields);
        } catch (IllegalArgumentException failure) {
            Logger.warn(failure.getMessage());
            return;
        }
        Location corner1 = ConfigurationLocation.serialize(geometry.getCorner1());
        Location corner2 = ConfigurationLocation.serialize(geometry.getCorner2());
        Location startLocation = ConfigurationLocation.serialize(geometry.getStartLocation());
        Location exitLocation = ConfigurationLocation.serialize(geometry.getExitLocation());
        if (corner1 == null || corner2 == null || startLocation == null || exitLocation == null) {
            Logger.warn("Failed to correctly initialize arena " + customArenasConfigFields.getFilename() + " due to invalid locations for corner1/corner2/startLocation/exitLocation");
            return;
        }
        if (corner1.getWorld() == null || corner2.getWorld() == null || startLocation.getWorld() == null || exitLocation.getWorld() == null) {
            // World not loaded yet (typical: EliteMobs enables before Multiverse / before
            // server-startup world load finishes). Park the config in pendingArenas keyed by
            // the corner1 world name; ArenaInstanceEvents.onWorldLoad will retry as worlds
            // come up. Without this, the arena is silently dropped and NPCs reporting it as
            // their target fail with "Invalid arena name!" until /em reload is run.
            String worldName = extractWorldName(geometry.getCorner1());
            if (worldName != null) {
                pendingArenas.computeIfAbsent(worldName.toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                        .add(customArenasConfigFields);
            }
            return;
        }
        try {
            ArenaLock lock = locks.computeIfAbsent(lockOwner.getFilename(), ignored -> new ArenaLock());
            ArenaContainer container = containers.computeIfAbsent(geometry.getFilename(), ignored ->
                    new ArenaContainer(geometry, corner1, corner2, startLocation, exitLocation, lock));
            new ArenaInstance(customArenasConfigFields, container);
        } catch (IllegalArgumentException failure) {
            Logger.warn("Cannot initialize arena " + customArenasConfigFields.getFilename() + ": " + failure.getMessage());
        }
    }

    static CustomArenasConfigFields geometryDefinition(CustomArenasConfigFields definition) {
        java.util.Set<String> visited = new HashSet<>();
        while (true) {
            if (!visited.add(definition.getFilename()))
                throw new IllegalArgumentException("Cyclic arenaContainer reference: " + visited);
            String reference = definition.getArenaContainer();
            if (reference == null || reference.isBlank()) return definition;
            var parent = com.magmaguy.elitemobs.config.customarenas.CustomArenasConfig.getCustomArena(reference);
            if (parent == null)
                throw new IllegalArgumentException("Unknown arenaContainer '" + reference + "' in " + definition.getFilename());
            definition = parent;
        }
    }

    /**
     * The arena whose lock this arena's runs share. An arena with its own bounds may join another
     * arena's lock with {@code lockContainer}, keeping its own region: neither can start while the
     * other runs. Runs that share a container through {@code arenaContainer} always share that
     * container's lock, so {@code lockContainer} is read from the geometry owner only. References
     * may chain; unknown references and cycles are rejected, as for {@code arenaContainer}.
     */
    static CustomArenasConfigFields lockDefinition(CustomArenasConfigFields definition) {
        String ignored = definition.getArenaContainer() == null || definition.getArenaContainer().isBlank()
                ? null : definition.getLockContainer();
        if (ignored != null && !ignored.isBlank())
            Logger.warn("Arena " + definition.getFilename() + " sets both arenaContainer and lockContainer;"
                    + " lockContainer is ignored because it already shares its container's lock.");
        java.util.Set<String> visited = new LinkedHashSet<>();
        while (true) {
            CustomArenasConfigFields geometry = geometryDefinition(definition);
            if (!visited.add(geometry.getFilename()))
                throw new IllegalArgumentException("Cyclic lockContainer reference: " + visited);
            String reference = geometry.getLockContainer();
            if (reference == null || reference.isBlank()) return geometry;
            var parent = com.magmaguy.elitemobs.config.customarenas.CustomArenasConfig.getCustomArena(reference);
            if (parent == null)
                throw new IllegalArgumentException("Unknown lockContainer '" + reference + "' in " + geometry.getFilename());
            definition = parent;
        }
    }

    /**
     * Pulls the world-name token out of a ConfigurationLocation string of shape
     * {@code worldName,x,y,z[,yaw,pitch]}. Used to route pending arenas to the
     * right bucket without materialising a Location (whose world is null at
     * this point anyway).
     */
    private static String extractWorldName(String configurationLocationString) {
        if (configurationLocationString == null) return null;
        int comma = configurationLocationString.indexOf(',');
        if (comma <= 0) return null;
        return configurationLocationString.substring(0, comma).trim();
    }

    @Override
    protected boolean isInRegion(Location location) {
        return container.contains(location);
    }

    @Override
    public boolean isAcceptingNewPlayers() {
        return !resetting && super.isAcceptingNewPlayers() && container.availableTo(this);
    }

    @Override
    protected boolean reserveAdmission() { return container.acquire(this); }

    @Override
    protected void abortAdmission() {
        if (players.isEmpty() && spectators.isEmpty()) container.release(this);
    }

    @Override
    protected boolean isAcceptingSpectator(Player player, boolean wasPlayer) {
        return !isDefunct() && container.availableTo(this);
    }

    @Override
    public void removeSpectator(Player player) {
        super.removeSpectator(player);
        if (state == InstancedRegionState.WAITING) abortAdmission();
    }

    @Override
    protected void startMatch() {
        super.startMatch();
        // Damage left over from the previous run must not decide this run's reward eligibility.
        roundDamage.clear();
        new EventCaller(new ArenaStartEvent(this));
        nextWave();
    }

    private void nextWave() {
        currentWave++;
        arenaState = ArenaState.COOLDOWN;
        if (waveMessage.get(currentWave) != null) {
            players.forEach(player -> player.sendMessage(waveMessage.get(currentWave)));
            spectators.forEach(player -> player.sendMessage(waveMessage.get(currentWave)));
        }

        doRewards();
        if (currentWave > customArenasConfigFields.getWaveCount()) {
            victory();
            return;
        }

        int delayBetweenWaves = customArenasConfigFields.getDelayBetweenWaves();
        if (customArenasConfigFields.getIntermissionWaves().contains(currentWave)) {
            delayBetweenWaves *= 2;
        }

        long scheduledRun = runGeneration;
        Bukkit.getScheduler().scheduleSyncDelayedTask(MetadataHandler.PLUGIN, () -> {
            if (scheduledRun != runGeneration || arenaState == ArenaState.IDLE) return;
            String title = ArenasConfig.getWaveTitle();
            String subtitle = ArenasConfig.getWaveSubtitle();
            if (title == null) title = "";
            if (subtitle == null) subtitle = "";

            String finalTitle = title;
            String finalSubtitle = subtitle;
            players.forEach(player -> player.sendTitle(finalTitle.replace("$wave", currentWave + ""), finalSubtitle.replace("$wave", currentWave + ""), 0, 20, 0));
            spectators.forEach(player -> player.sendTitle(finalTitle.replace("$wave", currentWave + ""), finalSubtitle.replace("$wave", currentWave + ""), 0, 20, 0));
            try {
                if (!spawnBosses()) {
                    Logger.warn("Arena " + customArenasConfigFields.getFilename() + " wave " + currentWave
                            + " could not spawn its required mobs. Ending this run without completing the wave.");
                    if (scheduledRun == runGeneration && arenaState != ArenaState.IDLE) defeat();
                    return;
                }
            } catch (RuntimeException failure) {
                Logger.warn("Arena wave admission failed: " + failure.getMessage());
                if (scheduledRun == runGeneration && arenaState != ArenaState.IDLE) defeat();
                return;
            }
            if (scheduledRun != runGeneration || arenaState == ArenaState.IDLE) return;
            arenaState = ArenaState.ACTIVE;
            roundDamage.clear();
        }, 20L * delayBetweenWaves);
    }

    private void arenaWatchdog() {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (arenaState != ArenaState.ACTIVE) return;
                for (CustomBossEntity customBossEntity : (HashSet<CustomBossEntity>) customBosses.clone())
                    if (!customBossEntity.exists()) removeBoss(customBossEntity);
                if (!nonEliteMobsEntities.isEmpty())
                    for (Entity entity : (HashSet<Entity>) nonEliteMobsEntities.clone())
                        if (!entity.isValid()) removeBoss(entity);
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 0L, 20L);
    }

    public void removeBoss(CustomBossEntity customBossEntity) {
        customBosses.remove(customBossEntity);
        if (arenaState == ArenaState.ACTIVE && customBosses.isEmpty() && nonEliteMobsEntities.isEmpty()) nextWave();
    }

    public void removeBoss(Entity nonEliteEntity) {
        nonEliteMobsEntities.remove(nonEliteEntity);
        if (arenaState == ArenaState.ACTIVE && customBosses.isEmpty() && nonEliteMobsEntities.isEmpty()) nextWave();
    }

    // on_spawn runs synchronously, before the successful spawn is added to customBosses.
    private CustomBossEntity spawningBoss;

    @Override
    protected boolean ownsScriptBoss(EliteEntity source) {
        return !resetting && arenaState != ArenaState.IDLE
                && (source == spawningBoss || customBosses.contains(source));
    }

    private boolean spawnBosses() {
        if (arenaWaves.getWaveEntities(currentWave) == null) return false;
        long generation = runGeneration;
        highestArenaMobLevel = -1;
        for (ArenaEntity arenaEntity : arenaWaves.getWaveEntities(currentWave)) {
            if (!arenaEntity.isMythicMob()) {
                CustomBossEntity customBossEntity = CustomBossEntity.createCustomBossEntity(arenaEntity.getBossfile());
                if (customBossEntity == null) {
                    Logger.warn("Failed to generate custom boss " + arenaEntity.getBossfile() + " because the filename was not valid!");
                    return false;
                }
                customBossEntity.setNormalizedCombat();
                customBossEntity.setEliteLoot(false);
                customBossEntity.setVanillaLoot(false);
                customBossEntity.setRandomLoot(false);
                spawningBoss = customBossEntity;
                try {
                    customBossEntity.spawn(container.spawnPoint(arenaEntity.getSpawnPointName()), true);
                } finally {
                    spawningBoss = null;
                }
                if (generation != runGeneration || arenaState == ArenaState.IDLE) {
                    customBossEntity.remove(RemovalReason.OTHER);
                    return false;
                }
                if (customBossEntity.getLevel() > highestArenaMobLevel)
                    highestArenaMobLevel = customBossEntity.getLevel();
                if (!customBossEntity.exists()) {
                    Logger.warn("Arena " + getCustomArenasConfigFields().getArenaName() + " failed to spawn boss " + customBossEntity.getCustomBossesConfigFields().getFilename());
                    customBossEntity.remove(RemovalReason.OTHER);
                    return false;
                } else customBosses.add(customBossEntity);

            } else {
                //MythicMobs integration
                try {
                    Entity mythicMob = MythicMobsInterface.spawn(container.spawnPoint(arenaEntity.getSpawnPointName()), arenaEntity.getBossfile(), arenaEntity.getLevel());
                    if (mythicMob != null && generation == runGeneration && arenaState != ArenaState.IDLE)
                        nonEliteMobsEntities.add(mythicMob);
                    else {
                        if (mythicMob != null) mythicMob.remove();
                        Logger.warn("Failed to spawn MythicMobs entity '" + arenaEntity.getBossfile() + "' at spawn point " + arenaEntity.getSpawnPointName() + " with level " + arenaEntity.getLevel() + " because MythicMobs did not recognize the name of the entity!");
                        return false;
                    }
                } catch (Exception e) {
                    Logger.warn("Failed to spawn MythicMobs entity '" + arenaEntity.getBossfile() + "' at spawn point " + arenaEntity.getSpawnPointName() + " with level " + arenaEntity.getLevel() + " due to a MythicMobs error - there is a high chance mob spawning is being prevented in this area!");
                    return false;
                }
            }
        }
        return !customBosses.isEmpty() || !nonEliteMobsEntities.isEmpty();
    }

    private void doRewards() {
        //Note: here current wave is decreased by 1 because the reward runs at the top of the next wave method.
        //So basically it runs at the start of the wave, hence it should reward whatever the previous wave had.
        ArrayList<Player> validPlayers = new ArrayList<>();
        double minimumDamageThreshold = 0;
        double totalDamage = 0;
        for (Map.Entry<Player, Double> entry : roundDamage.entrySet())
            totalDamage += entry.getValue();

        minimumDamageThreshold = totalDamage * .1;
        for (Map.Entry<Player, Double> entry : roundDamage.entrySet())
            if (entry.getValue() >= minimumDamageThreshold) validPlayers.add(entry.getKey());

        // Only players who dealt at least 10% of the wave's tracked damage are rewarded. A lone player is always
        // rewarded, and so is everyone when no player damage was tracked, since contribution cannot be judged.
        boolean judgeContribution = totalDamage > 0 && super.players.size() > 1;

        super.players.forEach(player -> {
            if (judgeContribution && !validPlayers.contains(player)) return;
            if (highestArenaMobLevel > 0) {
                // Guild rank loot limiter removed
                if (Math.abs(ElitePlayerInventory.getPlayer(player).getFullPlayerTier(true) - highestArenaMobLevel) > ItemSettingsConfig.getLootLevelDifferenceLockout()) {
                    Logger.sendSimpleMessage(player, ItemSettingsConfig.getLevelRangeTooDifferent()
                            .replace("$playerLevel", ElitePlayerInventory.playerInventories.get(player.getUniqueId()).getFullPlayerTier(false) + "")
                            .replace("$bossLevel", highestArenaMobLevel + ""));
                    return;
                }
            }
            customArenasConfigFields.getArenaRewards().arenaReward(player, currentWave - 1, highestArenaMobLevel);
        });
    }

    @Override
    protected void endMatch() {
        super.endMatch();
        arenaState = ArenaState.IDLE;
        //victory state
        if (currentWave > getCustomArenasConfigFields().getWaveCount()) {
            participants.forEach(player -> player.sendTitle(ArenasConfig.getVictoryTitle().replace("$wave", customArenasConfigFields.getWaveCount() + ""), ArenasConfig.getVictorySubtitle().replace("$wave", customArenasConfigFields.getWaveCount() + ""), 20, 20 * 10, 20));
            StringBuilder playerNames = new StringBuilder();
            for (Player player : participants)
                playerNames.append(player.getName()).append(" ");
            Bukkit.getServer().broadcastMessage(ArenasConfig.getVictoryBroadcast().replace("$players", playerNames.toString()).replace("$arenaName", customArenasConfigFields.getArenaName()));
            ArenaCompleteEvent.ArenaCompleteEventHandler.call(this);
        } else if (currentWave > 0) // A countdown that stopped for lack of players was no fight to lose.
            participants.forEach(player -> player.sendTitle(ArenasConfig.getDefeatTitle().replace("$wave", currentWave + ""), ArenasConfig.getDefeatSubtitle().replace("$wave", currentWave + ""), 20, 20 * 10, 20));

        long endingRun = runGeneration;
        Bukkit.getScheduler().scheduleSyncDelayedTask(MetadataHandler.PLUGIN, () -> {
            if (endingRun == runGeneration) destroyMatch();
        }, 20L * customArenasConfigFields.getDelayBetweenWaves());
    }

    private long runGeneration;
    private boolean resetting;

    @Override
    protected void destroyMatch() {
        if (resetting) return;
        resetting = true;
        try {
            // Normal teardown still removes the wave before evacuating the players.
            try {
                clearWave();
            } finally {
                super.destroyMatch();
            }
        } finally {
            container.release(this);
            resetting = false;
        }
    }

    @Override
    protected void onReset() {
        super.onReset();
        // MagmaCore resets directly after a failed start, bypassing destroyMatch().
        if (!resetting) clearAbortedRun();
    }

    @Override
    protected void onDestroy() {
        if (!resetting) clearAbortedRun();
    }

    private void clearAbortedRun() {
        resetting = true;
        try {
            clearWave();
        } finally {
            container.release(this);
            resetting = false;
        }
    }

    private void clearWave() {
        runGeneration++;
        arenaState = ArenaState.IDLE;
        currentWave = 0;
        for (CustomBossEntity boss : new HashSet<>(customBosses)) {
            try {
                boss.remove(RemovalReason.ARENA_RESET);
            } catch (RuntimeException failure) {
                Logger.warn("Could not remove arena boss during reset: " + failure.getMessage());
            }
        }
        customBosses.clear();
        for (Entity entity : new HashSet<>(nonEliteMobsEntities)) {
            try {
                entity.remove();
            } catch (RuntimeException failure) {
                Logger.warn("Could not remove arena entity during reset: " + failure.getMessage());
            }
        }
        nonEliteMobsEntities.clear();
    }

    private enum ArenaState {
        IDLE, COOLDOWN, ACTIVE
    }

    public static class ArenaInstanceEvents implements Listener {
        @EventHandler
        public void onEliteDeath(EliteMobDeathEvent event) {
            if (!(event.getEliteEntity() instanceof CustomBossEntity)) return;
            for (ArenaInstance arenaInstance : arenaInstances.values())
                if (arenaInstance.getCustomBosses().contains((CustomBossEntity) event.getEliteEntity())) {
                    arenaInstance.removeBoss((CustomBossEntity) event.getEliteEntity());
                    return;
                }
        }

        @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
        public void onEliteDamages(EliteMobDamagedByPlayerEvent event) {
            if (PlayerData.getMatchInstance(event.getPlayer()) == null) return;
            if (!(PlayerData.getMatchInstance(event.getPlayer()) instanceof ArenaInstance arenaInstance)) return;
            arenaInstance.getRoundDamage().merge(event.getPlayer(), event.getDamage(), Double::sum);
        }
    }

    /**
     * Drains pendingArenas as worlds come online. Fixes the "Invalid arena
     * name!" symptom on first server start where arena worlds (Multiverse or
     * just slow startup) aren't loaded yet when EliteMobs's
     * {@code asyncInitialization} runs, and the arena was therefore silently
     * skipped instead of being registered.
     */
    public static class ArenaInstanceLoader implements Listener {
        @EventHandler(priority = EventPriority.MONITOR)
        public void onWorldLoad(WorldLoadEvent event) {
            String worldKey = event.getWorld().getName().toLowerCase(Locale.ROOT);
            List<CustomArenasConfigFields> pending = pendingArenas.remove(worldKey);
            if (pending == null || pending.isEmpty()) return;
            for (CustomArenasConfigFields fields : pending) {
                // initializeArena re-parses locations; the world is now resolvable,
                // so the second pass will succeed and the arena lands in arenaInstances.
                initializeArena(fields);
            }
        }
    }
}
