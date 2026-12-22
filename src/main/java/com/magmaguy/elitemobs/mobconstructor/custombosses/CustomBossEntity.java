package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobEnterCombatEvent;
import com.magmaguy.elitemobs.api.EliteMobExitCombatEvent;
import com.magmaguy.elitemobs.api.EliteMobSpawnEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.announcements.InstancedBossAudience;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.EventsConfig;
import com.magmaguy.elitemobs.config.MobCombatSettingsConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.dungeons.EMPackage;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.events.CustomEvent;
import com.magmaguy.elitemobs.mobconstructor.*;
import com.magmaguy.elitemobs.mobconstructor.custombosses.transitiveblocks.TransitiveBlock;
import com.magmaguy.elitemobs.mobconstructor.mobdata.aggressivemobs.EliteMobProperties;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import com.magmaguy.elitemobs.powers.meta.CustomSummonPower;
import com.magmaguy.elitemobs.powers.meta.ElitePower;
import com.magmaguy.elitemobs.pathfinding.patrol.PatrolService;
import com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel;
import com.magmaguy.elitemobs.thirdparty.discordsrv.DiscordSRVAnnouncement;
import com.magmaguy.elitemobs.thirdparty.libsdisguises.DisguiseEntity;
import com.magmaguy.elitemobs.utils.CommandRunner;
import com.magmaguy.elitemobs.utils.EventCaller;
import com.magmaguy.magmacore.util.AttributeManager;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.ChunkLocationChecker;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import javax.annotation.Nullable;
import java.util.*;
import java.util.logging.Level;

public class CustomBossEntity extends EliteEntity implements PersistentObject, PersistentMovingEntity {

    public static Set<CustomBossEntity> dynamicLevelBossEntities = new HashSet<>();
    @Getter
    protected static HashSet<CustomBossEntity> trackableCustomBosses = new HashSet<>();
    private static BukkitTask dynamicLevelUpdater = null;
    private final List<BukkitTask> globalReinforcements = new ArrayList<>();
    BukkitTask mountAttachmentTask;
    @Getter
    protected CustomBossesConfigFields customBossesConfigFields;
    protected CustomBossEntity customBossMount = null;
    protected LivingEntity livingEntityMount = null;
    protected CustomBossEntity mount;
    protected PersistentObjectHandler persistentObjectHandler = null;
    @Setter
    protected Location persistentLocation;
    protected CustomBossTrail customBossTrail;
    private final BossTrackingLifecycle<BossTrackingBar> bossTrackingLifecycle;
    protected Integer escapeMechanism;
    @Getter
    protected PhaseBossEntity phaseBossEntity = null;
    protected String worldName;
    private long lastTick = 0;
    private int attemptsCounter = 1;
    //For use by the phase switcher, which requires passing a specific spawn location for the phase, but when it's for a
    //regional boss this causes issues such as reinforcements getting shifted over to the new spawn location
    @Getter
    @Setter
    private Location respawnOverrideLocation = null;
    @Getter
    @Setter
    private EMPackage emPackage = null;
    @Setter
    private CustomSpawn customSpawn = null;
    private int existsFailureCount = 0;
    @Getter
    @Setter
    private boolean isMount = false;
    /** A model mount keeps its body tracked by clients, so a seated player rides it instead of staying behind. */
    @Getter
    @Setter
    private boolean rideableModel = false;
    @Getter
    @Setter
    private CustomModel customModel = null;
    @Getter
    private boolean normalizedCombat;
    /** Set by an arena or a summoner rather than the boss file, so it holds through every phase. */
    private boolean normalizedCombatForced;
    private Boolean scaledCombatOverride;
    private boolean eventCombat;
    @Getter
    @Setter
    private CustomMusic bossMusic = null;
    @Getter
    @Setter
    private double followDistance;
    @Getter
    @Setter
    private double movementSpeedAttribute;
    @Getter
    @Setter
    private boolean dynamicLevel = false;

    /**
     * Uses a builder pattern in order to construct a CustomBossEntity at an arbitrary point in the future. Does not
     * spawn an entity until the spawn method is invoked. The customBossesConfigFields value isn't final.
     * <p>
     * The {@link CustomBossEntity#setSpawnLocation(Location)} can be assigned at an arbitrary point in the future before the spawn is invoked.
     * Uses:
     * - {@link CustomEvent} queueing through the {@link CustomSpawn} system
     */
    public CustomBossEntity(CustomBossesConfigFields customBossesConfigFields) {
        this(customBossesConfigFields, false);
    }

    /** Overworld events can draw players of any level, even when the boss definition is reused elsewhere. */
    public static CustomBossEntity forEvent(CustomBossesConfigFields fields) {
        return new CustomBossEntity(fields, true);
    }

    private CustomBossEntity(CustomBossesConfigFields customBossesConfigFields, boolean eventCombat) {
        //This creates a placeholder empty EliteMobEntity to be filled in later
        super();
        bossTrackingLifecycle = new BossTrackingLifecycle<>(
                () -> trackableCustomBosses.add(this),
                () -> trackableCustomBosses.remove(this),
                () -> new BossTrackingBar(this));
        // Reject unusable phase definitions before binding powers or scheduling regional work.
        this.customBossesConfigFields = Objects.requireNonNull(customBossesConfigFields);
        this.eventCombat = eventCombat || customBossesConfigFields.getBossType() == BossType.EVENT;
        if (customBossesConfigFields.getPhases() != null)
            this.phaseBossEntity = new PhaseBossEntity(this);
        //This stores everything that will need to be initialized for the EliteMobEntity
        setCustomBossesConfigFields(customBossesConfigFields);
        if (customBossesConfigFields.getSong() != null)
            bossMusic = new CustomMusic(customBossesConfigFields.getSong(), this);
        super.setPersistent(customBossesConfigFields.isPersistent());
        if (this instanceof RegionalBossEntity)
            super.bypassesProtections = true;
        this.emPackage = EMPackage.getContent(customBossesConfigFields.getFilename());
        this.followDistance = customBossesConfigFields.getFollowDistance();
        this.movementSpeedAttribute = customBossesConfigFields.getMovementSpeedAttribute() == null ? 0 : customBossesConfigFields.getMovementSpeedAttribute();
    }

    @Nullable
    public static CustomBossEntity createCustomBossEntity(String filename) {
        CustomBossesConfigFields customBossesConfigFields = CustomBossesConfig.getCustomBoss(filename);
        if (customBossesConfigFields == null)
            return null;
        return new CustomBossEntity(customBossesConfigFields);
    }

    public static void addToUpdatingDynamicLevels(CustomBossEntity customBossEntity) {
        if (!customBossEntity.dynamicLevel) return;
        dynamicLevelBossEntities.add(customBossEntity);
    }

    public static void startUpdatingDynamicLevels() {
        dynamicLevelUpdater = new BukkitRunnable() {
            @Override
            public void run() {
                DynamicLevelPass pass = new DynamicLevelPass();
                Iterator<CustomBossEntity> iterator = dynamicLevelBossEntities.iterator();
                while (iterator.hasNext()) {
                    CustomBossEntity customBossEntity = iterator.next();
                    if (!customBossEntity.isValid()) {
                        iterator.remove(); // Remove from the list instead of canceling
                        continue; // Skip to the next iteration
                    }
                    int currentLevel = customBossEntity.getLevel();
                    customBossEntity.getDynamicLevel(customBossEntity.getLocation(), pass);
                    int newLevel = customBossEntity.getLevel();

                    if (currentLevel == newLevel) {
                        continue; // Skip to the next iteration if the level hasn't changed
                    }

                    // In theory, the damage should update automatically; the only thing that needs updating should be the health
                    double healthShare = customBossEntity.getHealth() / customBossEntity.getMaxHealth();
                    customBossEntity.setMaxHealth();
                    customBossEntity.setNormalizedHealth(healthShare);
                    if (!customBossEntity.refreshScriptedName())
                        CustomBossMegaConsumer.setName(customBossEntity.getLivingEntity(), customBossEntity, customBossEntity.level);
                }
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 20 * 5L, 20 * 5L);
    }

    public static void shutdown() {
        if (dynamicLevelUpdater != null)
            dynamicLevelUpdater.cancel();
        dynamicLevelBossEntities.clear();
        for (CustomBossEntity customBossEntity : new HashSet<>(trackableCustomBosses)) {
            try {
                customBossEntity.removeTracking();
            } catch (RuntimeException exception) {
                MetadataHandler.PLUGIN.getLogger().log(
                        Level.WARNING,
                        "Failed to remove a boss tracking bar during shutdown",
                        exception);
            }
        }
        trackableCustomBosses.clear();
    }

    @Override
    public void setSummoningEntity(EliteEntity summoningEntity) {
        this.summoningEntity = summoningEntity;
        inheritEventCombat(summoningEntity);
        if (summoningEntity instanceof CustomBossEntity)
            this.emPackage = ((CustomBossEntity) summoningEntity).emPackage;
    }

    /** Also used by scripted spawns and mounts that do not share the summoner's cleanup lifetime. */
    public void inheritEventCombat(EliteEntity source) {
        if (source instanceof CustomBossEntity boss && boss.eventCombat && boss.isScaledCombat())
            eventCombat = true;
    }

    /**
     * The customBossesConfigFields is not final, and changes if the boss has phases, loading the configuration from the phases as the fight goes along.
     *
     * @param customBossesConfigFields Configuration file to be used as the basis of the values of the boss.
     */
    public void setCustomBossesConfigFields(CustomBossesConfigFields customBossesConfigFields) {
        this.customBossesConfigFields = customBossesConfigFields;
        normalizedCombat = customBossesConfigFields.isNormalizedCombat();
        if (phaseBossEntity != null)
            normalizedCombat = phaseBossEntity.getPhase1Config().isNormalizedCombat();
        if (normalizedCombatForced || MobCombatSettingsConfig.isNormalizeRegionalBosses() && this instanceof RegionalBossEntity)
            normalizedCombat = true;
        scaledCombatOverride = customBossesConfigFields.getScaledCombatOverride();
        if (eventCombat && scaledCombatOverride == null && phaseBossEntity != null)
            scaledCombatOverride = phaseBossEntity.getPhase1Config().getScaledCombatOverride();
        super.setDamageMultiplier(customBossesConfigFields.getDamageMultiplier());
        super.setHealthMultiplier(customBossesConfigFields.getHealthMultiplier());
        super.setEliteLoot(customBossesConfigFields.isDropsEliteMobsLoot());
        super.setRandomLoot(customBossesConfigFields.isDropsRandomLoot());
        super.setVanillaLoot(customBossesConfigFields.isDropsVanillaLoot());
        // Only overwrite the existing level when the new config provides an
        // explicit positive value. A config-level of -1 is the dynamic-level
        // sentinel and must not clobber a level that was previously fixed
        // (e.g. by an InstancedBossEntity constructor pulling the dungeon's
        // selected level, or by a command that spawned the boss with an
        // explicit level). Without this guard, every phase switch of a
        // dynamic-level phase boss reset the boss back to -1 and the spawn()
        // path immediately re-applied the get-nearest-player dynamic scaling
        // — turning instanced dungeon bosses into player-scaling mobs mid-fight
        // instead of holding the instance level for the whole encounter.
        int newConfigLevel = customBossesConfigFields.getLevel();
        if (newConfigLevel != -1 || super.level == -1) {
            super.setLevel(newConfigLevel);
        }
        setPluginName();
        super.setElitePowers(ElitePowerParser.parsePowers(customBossesConfigFields, this));
        if (this instanceof RegionalBossEntity) {
            ((RegionalBossEntity) this).setOnSpawnTransitiveBlocks(TransitiveBlock.serializeTransitiveBlocks(customBossesConfigFields.getOnSpawnBlockStates(), customBossesConfigFields.getFilename()));
            ((RegionalBossEntity) this).setOnRemoveTransitiveBlocks(TransitiveBlock.serializeTransitiveBlocks(customBossesConfigFields.getOnRemoveBlockStates(), customBossesConfigFields.getFilename()));
        }
    }

    public void spawn(Location spawnLocation, int level, boolean silent) {
        super.level = level;
        super.spawnLocation = spawnLocation;
        spawn(spawnLocation, silent);
    }

    public void spawn(Location spawnLocation, boolean silent) {
        if (spawnLocation != null && spawnLocation.getWorld() != null && lastTick == spawnLocation.getWorld().getFullTime())
            attemptsCounter++;
        else
            attemptsCounter = 1;
        if (spawnLocation != null && spawnLocation.getWorld() != null)
            lastTick = spawnLocation.getWorld().getFullTime();
        //Use exists() here as the persistent entities will not try to respawn through this method
        if (exists()) {
            Logger.warn("Warning: " + customBossesConfigFields.getFilename() + " attempted to double spawn " + attemptsCounter + " times!", true);
            return;
        }
        super.spawnLocation = spawnLocation;
        this.persistentLocation = spawnLocation;
        spawn(silent);
    }

    public void spawn(boolean silent) {
        spawn(SpawnLifecycle.fromSilentFlag(silent));
    }

    protected void spawn(SpawnLifecycle.Context spawnContext) {
        spawn(spawnContext, null);
    }

    /** Native Minds provide the body; configuration and spawn lifecycle remain owned here. */
    public void spawnWithBody(Location location,
                              java.util.function.Function<java.util.function.Consumer<LivingEntity>, LivingEntity> bodyFactory) {
        if (exists()) throw new IllegalStateException("Custom boss is already spawned");
        this.spawnLocation = location.clone();
        this.persistentLocation = location.clone();
        spawn(SpawnLifecycle.fromSilentFlag(true), java.util.Objects.requireNonNull(bodyFactory));
    }

    private void spawn(SpawnLifecycle.Context spawnContext,
                       java.util.function.Function<java.util.function.Consumer<LivingEntity>, LivingEntity> bodyFactory) {
        if (hasSuspendedMindBody()) return;
        if (livingEntity != null && livingEntity.isValid())
            return;

        Location effectiveSpawnLocation = resolveSpawnLocation();
        if (effectiveSpawnLocation != null) persistentLocation = effectiveSpawnLocation.clone();

        if (isPersistent && persistentObjectHandler == null)
            persistentObjectHandler = new PersistentObjectHandler(this);
        else if (isPersistent) persistentObjectHandler.updatePersistentLocation(effectiveSpawnLocation);

        if (effectiveSpawnLocation == null) {
            Logger.warn("Boss " + customBossesConfigFields.getFilename() + " has a null location! This is probably due to an incorrectly configured regional location!");
            return;
        }

        // Keep the persistent registration so chunk loading can retry this deferred spawn.
        if (!isMount && !PatrolService.canMaterialize(this, effectiveSpawnLocation))
            return;

        //This is a bit dumb but -1 is reserved for dynamic levels, commands can force a dynamic to spawn with a level so check that
        if (customBossesConfigFields.getLevel() == -1 && level == -1) {
            dynamicLevel = true;
            getDynamicLevel(effectiveSpawnLocation);
        }

        // The body must use the same destination as persistence and the chunk readiness check.
        setRespawnOverrideLocation(effectiveSpawnLocation);
        super.livingEntity = new CustomBossMegaConsumer(this).spawn(bodyFactory);
        if (super.livingEntity == null)
            Logger.warn("Something just prevented EliteMobs from spawning a Custom Boss! More info up next.");
        if (livingEntity == null || !livingEntity.isValid()) {
            discardFailedMaterialization(livingEntity);
            existsFailureCount++;
            if (existsFailureCount > 10) {
                if (existsFailureCount == 11) {
                    Logger.warn("EliteMobs tried and failed to spawn " + customBossesConfigFields.getFilename() + " " + existsFailureCount + "times, probably due to regional protections or third party plugin incompatibilities.");
                    Logger.warn("To avoid cluttering up console, these warnings will now only appear once 6000 attempts for this boss. ");
                }
                if (existsFailureCount % 6000 == 0) {
                    Logger.warn("EliteMobs tried and failed to spawn " + customBossesConfigFields.getFilename() + " " + existsFailureCount + "times, probably due to regional protections or third party plugin incompatibilities.");
                    Logger.warn("To avoid cluttering up console, these warnings will now only appear once 6000 attempts for this boss. ");
                }
                return;
            }
            if (existsFailureCount > 1) {
                Logger.warn("EliteMobs tried and failed to spawn " + customBossesConfigFields.getFilename() + " " + existsFailureCount + "times, probably due to regional protections.");
                return;
            }
            Logger.warn("EliteMobs tried and failed to spawn " + customBossesConfigFields.getFilename() + " . Possible reasons for this:");
            Logger.warn("- The region was protected by a plugin (most likely)");
            Logger.warn("- The spawn was interfered with by some incompatible third party plugin");
            Logger.warn("Debug data: ");
            Logger.warn("Chunk is loaded: " + ChunkLocationChecker.chunkAtLocationIsLoaded(effectiveSpawnLocation));
            Logger.warn("Attempted spawn location: " + effectiveSpawnLocation, true);
            return;
        }

        onBodyMaterialized();

        //It isn't worth initializing things that will notify players or spawn additional entities until we are certain that the boss has actually spawned
        if (livingEntity != null) {
            if (bossMusic != null)
                bossMusic.start(this);
            startBossTrails();
            mountEntity();
            //Prevent custom bosses from getting removed when far away, this is important for mounts and reinforcements in large arenas
            getLivingEntity().setRemoveWhenFarAway(false);
        } else
            persistentLocation = spawnLocation;

        SpawnLifecycle.apply(spawnContext, this::setTracking, this::spawnMessage, this::startEscapeMechanismDelay);

        if (summoningEntity != null)
            summoningEntity.addReinforcement(this);

        cancelGlobalReinforcementTasks();
        if (spawnLocation.getWorld() != null)
            for (ElitePower elitePower : elitePowers)
                if (elitePower instanceof CustomSummonPower)
                    ((CustomSummonPower) elitePower).getCustomBossReinforcements().forEach((customBossReinforcement -> {
                        if (customBossReinforcement.summonType.equals(CustomSummonPower.SummonType.GLOBAL))
                            globalReinforcements.add(CustomSummonPower.summonGlobalReinforcement(customBossReinforcement, this));
                    }));

        CommandRunner.runCommandFromList(customBossesConfigFields.getOnSpawnCommands(), new ArrayList<>());
    }

    protected void onBodyMaterialized() {
        if (phaseBossEntity != null) phaseBossEntity.onBodyMaterialized();
    }

    private Location resolveSpawnLocation() {
        // Phase transitions supply a destination without moving the boss's original spawn point.
        if (respawnOverrideLocation != null) return respawnOverrideLocation;
        return PatrolService.materializationLocation(this).orElse(spawnLocation);
    }

    /** Applies the normalized maximum for a new level without healing the boss: it keeps the same share of its health. */
    void setNormalizedHealth(double healthShare) {
        if (!normalizedCombat) return;
        setNormalizedMaxHealth();
        if (Double.isFinite(healthShare)) setHealth(getMaxHealth() * healthShare);
    }

    public void setNormalizedCombat() {
        normalizedCombatForced = true;
        normalizedCombat = true;
        if (livingEntity != null)
            setNormalizedMaxHealth();
    }

    @Override
    public boolean isScaledCombat() {
        // Explicit per-boss config takes priority
        if (Boolean.TRUE.equals(scaledCombatOverride)) return true;
        // Normalized combat bosses (dungeon/regional) never use scaled combat
        if (normalizedCombat) return false;
        if (eventCombat) return scaledCombatOverride == null;
        // Fall back to parent (natural entity check)
        return super.isScaledCombat();
    }

    private void setPluginName() {
        if (customBossesConfigFields.getName() == null) return;
        if (this.level == -1)
            setName(ChatColorConverter.convert(customBossesConfigFields.getName().replace("$level", "?")
                            .replace("$normalLevel", ChatColorConverter.convert("&2[&a" + "?" + "&2]&f"))
                            .replace("$minibossLevel", ChatColorConverter.convert("&6〖&e" + "?" + "&6〗&f"))
                            .replace("$bossLevel", ChatColorConverter.convert("&4『&c" + "?" + "&4』&f"))
                            .replace("$reinforcementLevel", ChatColorConverter.convert("&8〔&7") + "?" + "&8〕&f")
                            .replace("$eventBossLevel", ChatColorConverter.convert("&4「&c" + "?" + "&4」&f"))),
                    false);
        else
            setName(ChatColorConverter.convert(MobLevelPlaceholderFormatter.replaceLevelPlaceholders(
                            customBossesConfigFields.getName(), this, this.level)),
                    false);
    }

    @Override
    public void setName(String name, boolean applyToLivingEntity) {
        super.setName(name, applyToLivingEntity);
        if (isValid() && customModel != null)
            customModel.setName(name, true);
    }

    @Override
    public void setName(EliteMobProperties eliteMobProperties) {
        super.setName(eliteMobProperties);
        if (isValid() && customModel != null) {
            boolean showName = DefaultConfig.isAlwaysShowNametags() || customBossesConfigFields.isAlwaysShowName();
            customModel.setName(name, showName);
        }
    }

    @Override
    public void setNameVisible(boolean isVisible) {
        //Check if the boss is already dead
        if (livingEntity == null) return;
        //If alwaysShowName is set for this boss, override to always visible
        boolean effectiveVisibility = isVisible || customBossesConfigFields.isAlwaysShowName();
        super.setNameVisible(effectiveVisibility);
        if (Bukkit.getPluginManager().isPluginEnabled("LibsDisguises"))
            DisguiseEntity.setDisguiseNameVisibility(effectiveVisibility, livingEntity, name);
        if (customModel != null && isValid())
            customModel.setNameVisible(effectiveVisibility);
    }

    boolean isTimedEventBoss() {
        return customSpawn != null && customSpawn.isEvent();
    }

    public void announceSpawn() {
        SpawnLifecycle.apply(
                SpawnLifecycle.Context.ANNOUNCED,
                this::setTracking,
                this::spawnMessage,
                this::startEscapeMechanismDelay);
    }

    private void setTracking(boolean notifyPlayers) {
        if (customBossesConfigFields.getAnnouncementPriority() < 1 ||
                !MobCombatSettingsConfig.isShowCustomBossLocation())
            return;
        // An explicitly blank spawnMessage skips the click-to-track link; tracking itself stays available.
        bossTrackingLifecycle.activate(notifyPlayers && !customBossesConfigFields.isSilentSpawn());
    }

    public BossTrackingBar getBossTrackingBar() {
        return bossTrackingLifecycle.current();
    }

    void removeTracking(BossTrackingBar expected) {
        bossTrackingLifecycle.deactivate(expected);
    }

    private void removeTracking() {
        bossTrackingLifecycle.deactivate();
    }

    private void spawnMessage() {
        // A missing spawnMessage loads as "", so blank text means there is no message to send.
        if (customBossesConfigFields.getSpawnMessage() == null || customBossesConfigFields.getSpawnMessage().isBlank()) return;
        if (customBossesConfigFields.getAnnouncementPriority() < 1) return;
        if (getLocation() == null) return;
        if (getLocation().getWorld() == null) return;
        String spawnLine = ChatColorConverter.convert(customBossesConfigFields.getSpawnMessage());
        // A boss inside a dungeon instance tells that instance's players only; every other boss keeps the
        // server-wide line, or its world's players under announcementBroadcastWorldOnly.
        InstancedBossAudience.send(this, spawnLine, () -> {
            if (!EventsConfig.isAnnouncementBroadcastWorldOnly())
                Bukkit.broadcastMessage(spawnLine);
            else
                for (Player player : getLocation().getWorld().getPlayers())
                    player.sendMessage(spawnLine);
        });
        if (customBossesConfigFields.getAnnouncementPriority() < 3) return;
        new DiscordSRVAnnouncement(ChatColorConverter.convert(customBossesConfigFields.getSpawnMessage()));
    }

    public void getDynamicLevel(Location bossLocation) {
        getDynamicLevel(bossLocation, new DynamicLevelPass());
    }

    private void getDynamicLevel(Location location, DynamicLevelPass pass) {
        startUpdatingDynamicLevel();
        super.setLevel(pass.highestLevel(location));
    }

    /** One synchronous update pass, never a cache spanning XP changes or reconnects. */
    private static final class DynamicLevelPass {
        private final double radiusSquared = Math.pow(16D * (Bukkit.getViewDistance() + 2D), 2);
        private final Map<World, List<PlayerLevel>> playersByWorld = new HashMap<>();

        private int highestLevel(Location location) {
            if (location == null || location.getWorld() == null) return 1;
            List<PlayerLevel> players = playersByWorld.computeIfAbsent(location.getWorld(), world ->
                    world.getPlayers().stream().map(PlayerLevel::new).toList());
            int level = 1;
            for (PlayerLevel player : players)
                if (player.location.distanceSquared(location) <= radiusSquared)
                    level = Math.max(level, player.level());
            return level;
        }
    }

    private static final class PlayerLevel {
        private final Player player;
        private final Location location;
        private Integer level;
        private PlayerLevel(Player player) {
            this.player = player;
            this.location = player.getLocation();
        }
        private int level() {
            if (level == null) {
                ElitePlayerInventory inventory = ElitePlayerInventory.getPlayer(player);
                level = inventory == null ? 0 : inventory.getNaturalMobSpawnLevel(false);
            }
            return level;
        }
    }

    /**
     * Upsettingly due to how chunk generation works regional bosses in general don't play along well with dynamic bosses
     */
    private void startUpdatingDynamicLevel() {
        if (dynamicLevelUpdater != null) return;
        dynamicLevelBossEntities.add(this);
    }

    private void startBossTrails() {
        customBossTrail = new CustomBossTrail(this);
    }

    private void mountEntity() {
        mount = CustomBossMount.generateMount(this);
    }

    @Nullable
    public Entity getMountEntity() {
        if (livingEntity != null && livingEntity.isInsideVehicle())
            return livingEntity.getVehicle();
        if (customBossMount != null && customBossMount.getLivingEntity() != null && customBossMount.getLivingEntity().isValid())
            return customBossMount.getLivingEntity();
        if (livingEntityMount != null && livingEntityMount.isValid())
            return livingEntityMount;
        if (mount != null && mount.getLivingEntity() != null && mount.getLivingEntity().isValid())
            return mount.getLivingEntity();
        return null;
    }

    @Nullable
    public CustomBossEntity getCustomBossMount() {
        return customBossMount != null ? customBossMount : mount;
    }

    @Nullable
    public LivingEntity getLivingEntityMount() {
        return livingEntityMount;
    }

    private void startEscapeMechanismDelay() {
        if (escapeMechanism != null) Bukkit.getScheduler().cancelTask(escapeMechanism);
        escapeMechanism = CustomBossEscapeMechanism.startEscape(customBossesConfigFields.getTimeout(), this);
    }

    private void cullReinforcements(boolean cullGlobal) {
        if (cullGlobal)
            new ArrayList<>(globalReinforcementEntities).forEach(customBossEntity -> customBossEntity.remove(RemovalReason.REINFORCEMENT_CULL));
        for (CustomBossEntity customBossEntity : new ArrayList<>(eliteReinforcementEntities))
            if (customBossEntity != null)
                customBossEntity.remove(RemovalReason.REINFORCEMENT_CULL);
        for (Entity entity : nonEliteReinforcementEntities)
            if (entity != null)
                entity.remove();

        if (cullGlobal)
            globalReinforcementEntities.clear();
        eliteReinforcementEntities.clear();
        nonEliteReinforcementEntities.clear();
    }

    private void cancelGlobalReinforcementTasks() {
        for (BukkitTask task : globalReinforcements)
            if (task != null) task.cancel();
        globalReinforcements.clear();
    }

    @Override
    public Location getLocation() {
        if (getLivingEntity() != null) return getLivingEntity().getLocation();
        return PatrolService.logicalLocation(this).orElse(persistentLocation);
    }

    @Override
    public Location getPersistentLocation() {
        if (respawnOverrideLocation != null) return respawnOverrideLocation;
        Location patrolLocation = PatrolService.materializationLocation(this).orElse(null);
        if (patrolLocation != null) return patrolLocation;
        if (persistentLocation == null && getLocation() != null) persistentLocation = getLocation();
        if (persistentLocation == null && spawnLocation != null) persistentLocation = spawnLocation;
        return persistentLocation;
    }

    /** Updates persistence without changing the authored route origin. */
    public void updatePersistentLocation(Location location) {
        if (location == null) return;
        persistentLocation = location.clone();
        if (persistentObjectHandler != null)
            persistentObjectHandler.updatePersistentLocation(persistentLocation);
    }

    public String getWorldName() {
        return worldName;
    }


    public double getDamageModifier(Material material) {
        return customBossesConfigFields.getDamageModifier(material);
    }

    public void resetLivingEntity(LivingEntity livingEntity, CreatureSpawnEvent.SpawnReason spawnReason) {
        new CustomBossMegaConsumer(this).applyBossFeatures(livingEntity);
        super.setLivingEntity(livingEntity, spawnReason);
    }

    /**
     * Puts the model back on this boss after FreeMinecraftModels reloaded. The reload removes every model and gives
     * the mob its vanilla look; the fight, powers and health go on.
     */
    public void refreshCustomModel() {
        if (!isValid()) return;
        // A boss that spawned during the reload has no model yet. It may wear its disguise instead, and keeps that.
        if (customModel == null && (!customBossesConfigFields.isCustomModelExists() || customBossesConfigFields.getDisguise() != null
                && Bukkit.getPluginManager().isPluginEnabled("LibsDisguises"))) return;
        // The old model is already gone.
        customModel = null;
        String modelName = customBossesConfigFields.getCustomModel();
        if (!CustomModel.modelExists(modelName)) return;
        customModel = CustomModel.generateCustomModel(getLivingEntity(), modelName, getName(), isRideableModel());
        if (customModel != null)
            customModel.setName(getName(), isInCombat() || DefaultConfig.isAlwaysShowNametags()
                    || customBossesConfigFields.isAlwaysShowName());
    }

    void discardFailedMaterialization(LivingEntity body) {
        try {
            discardSpawnBody(body);
        } finally {
            customModel = null;
        }
    }

    @Override
    public boolean exists() {
        return super.exists() || persistentObjectHandler != null;
    }

    @Override
    public double getEncounterMaxHealth() {
        return phaseBossEntity == null ? super.getEncounterMaxHealth() : phaseBossEntity.getEncounterMaxHealth();
    }

    @Override
    public void clearDamagers() {
        super.clearDamagers();
        // Damage counted from zero again is measured from the current phase, not the phases already behind it.
        if (phaseBossEntity != null) phaseBossEntity.forgetFinishedPhases();
    }

    @Override
    public void fullHeal() {
        if (this instanceof InstancedBossEntity) {
            return;
        }
        if (phaseBossEntity == null || phaseBossEntity.isInFirstPhase()) {
            if (phaseBossEntity != null) phaseBossEntity.resetToFirstPhase();
            super.fullHeal();
            return;
        }
        phaseBossEntity.resetToFirstPhase();
        clearDamagers();
    }

    @Override
    public void remove(RemovalReason removalReason) {
        beginRemovalCall();
        try {
            cancelGlobalReinforcementTasks();
            if (mountAttachmentTask != null) {
                mountAttachmentTask.cancel();
                mountAttachmentTask = null;
            }
            dynamicLevelBossEntities.remove(this);
            if (livingEntity != null) persistentLocation = livingEntity.getLocation();
            //Remove the living entity
            super.remove(removalReason);
            //Remove things tied to the living entity
            if (customBossTrail != null) customBossTrail.terminateTrails();
            if (livingEntityMount != null) livingEntityMount.remove();
            if (customBossMount != null) customBossMount.remove(RemovalReason.REINFORCEMENT_CULL);
            if (customBossesConfigFields.isCullReinforcements() || removalReason.equals(RemovalReason.PHASE_BOSS_RESET))
                cullReinforcements(false);

        if (removalReason.equals(RemovalReason.PHASE_BOSS_PHASE_END))
            if (inCombat)
                new EventCaller(new EliteMobExitCombatEvent(this, EliteMobExitCombatEvent.EliteMobExitCombatReason.PHASE_SWITCH));

        boolean bossInstanceEnd =
                removalReason.equals(RemovalReason.KILL_COMMAND) ||
                        removalReason.equals(RemovalReason.DEATH) ||
                        removalReason.equals(RemovalReason.BOSS_TIMEOUT) ||
                        removalReason.equals(RemovalReason.SHUTDOWN) ||
                        removalReason.equals(RemovalReason.ARENA_RESET) ||
                        removalReason.equals(RemovalReason.REMOVE_COMMAND) ||
                        removalReason.equals(RemovalReason.REINFORCEMENT_CULL) ||
                        removalReason.equals(RemovalReason.WORLD_UNLOAD) && this instanceof InstancedBossEntity;

        //A phase change only retires the body, so the timeout, tracking and event of a boss that isn't persistent go on
        if (!isPersistent && removalReason != RemovalReason.PHASE_BOSS_PHASE_END && removalReason != RemovalReason.PHASE_BOSS_RESET)
            bossInstanceEnd = true;

        if (bossInstanceEnd) {
            if (!(this instanceof RegionalBossEntity) || this instanceof InstancedBossEntity)
                EntityTracker.getEliteMobEntities().remove(super.eliteUUID);
            callRemoveEventOnce(removalReason);
            if (escapeMechanism != null) Bukkit.getScheduler().cancelTask(escapeMechanism);
            trackableCustomBosses.remove(this);
            if (persistentObjectHandler != null) {
                persistentObjectHandler.remove();
                persistentObjectHandler = null;
            }
            removeTracking();
            //The reset readies this object for its next spawn. Once a shutdown or /em reload starts, no boss object
            //spawns again, whatever the removal reason (dungeon teardown removes with WORLD_UNLOAD, culls with
            //REINFORCEMENT_CULL), and rebuilding the phase 1 powers would schedule their tasks on a disabled plugin.
            //A killed boss resets once the removal event has applied the blocks of the phase it ended in.
            if (!MetadataHandler.shutdownRequested &&
                    !removalReason.equals(RemovalReason.SHUTDOWN) &&
                    !removalReason.equals(RemovalReason.DEATH) &&
                    !removalReason.equals(RemovalReason.KILL_COMMAND) &&
                    !removalReason.equals(RemovalReason.ARENA_RESET))
                if (phaseBossEntity != null)
                    phaseBossEntity.silentReset();
            if (summoningEntity != null)
                summoningEntity.removeReinforcement(this);
            if (customSpawn != null)
                customSpawn.setKeepTrying(false);

            if (customBossesConfigFields.isCullReinforcements()) cullReinforcements(true);
            else for (CustomBossEntity pending : new ArrayList<>(globalReinforcementEntities))
                if (!pending.exists()) pending.remove(RemovalReason.REINFORCEMENT_CULL);

        } else if (removalReason.equals(RemovalReason.CHUNK_UNLOAD) || removalReason.equals(RemovalReason.WORLD_UNLOAD)) {
            //Cancel boss tracking bar to prevent task leak and potential NPE from stale world references
            removeTracking();
            //when bosses get removed due to chunk unloads and are persistent they should remain stored
            if (persistentObjectHandler != null)
                persistentObjectHandler.updatePersistentLocation(getPersistentLocation());
        }

            if (!removalReason.equals(RemovalReason.PHASE_BOSS_PHASE_END) && bossMusic != null) {
                bossMusic.stop();
            }
        } finally {
            finishRemovalCall();
        }
    }

    @Override
    public void chunkLoad() {
        restorePersistedSpawn(SpawnLifecycle.Context.SILENT);
    }

    protected final void restorePersistedSpawn(SpawnLifecycle.Context spawnContext) {
        Objects.requireNonNull(spawnContext, "context");
        if (respawnOverrideLocation == null)
            setRespawnOverrideLocation(PatrolService.materializationLocation(this).orElse(persistentLocation));
        spawn(spawnContext);
    }

    @Override
    public void chunkUnload() {
        remove(RemovalReason.CHUNK_UNLOAD);
    }

    /**
     * Restores the world reference and, when the boss already sits in a loaded chunk, spawns it straight away.
     * <p>
     * Only re-attaching the world is not enough. A boss whose world was unloaded is filed in
     * {@link com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler} under the world name, and the handler only
     * hands it back to chunk-based tracking here. Bukkit loads a world's spawn chunks inside
     * {@code Bukkit.createWorld} - before {@code WorldLoadEvent} is dispatched - so the {@code ChunkLoadEvent} for
     * those chunks has already fired by the time this runs. Without spawning here the boss waits forever for a chunk
     * event that will never come again. {@code WormholeEntry#worldLoad} has always done this; custom bosses did not.
     */
    @Override
    public void worldLoad(World world) {
        if (spawnLocation != null)
            spawnLocation.setWorld(world);
        if (persistentLocation != null)
            persistentLocation.setWorld(world);
        if (respawnOverrideLocation != null)
            respawnOverrideLocation.setWorld(world);
        if (phaseBossEntity != null)
            phaseBossEntity.setOriginalSpawnWorld(world);
        Location effectiveLocation = resolveSpawnLocation();
        if (effectiveLocation == null || effectiveLocation.getWorld() == null) return;
        //Deliberately mirrors WormholeEntry: leave unloaded chunks to the ChunkLoadEvent path rather than letting
        //spawn() fail and log a protection/incompatibility warning for a chunk that simply is not there yet.
        if (!PatrolService.canMaterialize(this, effectiveLocation)) return;
        chunkLoad();
    }

    @Override
    public void worldUnload() {
        remove(RemovalReason.WORLD_UNLOAD);
        //Mirror of worldLoad's setWorld(world): while the world is unloaded the stored locations
        //keep coordinates only, so the unloaded ServerLevel can actually be garbage collected —
        //regional bosses stay tracked across world reloads and pinned their old world otherwise.
        if (spawnLocation != null) spawnLocation.setWorld(null);
        if (persistentLocation != null) persistentLocation.setWorld(null);
        if (respawnOverrideLocation != null) respawnOverrideLocation.setWorld(null);
        if (phaseBossEntity != null) phaseBossEntity.setOriginalSpawnWorld(null);
    }

    /**
     * Adds the persistent location to the world references checked when a world unloads:
     * bosses waiting out a chunk unload hold their last position through it.
     */
    @Override
    public boolean referencesWorld(org.bukkit.World world) {
        if (super.referencesWorld(world)) return true;
        return persistentLocation != null && world.equals(persistentLocation.getWorld());
    }

    public static class CustomBossEntityEvents implements Listener {
        public static void slowRegionalBoss(RegionalBossEntity regionalBossEntity) {
            if (regionalBossEntity.getCustomBossesConfigFields().isAlert()) return;
            if (regionalBossEntity.getLivingEntity() == null) return;
            if (regionalBossEntity.getMovementSpeedAttribute() > .12)
                AttributeManager.setAttribute(regionalBossEntity.getLivingEntity(), "generic_movement_speed",.12);
            AttributeManager.setAttribute(regionalBossEntity.getLivingEntity(),"generic_follow_range",AttributeManager.getAttributeBaseValue(regionalBossEntity.getLivingEntity(), "generic_follow_range") / 3D);
        }

        @EventHandler
        public void slowAndBlindRegionalBossesOutOfCombat(EliteMobExitCombatEvent event) {
            if (event.getEliteMobEntity() instanceof RegionalBossEntity regionalBossEntity && regionalBossEntity.exists())
                slowRegionalBoss(regionalBossEntity);
        }

        @EventHandler
        public void slowAndBlindRegionalBossesOnSpawn(EliteMobSpawnEvent event) {
            if (event.getEliteMobEntity() instanceof RegionalBossEntity regionalBossEntity)
                slowRegionalBoss(regionalBossEntity);
        }

        @EventHandler(ignoreCancelled = true)
        public void removeSlowEvent(EliteMobEnterCombatEvent eliteMobEnterCombatEvent) {
            if (!(eliteMobEnterCombatEvent.getEliteMobEntity() instanceof RegionalBossEntity regionalBossEntity))
                return;
            regionalBossEntity.removeSlow();
        }

        @EventHandler(ignoreCancelled = true)
        public void onExitCombat(EliteMobExitCombatEvent event) {
            if (!(event.getEliteMobEntity() instanceof CustomBossEntity)) return;
            if (!((CustomBossEntity) event.getEliteMobEntity()).customBossesConfigFields.isCullReinforcements())
                return;
            ((CustomBossEntity) event.getEliteMobEntity()).cullReinforcements(false);
        }

        @EventHandler
        public void onEliteSpawnEvent(EliteMobSpawnEvent event) {
            if (event.getEliteMobEntity() instanceof CustomBossEntity customBossEntity)
                addToUpdatingDynamicLevels(customBossEntity);
        }
    }

}
