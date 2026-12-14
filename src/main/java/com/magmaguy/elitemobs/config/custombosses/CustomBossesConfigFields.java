package com.magmaguy.elitemobs.config.custombosses;


import com.magmaguy.elitemobs.config.ConfigurationEngine;
import com.magmaguy.elitemobs.config.CustomConfigFields;
import com.magmaguy.elitemobs.config.MobCombatSettingsConfig;
import com.magmaguy.elitemobs.items.customloottable.CustomLootTable;
import com.magmaguy.elitemobs.mobconstructor.BossType;
import com.magmaguy.elitemobs.mobconstructor.mobdata.aggressivemobs.EliteMobProperties;
import com.magmaguy.elitemobs.pathfinding.patrol.PatrolRoute;
import com.magmaguy.elitemobs.powers.scripts.caching.EliteScriptBlueprint;
import com.magmaguy.elitemobs.powers.scripts.loading.ScriptValueNormalizer;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.Bukkit;
import com.magmaguy.elitemobs.MetadataHandler;

public class CustomBossesConfigFields extends CustomConfigFields {

    @Getter
    private static final Map<String, CustomBossesConfigFields> regionalElites = new HashMap<>();
    @Getter
    private CustomLootTable customLootTable = null;
    @Getter
    @Setter
    private EntityType entityType = EntityType.ZOMBIE;
    @Getter
    @Setter
    private String behavior;
    @Setter
    private String name = "Default Name";
    @Setter
    private String level = "dynamic";
    @Getter
    @Setter
    private boolean isPersistent = false;
    @Getter
    @Setter
    private double healthMultiplier = 1;
    @Getter
    @Setter
    private double damageMultiplier = 1;
    /** A witch's fixed four-point heal can undo several hits against low-level elites. */
    @Getter
    @Setter
    private boolean preventWitchSelfHealing = true;
    @Getter
    @Setter
    private boolean frozen = false;
    @Getter
    @Setter
    private boolean reinforcement = false;
    @Getter
    @Setter
    private List<String> onDeathCommands = null;
    @Getter
    @Setter
    private List<String> onSpawnCommands = null;
    @Getter
    @Setter
    private List<String> onCombatEnterCommands = null;
    @Getter
    @Setter
    private List<String> onCombatLeaveCommands = null;
    @Getter
    @Setter
    private List<Object> uniqueLootList = null;
    @Getter
    @Setter
    private List<Object> powers = null;
    @Getter
    @Setter
    private List<String> onDamageMessages = null;
    @Getter
    @Setter
    private List<String> onDamagedMessages = null;
    @Getter
    @Setter
    private List<String> trails = null;
    @Getter
    @Setter
    private List<String> phases = null;
    @Getter
    @Setter
    private String locationMessage = null;
    @Getter
    @Setter
    private String mountedEntity = null;
    @Getter
    @Setter
    private String customModelMountPointID = null;
    @Getter
    @Setter
    private String spawnMessage = null;
    /** The file sets spawnMessage to blank text: the boss spawns without a chat line or a click-to-track link. */
    @Getter
    private boolean silentSpawn = false;
    @Getter
    @Setter
    private String deathMessage = null;
    @Getter
    @Setter
    private List<String> deathMessages = null;
    @Getter
    @Setter
    private String escapeMessage = null;
    @Getter
    @Setter
    private boolean baby = false;
    @Getter
    @Setter
    private boolean dropsEliteMobsLoot = true;
    @Getter
    @Setter
    private boolean dropsVanillaLoot = true;
    @Getter
    @Setter
    private boolean dropsRandomLoot = true;
    @Getter
    @Setter
    private boolean dropsSkillXP = true;
    /**
     * Integration with LibsDisguises. Only used if that plugin is loaded.
     */
    @Getter
    @Setter
    private String disguise = null;
    @Getter
    @Setter
    private String customDisguiseData = null;
    @Getter
    @Setter
    private String customModel = null;
    /**
     * Announcement priority:
     * 0 - no messages
     * 1 - spawn/kill/escape messages
     * 2 - spawn/kill/escape messages + player tracking
     * 3 - spawn/kill/escape messages + player tracking + DiscordSRV discord notifications
     * <p>
     * Default is 1 since the spawn messages have to be added to config files intentionally and it's weird to have to
     * enabled them elsewhere on purpose
     */
    @Getter
    @Setter
    private int announcementPriority = 0;
    @Getter
    @Setter
    private Integer followDistance = 0;
    @Getter
    @Setter
    private int spawnCooldown = 0;
    @Getter
    @Setter
    private int timeout = 0;
    @Getter
    @Setter
    private double leashRadius = 0;
    @Getter
    @Setter
    private ItemStack helmet = null;
    @Getter
    @Setter
    private ItemStack chestplate = null;
    @Getter
    @Setter
    private ItemStack leggings = null;
    @Getter
    @Setter
    private ItemStack boots = null;
    @Getter
    @Setter
    private ItemStack mainHand = null;
    @Getter
    @Setter
    private ItemStack offHand = null;
    @Getter
    @Setter
    private boolean regionalBoss = false;
    @Getter
    @Setter
    private boolean cullReinforcements = true;
    @Getter
    @Setter
    private HashMap<Material, Double> damageModifiers = new HashMap();
    @Getter
    @Setter
    private boolean normalizedCombat = false;
    // Omission lets an event choose its combat default without changing this shared boss definition.
    @Getter
    private Boolean scaledCombatOverride;

    public boolean isScaledCombat() {
        return Boolean.TRUE.equals(scaledCombatOverride);
    }

    public void setScaledCombat(boolean scaledCombat) {
        this.scaledCombatOverride = scaledCombat;
    }
    @Getter
    @Setter
    private Double movementSpeedAttribute = null;
    // Only a successful write acknowledges the captured regional revision.
    private final AtomicLong regionalRevision = new AtomicLong();
    private volatile long savedRegionalRevision;
    private volatile long queuedRegionalRevision = -1;
    private final AtomicReference<RegionalSave> pendingRegionalSave = new AtomicReference<>();
    private final AtomicBoolean regionalSaveScheduled = new AtomicBoolean();

    public boolean isFilesOutOfSync() {
        return regionalRevision.get() != savedRegionalRevision;
    }

    public void setFilesOutOfSync(boolean dirty) {
        if (dirty) regionalRevision.incrementAndGet();
        else throw new IllegalArgumentException("Regional state is acknowledged only after successful persistence");
    }

    /** Main-thread snapshot admission; the worker never reads Bukkit configuration or actors. */
    public void saveRegionalSpawnLocations(List<String> locations, boolean flush) {
        long revision = regionalRevision.get();
        if (!flush && regionalSaveScheduled.get() && queuedRegionalRevision == revision) return;
        getWritableFileConfiguration().set("spawnLocations", locations);
        spawnLocations = List.copyOf(locations);
        pendingRegionalSave.set(new RegionalSave(revision, getWritableFileConfiguration().saveToString()));
        queuedRegionalRevision = revision;
        if (flush) {
            writePendingRegionalSave();
        } else if (regionalSaveScheduled.compareAndSet(false, true)) {
            try {
                Bukkit.getScheduler().runTaskAsynchronously(MetadataHandler.PLUGIN, () -> {
                    try {
                        writePendingRegionalSave();
                    } catch (RuntimeException failure) {
                        Logger.warn("Failed to save regional state for " + filename + ": " + failure.getMessage());
                    } finally {
                        regionalSaveScheduled.set(false);
                    }
                });
            } catch (RuntimeException | Error failure) {
                regionalSaveScheduled.set(false);
                throw failure;
            }
        }
    }

    private synchronized void writePendingRegionalSave() {
        RegionalSave snapshot;
        while ((snapshot = pendingRegionalSave.getAndSet(null)) != null) {
            try {
                ConfigurationEngine.fileSaverSerialized(snapshot.yaml(), file);
                savedRegionalRevision = snapshot.revision();
            } catch (RuntimeException | Error failure) {
                // Keep either this failed snapshot or a newer admitted one for the next attempt.
                pendingRegionalSave.compareAndSet(null, snapshot);
                throw failure;
            }
        }
    }

    /** Call under this configuration's monitor before a synchronous edit of the same file. */
    public synchronized void discardQueuedRegionalSave() {
        pendingRegionalSave.set(null);
    }

    private record RegionalSave(long revision, String yaml) {}
    @Getter
    private List<String> onSpawnBlockStates = new ArrayList<>(), onRemoveBlockStates = new ArrayList<>();
    @Getter
    @Setter
    private boolean instanced = false;
    @Getter
    @Setter
    private String phaseSpawnLocation = null;
    @Getter
    @Setter
    private ConfigurationSection rawEliteScripts = null;
    @Getter
    private List<EliteScriptBlueprint> eliteScript = new ArrayList<>();
    @Getter
    @Setter
    private String song = null;
    @Getter
    @Setter
    private boolean alert = false;
    @Getter
    @Setter
    private boolean removeAfterDeath = false;
    @Getter
    @Setter
    private int slimeSize = 4;
    @Getter
    @Setter
    private boolean neutral = false;
    @Getter
    private String onKillMessage;
    @Getter
    @Setter
    private BossType bossType = BossType.NORMAL;
    @Getter
    @Setter
    private boolean classLoot;
    @Getter
    private String classLootDifficulty = "AUTO";
    @Getter
    private String classLootRank = "AUTO";
    @Getter
    private double scale = 1D;
    @Getter
    @Setter
    private boolean silent;
    @Getter
    @Setter
    private boolean ai = true;
    @Getter
    @Setter
    private boolean alwaysShowName = false;
    /** True or false forces this boss's health boss bar on or off; null keeps the health multiplier rule. */
    @Getter
    @Setter
    private Boolean showBossBar = null;
    @Getter
    @Setter
    private List<String> spawnLocations = new ArrayList<>();
    @Getter
    private PatrolRoute patrolRoute;

    /**
     * Creates a new default pre-made Custom Boss. The boss is further customized through a builder pattern.
     */
    public CustomBossesConfigFields(String fileName,
                                    EntityType entityType,
                                    boolean isEnabled,
                                    String name,
                                    String level) {
        super(fileName, isEnabled);
        this.entityType = entityType;
        this.name = name;
        this.level = level;
    }

    public CustomBossesConfigFields(String fileName,
                                    boolean isEnabled) {
        super(fileName, isEnabled);
    }

    public String getName() {
        return name == null ? "Default Name" : name;
    }

    //This method unifies all level placeholders down to $level and applies a custom level for quest display purposes
    public String getCleanName(int level) {
        String cleanNameLevel;
        if (level == 0 && this.level.equalsIgnoreCase("dynamic")) cleanNameLevel = "?";
        else if (level == 0) cleanNameLevel = level + "";
        else if (this.level.equalsIgnoreCase("dynamic")) cleanNameLevel = level + "";
        else cleanNameLevel = this.level;
        return ChatColorConverter.convert(getName().replace("$level", cleanNameLevel)
                .replace("$normalLevel", ChatColorConverter.convert("&2[&a" + cleanNameLevel + "&2]&f"))
                .replace("$minibossLevel", ChatColorConverter.convert("&6〖&e" + cleanNameLevel + "&6〗&f"))
                .replace("$bossLevel", ChatColorConverter.convert("&4『&c" + cleanNameLevel + "&4』&f"))
                .replace("$reinforcementLevel", ChatColorConverter.convert("&8〔&7") + cleanNameLevel + "&8〕&f")
                .replace("$eventBossLevel", ChatColorConverter.convert("&4「&c" + cleanNameLevel + "&4」&f")));
    }

    private boolean hasAnnouncementContent() {
        return hasText(locationMessage) ||
                hasText(spawnMessage) ||
                hasText(deathMessage) ||
                hasText(escapeMessage) ||
                (deathMessages != null && !deathMessages.isEmpty());
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public void runtimeSetLeashRadius(double leashRadius) {
        persistValue("leashRadius", leashRadius);
        this.leashRadius = leashRadius;
    }

    public double getDamageModifier(Material material) {
        return damageModifiers.get(material) == null ? 1 : damageModifiers.get(material);
    }

    public int getLevel() {
        if (level.equalsIgnoreCase("dynamic")) {
            return -1;
        } else {
            try {
                return Integer.valueOf(level);
            } catch (Exception ex) {
                Logger.warn("Regional Elite Mob level for " + getFilename() + " is neither numeric nor dynamic. Fix the configuration for it.");
                return 1;
            }
        }
    }

    public void setOnSpawnBlockStates(List<String> values) {
        List<String> snapshot = List.copyOf(values);
        persistValue("onSpawnBlockStates", snapshot);
        onSpawnBlockStates = snapshot;
    }

    public void setOnRemoveBlockStates(List<String> values) {
        List<String> snapshot = List.copyOf(values);
        persistValue("onRemoveBlockStates", snapshot);
        onRemoveBlockStates = snapshot;
    }

    private synchronized void persistValue(String key, Object value) {
        var writable = getWritableFileConfiguration();
        Object previous = writable.get(key);
        discardQueuedRegionalSave();
        writable.set(key, value);
        try {
            ConfigurationEngine.fileSaverSerialized(writable.saveToString(), file);
        } catch (RuntimeException | Error failure) {
            writable.set(key, previous);
            throw failure;
        }
    }

    @Override
    public void processConfigFields() {
        this.isEnabled = processBoolean("isEnabled", isEnabled, true, true);
        boolean configuredEntityType = configHas("entityType");
        this.entityType = processEnum("entityType", entityType,
                configuredEntityType ? null : EntityType.ZOMBIE, EntityType.class, true);
        if (entityType == null && !configuredEntityType) entityType = EntityType.ZOMBIE;
        if (EliteMobProperties.getPluginData(entityType) == null) {
            Logger.warn("Disabling custom boss " + filename + ": entityType " + entityType + " is not a spawnable creature.");
            isEnabled = false;
            return;
        }
        this.behavior = processString("behavior", behavior, null, false);
        this.instanced = processBoolean("instanced", instanced, false, false);
        this.name = translatableText(filename, "name", processString("name", name, "Default Name", true));
        //Levels are strings because "dynamic" is a valid value
        this.level = processString("level", level, "dynamic", true);
        this.isPersistent = processBoolean("isPersistent", isPersistent, false, false);
        this.healthMultiplier = processDouble("healthMultiplier", healthMultiplier, 1D, false);
        this.damageMultiplier = processDouble("damageMultiplier", damageMultiplier, 1D, false);
        this.preventWitchSelfHealing = processBoolean("preventWitchSelfHealing", preventWitchSelfHealing, true, false);
        this.baby = processBoolean("isBaby", baby, false, false);
        this.dropsEliteMobsLoot = processBoolean("dropsEliteMobsLoot", dropsEliteMobsLoot, true, false);
        this.dropsVanillaLoot = processBoolean("dropsVanillaLoot", dropsVanillaLoot, true, false);
        this.dropsRandomLoot = processBoolean("dropsRandomLoot", dropsRandomLoot, true, false);
        this.dropsSkillXP = processBoolean("dropsSkillXP", dropsSkillXP, true, false);
        this.frozen = processBoolean("frozen", frozen, false, false);
        this.reinforcement = processBoolean("reinforcement", reinforcement, false, false);
        this.onDeathCommands = processStringList("onDeathCommands", onDeathCommands, new ArrayList<>(), false);
        this.onSpawnCommands = processStringList("onSpawnCommands", onSpawnCommands, new ArrayList<>(), false);
        this.onCombatEnterCommands = processStringList("onCombatEnterCommands", onCombatEnterCommands, new ArrayList<>(), false);
        this.onCombatLeaveCommands = processStringList("onCombatLeaveCommands", onCombatLeaveCommands, new ArrayList<>(), false);
        this.deathMessages = translatableText(filename, "deathMessages", processStringList("deathMessages", deathMessages, new ArrayList<>(), false));
        this.uniqueLootList = processList("uniqueLootList", uniqueLootList, new ArrayList<>(), false);
        this.customLootTable = new CustomLootTable(this);

        //this can't be converted directly to an enum list because there are some special string features in here
        this.powers = processList("powers", powers, null, false);
        this.onDamageMessages = translatableText(filename, "onDamageMessages", processStringList("onDamageMessages", onDamageMessages, new ArrayList<>(), false));
        this.onDamagedMessages = translatableText(filename, "onDamagedMessages", processStringList("onDamagedMessages", onDamagedMessages, new ArrayList<>(), false));
        this.trails = processStringList("trails", trails, new ArrayList<>(), false);
        this.phases = processStringList("phases", phases, new ArrayList<>(), false);
        this.phaseSpawnLocation = processString("phaseSpawnLocation", phaseSpawnLocation, null, false);
        this.locationMessage = translatableText(filename, "locationMessage", processString("locationMessage", locationMessage, null, false));
        this.mountedEntity = processString("mountedEntity", mountedEntity, null, false);
        if (mountedEntity != null && mountedEntity.equals(filename)) {
            Logger.warn("Custom Boss " + filename + " has itself for a mount. This makes an infinite loop of the boss mounting itself. The boss mount will not be used for safety reasons.");
            this.mountedEntity = null;
        }
        this.customModelMountPointID = processString("customModelMountPointID", customModelMountPointID, null, false);
        String rawSpawnMessage = processString("spawnMessage", spawnMessage, null, false);
        // A missing spawnMessage also converts to "", so only the raw entry tells an explicitly blank one apart.
        this.silentSpawn = rawSpawnMessage != null && rawSpawnMessage.isBlank();
        this.spawnMessage = translatableText(filename, "spawnMessage", rawSpawnMessage);
        this.deathMessage = translatableText(filename, "deathMessage", processString("deathMessage", deathMessage, null, false));
        this.escapeMessage = translatableText(filename, "escapeMessage", processString("escapeMessage", escapeMessage, null, false));
        this.disguise = processString("disguise", disguise, null, false);
        this.customDisguiseData = processString("customDisguiseData", customDisguiseData, null, false);
        this.customModel = processString("customModel", customModel, null, false);

        this.announcementPriority = processInt("announcementPriority", announcementPriority, hasAnnouncementContent() ? 1 : 0, false);
        this.followDistance = processInt("followDistance", followDistance, 0, false);
        this.spawnCooldown = processInt("spawnCooldown", spawnCooldown, 0, false);
        this.timeout = processInt("timeout", timeout, 0, false);
        this.leashRadius = processDouble("leashRadius", leashRadius, 0, false);
        this.helmet = processItemStack("helmet", helmet, null, false);
        this.chestplate = processItemStack("chestplate", chestplate, null, false);
        this.leggings = processItemStack("leggings", leggings, null, false);
        this.boots = processItemStack("boots", boots, null, false);
        this.mainHand = processItemStack("mainHand", mainHand, null, false);
        this.offHand = processItemStack("offHand", offHand, null, false);
        this.regionalBoss = processBoolean("isRegionalBoss", regionalBoss, false, false);
        // Quest tracking falls back to these authored points when no copy of the boss is loaded, which is the usual
        // state of an instanced boss far from the player. Value and default are the same list, so a file without
        // the key does not get one written into it.
        this.spawnLocations = processStringList("spawnLocations", spawnLocations, spawnLocations, false);
        this.onSpawnBlockStates = processStringList("onSpawnBlockStates", onSpawnBlockStates, new ArrayList<>(), false);
        this.onRemoveBlockStates = processStringList("onRemoveBlockStates", onRemoveBlockStates, new ArrayList<>(), false);

        cullReinforcements = processBoolean("cullReinforcements", cullReinforcements, true, false);
        damageModifiers = processDamageModifiers("damageModifiers", damageModifiers);

        if (MobCombatSettingsConfig.isNormalizeRegionalBosses() && (isRegionalBoss() || isInstanced()))
            this.normalizedCombat = true;
        else
            this.normalizedCombat = processBoolean("normalizedCombat", normalizedCombat, false, false);

        if (configHas("scaledCombat") || scaledCombatOverride != null)
            scaledCombatOverride = processBoolean("scaledCombat", isScaledCombat(), false, false);

        this.movementSpeedAttribute = processDouble("movementSpeedAttribute", movementSpeedAttribute, null, false);

        rawEliteScripts = fileConfiguration.getConfigurationSection("eliteScript");
        try {
            Map<String, Object> normalizedScripts = ScriptValueNormalizer.normalizeSection(rawEliteScripts);
            eliteScript = normalizedScripts.isEmpty()
                    ? new ArrayList<>()
                    : EliteScriptBlueprint.parseBossScripts(normalizedScripts, this);
        } catch (Exception exception) {
            eliteScript = new ArrayList<>();
            Logger.warn("You have a script with invalid data! Script in " + filename + " is not valid.");
            exception.printStackTrace();
        }

        this.song = processString("song", song, null, false);
        this.alert = processBoolean("alert", alert, false, false);
        this.removeAfterDeath = processBoolean("removeAfterDeath", removeAfterDeath, false, false);
        this.slimeSize = processInt("slimeSize", slimeSize, 4, false);
        this.neutral = processBoolean("neutral", neutral, false, false);

        ConfigurationEngine.setString(
                List.of("Sets the message that is shown when a boss is killed", "Placeholders:", "$player - display name of the player (with prefix/suffix)", "$playerName - plain username of the player (no prefix/suffix)"),
                file, fileConfiguration, "onKillMessage", null, false);
        this.onKillMessage = translatableText(filename, "onKillMessage", fileConfiguration.getString("onKillMessage"));

        String bossTypeString = ConfigurationEngine.setString(file, fileConfiguration, "bossType", "NORMAL", false);
        try {
            this.bossType = BossType.valueOf(bossTypeString.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            Logger.warn("Boss type for boss " + filename + " is not a valid boss type!");
        }

        classLoot = processBoolean("classLoot", bossType != BossType.REINFORCEMENT, false, false);
        classLootDifficulty = processString("classLootDifficulty", "AUTO", "AUTO", false).toUpperCase(Locale.ROOT);
        classLootRank = processString("classLootRank", "AUTO", "AUTO", false).toUpperCase(Locale.ROOT);
        if (!Set.of("AUTO", "NORMAL", "HARD", "MYTHIC").contains(classLootDifficulty)) {
            Logger.warn("Invalid classLootDifficulty in " + filename + "; using AUTO.");
            classLootDifficulty = "AUTO";
        }
        if (!Set.of("AUTO", "TRASH", "MINIBOSS", "BOSS").contains(classLootRank)) {
            Logger.warn("Invalid classLootRank in " + filename + "; using AUTO.");
            classLootRank = "AUTO";
        }

        this.scale = processDouble("scale", scale, 1, false);
        this.silent = processBoolean("silent", silent, false, false);
        this.ai = processBoolean("ai", ai, true, false);
        this.alwaysShowName = processBoolean("alwaysShowName", alwaysShowName, false, false);
        // Unset keeps MobCombatSettings' health multiplier rule, so the field is only read, never written.
        if (fileConfiguration.isBoolean("showBossBar")) this.showBossBar = fileConfiguration.getBoolean("showBossBar");
        else if (fileConfiguration.contains("showBossBar"))
            Logger.warn("showBossBar in " + filename + " must be true or false; using the health multiplier rule.");
        try {
            this.patrolRoute = PatrolRoute.parse(fileConfiguration);
        } catch (IllegalArgumentException exception) {
            this.patrolRoute = null;
            Logger.warn("Invalid patrol in " + filename + ": " + exception.getMessage());
        }
    }

    public boolean isCustomModelExists() {
        if (CustomModel.customModelsEnabled() && CustomModel.modelExists(customModel))
            return true;
        return false;
    }

    private HashMap<Material, Double> processDamageModifiers(String path, HashMap<Material, Double> pluginDefaults) {
        HashMap<Material, Double> hashMap = new HashMap<>();
        if (!fileConfiguration.contains(path) && damageModifiers.isEmpty())
            return pluginDefaults;

        for (String rawDamageModifier : fileConfiguration.getStringList(path)) {
            String[] parsedStrings;
            Material material = null;
            Double multiplier = null;
            if (rawDamageModifier.contains(",")) {
                parsedStrings = rawDamageModifier.split(",");
                for (String parsedDamageModifier : parsedStrings) {
                    if (parsedDamageModifier.contains("material:"))
                        try {
                            material = Material.getMaterial(parsedDamageModifier.replace("material:", ""));
                        } catch (Exception ex) {
                            Logger.warn("Boss " + getFilename() + " has invalid entry " + parsedDamageModifier + " !");
                        }
                    else if (parsedDamageModifier.contains("multiplier:"))
                        try {
                            multiplier = Double.parseDouble(parsedDamageModifier.replace("multiplier:", ""));
                        } catch (Exception ex) {
                            Logger.warn("Boss " + getFilename() + " has invalid entry " + parsedDamageModifier + " !");
                        }
                    else
                        Logger.warn("Entry " + parsedDamageModifier + " is invalid for boss file " + getFilename() + " !");
                }

            } else {
                parsedStrings = rawDamageModifier.split(":");
                for (String parsedDamageModifier : parsedStrings) {
                    if (parsedDamageModifier.contains("material="))
                        try {
                            material = Material.getMaterial(parsedDamageModifier.replace("material=", ""));
                        } catch (Exception ex) {
                            Logger.warn("Boss " + getFilename() + " has invalid entry " + parsedDamageModifier + " !");
                        }
                    else if (parsedDamageModifier.contains("multiplier="))
                        try {
                            multiplier = Double.parseDouble(parsedDamageModifier.replace("multiplier=", ""));
                        } catch (Exception ex) {
                            Logger.warn("Boss " + getFilename() + " has invalid entry " + parsedDamageModifier + " !");
                        }
                    else
                        Logger.warn("Entry " + parsedDamageModifier + " is invalid for boss file " + getFilename() + " !");
                }

            }
            if (material != null && multiplier != null)
                hashMap.put(material, multiplier);
        }
        if (!hashMap.isEmpty())
            fileConfiguration.addDefault(path, deserializeDamageModifiers(hashMap));
        return hashMap;
    }

    private List<String> deserializeDamageModifiers(HashMap<Material, Double> damageModifiers) {
        List<String> deserializedDamageModifiers = new ArrayList<>();
        damageModifiers.forEach((key, value) -> deserializedDamageModifiers.add("material=" + key.toString() + ":" + "multiplier=" + value));
        return deserializedDamageModifiers;
    }

    protected List<String> majorBossDeathString(String slainLine) {
        return new ArrayList<>(List.of(
                "&e&l---------------------------------------------",
                "&4" + slainLine,
                "&c&l    1st Damager: $damager1name &cwith $damager1damage damage!",
                "&6&l    2nd Damager: $damager2name &6with $damager2damage damage!",
                "&e&l    3rd Damager: $damager3name &ewith $damager3damage damage!",
                "&aSlayers: $players",
                "&e&l---------------------------------------------"));
    }

    public synchronized void saveFile() {
        discardQueuedRegionalSave();
        ConfigurationEngine.fileSaverSerialized(getWritableFileConfiguration().saveToString(), file);
    }

    public void setPatrolRoute(PatrolRoute route) {
        patrolRoute = route;
    }

    public boolean reloadPatrolRoute() {
        try {
            patrolRoute = PatrolRoute.parse(getWritableFileConfiguration());
            return patrolRoute != null;
        } catch (IllegalArgumentException exception) {
            patrolRoute = null;
            Logger.warn("Invalid patrol in " + filename + ": " + exception.getMessage());
            return false;
        }
    }

}
