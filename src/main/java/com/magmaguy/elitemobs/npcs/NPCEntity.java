package com.magmaguy.elitemobs.npcs;

import com.google.common.collect.ArrayListMultimap;
import com.magmaguy.elitemobs.EliteMobs;
import com.magmaguy.easyminecraftgoals.internal.StackedText;
import org.bukkit.scheduler.BukkitTask;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.NPCEntityRemoveEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.GamblingConfig;
import com.magmaguy.elitemobs.economy.GamblingEconomyHandler;
import com.magmaguy.elitemobs.config.npcs.ClassTrainerConfig;
import com.magmaguy.elitemobs.config.npcs.NPCsConfig;
import com.magmaguy.elitemobs.config.npcs.NPCsConfigFields;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.mobconstructor.PersistentMovingEntity;
import com.magmaguy.elitemobs.mobconstructor.PersistentObject;
import com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler;
import com.magmaguy.elitemobs.npcs.chatter.NPCChatBubble;
import com.magmaguy.elitemobs.npcs.scripts.NPCScriptManager;
import com.magmaguy.elitemobs.npcs.scripts.ScriptableNPC;
import com.magmaguy.elitemobs.pathfinding.patrol.PatrolService;
import com.magmaguy.elitemobs.tagger.PersistentTagger;
import com.magmaguy.magmacore.scripting.ScriptDefinition;
import com.magmaguy.magmacore.scripting.ScriptHook;
import com.magmaguy.magmacore.scripting.ScriptInstance;
import com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel;
import com.magmaguy.elitemobs.thirdparty.libsdisguises.DisguiseEntity;
import com.magmaguy.elitemobs.thirdparty.worldguard.WorldGuardSpawnEventBypasser;
import com.magmaguy.elitemobs.utils.ConfigurationLocation;
import com.magmaguy.elitemobs.utils.EventCaller;
import com.magmaguy.elitemobs.utils.NonSolidBlockTypes;
import com.magmaguy.magmacore.util.AttributeManager;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class NPCEntity implements PersistentObject, PersistentMovingEntity {

    private static final float NAMEPLATE_SCALE = 1F;
    /** FreeMinecraftModels' HatWearers.HAT_RISE_METADATA, copied so this class needs no link to that plugin. */
    private static final String HAT_RISE_METADATA = "freeminecraftmodels_hat_rise";
    private static final double NAMEPLATE_LINE_GAP = 0.06;
    private static final ArrayListMultimap<String, InstancedNPCContainer> instancedNPCEntities = ArrayListMultimap.create();
    public NPCsConfigFields npCsConfigFields;
    @Getter
    private final UUID uuid = UUID.randomUUID();
    private boolean isInstancedDuplicate = false;
    private PersistentObjectHandler persistentObjectHandler;
    private Villager villager = null;
    private Location spawnLocation;
    private boolean isTalking = false;
    private StackedText nameplate;
    private List<String> nameplateLines;
    private int nameplateLineCount;
    private static BukkitTask nameplateTask;
    private boolean isDisguised = false;
    private String locationString;
    @Getter
    private CustomModel customModel = null;
    private boolean customModelMovementSynced = false;
    private final List<ScriptInstance> scriptInstances = new ArrayList<>();
    private ScriptableNPC scriptableNPC;

    /**
     * Spawns NPC based off of the values in the NPCsConfig config file. Runs at startup and on reload.
     */
    public NPCEntity(NPCsConfigFields npCsConfigFields, String locationString) {
        this.npCsConfigFields = npCsConfigFields;
        this.locationString = locationString;
        if (!npCsConfigFields.isEnabled()) return;
        if (npCsConfigFields.isInstanced()) {
            Location location = ConfigurationLocation.serialize(locationString);
            String blueprintWorldName = locationString.split(",")[0];
            instancedNPCEntities.put(blueprintWorldName, new InstancedNPCContainer(location, this));
            return;
        }
        //this is how the wandering trader works
        if (locationString == null ||
                locationString.equalsIgnoreCase("null"))
            return;
        setSpawnLocation();
        spawn();
        persistentObjectHandler = new PersistentObjectHandler(this);
    }

    /**
     * Spawns NPCs for dungeon instancing.
     */
    public NPCEntity(NPCsConfigFields npCsConfigFields, Location location) {
        this.npCsConfigFields = npCsConfigFields;
        isInstancedDuplicate = true;
        if (!npCsConfigFields.isEnabled()) return;
        //this is how the wandering trader works
        this.spawnLocation = location;
        spawn();
        persistentObjectHandler = new PersistentObjectHandler(this);
    }

    /**
     * For the travelling merchant
     *
     * @param location
     */
    public NPCEntity(Location location) {
        this(location, "travelling_merchant.yml");
    }

    /** Transient summons retain the ordinary NPC spawn, timeout and removal owner. */
    public NPCEntity(Location location, String filename) {
        this.npCsConfigFields = NPCsConfig.getNpcEntities().get(filename);
        if (npCsConfigFields == null || !npCsConfigFields.isEnabled() || location.getWorld() == null
                || !location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return;
        Location potentialLocation = location.clone();
        potentialLocation.add(potentialLocation.getDirection().normalize()).setY(location.getY());
        if (location.getWorld().isChunkLoaded(potentialLocation.getBlockX() >> 4, potentialLocation.getBlockZ() >> 4)
                && NonSolidBlockTypes.isPassthrough(potentialLocation.getBlock().getType()))
            this.spawnLocation = potentialLocation;
        else this.spawnLocation = location.clone();
        this.spawnLocation.setDirection(this.spawnLocation.getDirection().multiply(-1));
        spawn();
    }

    public static void shutdown() {
        if (nameplateTask != null) nameplateTask.cancel();
        nameplateTask = null;
        EntityTracker.getNpcEntities().values().forEach(NPCEntity::removeNameplate);
        instancedNPCEntities.clear();
    }

    public static void initializeInstancedNPCs(String blueprintWorldName, World newWorld, int playerCount, DungeonInstance dungeonInstance) {
        List<InstancedNPCContainer> rawNPCs = instancedNPCEntities.get(blueprintWorldName);
        for (InstancedNPCContainer instancedNPCContainer : rawNPCs) {
            //Clone (like the instanced boss path) so the shared blueprint container Location is not mutated to
            //reference the live instanced world, which would pin that world's ServerLevel after the dungeon closes.
            Location newLocation = instancedNPCContainer.getLocation().clone();
            newLocation.setWorld(newWorld);
            new NPCEntity(instancedNPCContainer.getNpcEntity().getNPCsConfigFields(), newLocation);
        }
    }

    public static void initializeNPCs(NPCsConfigFields npCsConfigFields) {
        if (npCsConfigFields.getLocations() != null && !npCsConfigFields.getLocations().isEmpty()) {
            for (String locationString : npCsConfigFields.getLocations())
                new NPCEntity(npCsConfigFields, locationString);
        } else if (npCsConfigFields.getSpawnLocation() != null && !npCsConfigFields.getSpawnLocation().isEmpty()) {
            new NPCEntity(npCsConfigFields, npCsConfigFields.getSpawnLocation());
        }
    }

    public static boolean hasLoadedNPC(NPCsConfigFields npCsConfigFields, String locationString) {
        if (locationString == null) return false;
        for (NPCEntity npcEntity : EntityTracker.getNpcEntities().values()) {
            if (npcEntity.getNPCsConfigFields() != npCsConfigFields) continue;
            if (!locationString.equals(npcEntity.locationString)) continue;
            if (npcEntity.isValid()) return true;
        }
        return false;
    }

    /**
     * @return whether any reference this NPC still holds (villager, spawn location) points at the
     * given world — used to purge tracking when that world unloads
     */
    public boolean referencesWorld(World world) {
        if (world == null) return false;
        if (villager != null && world.equals(villager.getWorld())) return true;
        return spawnLocation != null && world.equals(spawnLocation.getWorld());
    }

    public void remove(RemovalReason removalReason) {
        String removedLocationString = locationString;
        NPCEntityRemoveEvent npcEntityRemoveEvent = new NPCEntityRemoveEvent(villager, this, removalReason);
        if (villager != null)
            new EventCaller(npcEntityRemoveEvent);
        runScripts(ScriptableNPC.ON_REMOVE, npcEntityRemoveEvent, null);
        shutdownScriptInstances();
        removeNameplate();
        if (villager != null) {
            //Release the LibsDisguises registry entry before discarding the entity, or
            //it keeps a hard reference that can pin an unloaded world in memory.
            if (org.bukkit.Bukkit.getPluginManager().isPluginEnabled("LibsDisguises"))
                DisguiseEntity.undisguise(villager);
            villager.remove();
            this.villager = null;
        }
        EntityTracker.getNpcEntities().remove(uuid);

        if (removalReason.equals(RemovalReason.WORLD_UNLOAD) && isInstancedDuplicate) {
            persistentObjectHandler.remove();
            return;
        }

        if (removalReason.equals(RemovalReason.REMOVE_COMMAND)) {
            if (removedLocationString == null) {
                // A dungeon copy or a summoned NPC. The file also describes every later one, so it stays as it is.
                spawnLocation = null;
            } else if (npCsConfigFields.getLocations() != null && !npCsConfigFields.getLocations().isEmpty()) {
                npCsConfigFields.removeNPC(removedLocationString);
                locationString = null;
                spawnLocation = null;
            } else {
                npCsConfigFields.setEnabled(false);
                spawnLocation = null;
            }
            removeLoadedDuplicates(removedLocationString);
            if (persistentObjectHandler != null)
                persistentObjectHandler.remove();
        } else if (persistentObjectHandler != null)
            if (!removalReason.equals(RemovalReason.SHUTDOWN))
                persistentObjectHandler.updatePersistentLocation(getPersistentLocation());
            else
                persistentObjectHandler.remove();
    }

    private void removeLoadedDuplicates(String removedLocationString) {
        if (removedLocationString == null) return;
        for (NPCEntity npcEntity : new ArrayList<>(EntityTracker.getNpcEntities().values())) {
            if (npcEntity == this) continue;
            if (npcEntity.getNPCsConfigFields() != npCsConfigFields) continue;
            if (!removedLocationString.equals(npcEntity.locationString)) continue;
            npcEntity.removeDuplicateInstance();
        }
    }

    private void removeDuplicateInstance() {
        NPCEntityRemoveEvent npcEntityRemoveEvent = new NPCEntityRemoveEvent(villager, this, RemovalReason.REMOVE_COMMAND);
        if (villager != null)
            new EventCaller(npcEntityRemoveEvent);
        runScripts(ScriptableNPC.ON_REMOVE, npcEntityRemoveEvent, null);
        shutdownScriptInstances();
        removeNameplate();
        if (villager != null) {
            villager.remove();
            villager = null;
        }
        EntityTracker.getNpcEntities().remove(uuid);
        if (persistentObjectHandler != null) {
            persistentObjectHandler.remove();
            persistentObjectHandler = null;
        }
        locationString = null;
        spawnLocation = null;
    }

    private void spawn() {
        // Chunk load can precede entity ticking. The patrol must own retries even if no body exists yet.
        PatrolService.registerPendingNpc(this);
        Location effectiveSpawnLocation = PatrolService.materializationLocation(this).orElse(spawnLocation);
        if (effectiveSpawnLocation == null ||
                effectiveSpawnLocation.getWorld() == null ||
                !PatrolService.canMaterialize(this, effectiveSpawnLocation)) return;
        if (villager != null && villager.isValid()) return;
        if (npCsConfigFields.getInteractionType().equals(NPCInteractions.NPCInteractionType.SCROLL_APPLIER) &&
                !ItemSettingsConfig.isUseEliteItemScrolls()) return;
        if (EliteMobs.worldGuardIsEnabled)
            WorldGuardSpawnEventBypasser.forceSpawn();
        String displayName = ChatColorConverter.convert(npCsConfigFields.getName());
        boolean disguiseQueued = queueDisguise(displayName);
        villager = effectiveSpawnLocation.getWorld().spawn(effectiveSpawnLocation, Villager.class, villagerInstance -> {
            // CreatureSpawnEvent runs before world.spawn returns and before tracker publication.
            PersistentTagger.tagNPC(villagerInstance, uuid);
            villagerInstance.setAI(false);
            // Patrols enable AI for navigation; NPC bodies must still never push or be pushed by players.
            villagerInstance.setCollidable(false);
            villagerInstance.setPersistent(false);
            villagerInstance.setRemoveWhenFarAway(false);
            villagerInstance.setCustomName(displayName);
            villagerInstance.setCustomNameVisible(true);
            villagerInstance.setProfession(npCsConfigFields.getProfession());
            AttributeManager.setAttribute(villagerInstance, "generic_scale", npCsConfigFields.getScale());
        });
        // Apply custom model or disguise after spawn completes (not inside consumer)
        if (CustomModel.customModelsEnabled() &&
                getNPCsConfigFields().getCustomModel() != null &&
                !getNPCsConfigFields().getCustomModel().isEmpty() &&
                CustomModel.modelExists(getNPCsConfigFields().getCustomModel()))
            setCustomModel(villager);
        else if (disguiseQueued) {
            DisguiseEntity.setDisguiseNameVisibility(true, villager, displayName);
            isDisguised = true;
            // On Spigot LibsDisguises consumes the queued disguise at the spawn event without starting it (seen on
            // Spigot 26.3 with LibsDisguises 26.9.26), so the NPC stayed a villager; disguise it directly instead.
            LivingEntity queuedBody = villager;
            Bukkit.getScheduler().runTaskLater(MetadataHandler.PLUGIN, () -> {
                if (villager != queuedBody || !queuedBody.isValid()
                        || !Bukkit.getPluginManager().isPluginEnabled("LibsDisguises")
                        || DisguiseEntity.isDisguised(queuedBody)) return;
                setDisguise(queuedBody);
            }, 2L);
        } else
            setDisguise(villager);
        EntityTracker.registerNPCEntity(this);
        if (villager == null || !villager.isValid()) return;
        initializeScripts();
        runScripts(ScriptHook.ON_SPAWN, null, null);
        initializeNameplate();
        setTimeout();
    }

    private void initializeScripts() {
        shutdownScriptInstances();
        if (npCsConfigFields.getScripts() == null || npCsConfigFields.getScripts().isEmpty()) return;
        List<ScriptDefinition> definitions = new ArrayList<>();
        for (String scriptFileName : npCsConfigFields.getScripts()) {
            if (scriptFileName == null || scriptFileName.isBlank()) continue;
            String fileName = scriptFileName.toLowerCase(java.util.Locale.ROOT).endsWith(".lua")
                    ? scriptFileName : scriptFileName + ".lua";
            ScriptDefinition definition = NPCScriptManager.getDefinition(fileName);
            if (definition == null) {
                Logger.warn("NPC " + npCsConfigFields.getFilename() + " references missing NPC Lua script " + scriptFileName + ".");
                continue;
            }
            definitions.add(definition);
        }
        definitions.sort(Comparator.comparingInt(ScriptDefinition::getPriority));
        scriptableNPC = new ScriptableNPC(this);
        for (ScriptDefinition definition : definitions) {
            try {
                ScriptInstance scriptInstance = new ScriptInstance(definition, scriptableNPC);
                // Without this a script whose only hook is on_game_tick never starts ticking.
                scriptInstance.start();
                scriptInstances.add(scriptInstance);
            } catch (Exception exception) {
                Logger.warn("Failed to initialize NPC Lua script " + definition.getFileName() + " for NPC " + npCsConfigFields.getFilename() + ".");
                exception.printStackTrace();
            }
        }
    }

    private void shutdownScriptInstances() {
        for (ScriptInstance scriptInstance : new ArrayList<>(scriptInstances)) {
            scriptInstance.shutdown();
        }
        scriptInstances.clear();
        scriptableNPC = null;
    }

    public void runScripts(ScriptHook hook, Event event, LivingEntity actor) {
        for (ScriptInstance scriptInstance : new ArrayList<>(scriptInstances)) {
            if (scriptInstance.isClosed()) {
                scriptInstances.remove(scriptInstance);
                continue;
            }
            scriptInstance.handleEvent(hook, event, null, actor);
        }
    }

    private void setDisguise(LivingEntity livingEntity) {
        if (npCsConfigFields.getDisguise() == null) return;
        if (!Bukkit.getPluginManager().isPluginEnabled("LibsDisguises")) return;
        try {
            DisguiseEntity.disguise(npCsConfigFields.getDisguise(), livingEntity, npCsConfigFields.getCustomDisguiseData(), npCsConfigFields.getFilename());
            DisguiseEntity.setDisguiseNameVisibility(true, livingEntity, ChatColorConverter.convert(npCsConfigFields.getName()));
            livingEntity.setCustomNameVisible(true);
            isDisguised = true;
        } catch (Exception ex) {
            Logger.warn("Failed to load LibsDisguises disguise correctly!");
            ex.printStackTrace();
        }
    }

    private boolean queueDisguise(String displayName) {
        if (npCsConfigFields.getDisguise() == null) return false;
        if (CustomModel.customModelsEnabled() &&
                getNPCsConfigFields().getCustomModel() != null &&
                !getNPCsConfigFields().getCustomModel().isEmpty() &&
                CustomModel.modelExists(getNPCsConfigFields().getCustomModel()))
            return false;
        if (!Bukkit.getPluginManager().isPluginEnabled("LibsDisguises")) return false;
        if (npCsConfigFields instanceof ClassTrainerConfig trainer)
            DisguiseEntity.migrateTrainerSkin(trainer);
        return DisguiseEntity.disguiseNext(
                npCsConfigFields.getDisguise(),
                displayName,
                true,
                npCsConfigFields.getCustomDisguiseData(),
                npCsConfigFields.getFilename());
    }

    private void setCustomModel(LivingEntity livingEntity) {
        customModel = CustomModel.generateCustomModel(livingEntity, getNPCsConfigFields().getCustomModel(), ChatColorConverter.convert(getNPCsConfigFields().getName()),
                (player, modeledEntity) -> NPCInteractions.handleNPCInteraction(player, this),
                (player, modeledEntity) -> NPCInteractions.handleNPCInteraction(player, this));
        customModelMovementSynced = getNPCsConfigFields().isSyncMovement() || getNPCsConfigFields().getPatrolRoute() != null;
        if (customModel != null)
            customModel.setSyncMovement(customModelMovementSynced);
    }

    /**
     * Whether this NPC wears a FreeMinecraftModels model that ignores the villager's movement. Java clients keep
     * such a model at its spawn facing, but Bedrock clients draw the villager's own yaw, so turning the villager
     * would turn the model for Bedrock players only. ModelEngine does not implement unsynced movement.
     */
    public boolean hasFrozenCustomModel() {
        return customModel != null && !customModelMovementSynced
                && CustomModel.getModelPlugin() == CustomModel.ModelPlugin.FREE_MINECRAFT_MODELS;
    }

    /**
     * Re-spawns the FMM display entity attached to this NPC. Called after FMM
     * reloads — its onDisable tears down every {@code DynamicEntity}, so our
     * cached {@code customModel} now references a destroyed display entity and
     * the NPC is invisible to viewers. The underlying Villager survives the
     * FMM reload, so re-creating the display on top of it brings the visual
     * back without disturbing AI / pathing / metadata.
     */
    public void refreshCustomModel() {
        if (villager == null || !villager.isValid()) return;
        if (!CustomModel.customModelsEnabled()) return;
        if (getNPCsConfigFields().getCustomModel() == null
                || getNPCsConfigFields().getCustomModel().isEmpty()) return;
        if (!CustomModel.modelExists(getNPCsConfigFields().getCustomModel())) return;
        // Drop the stale ref — the underlying display entity is already gone
        // and calling .remove() on it would just walk FMM's now-empty registry.
        customModel = null;
        setCustomModel(villager);
        initializeNameplate();
    }

    public Villager getVillager() {
        return villager;
    }

    public boolean isValid() {
        if (villager == null) return false;
        return villager.isValid();
    }

    public NPCsConfigFields getNPCsConfigFields() {
        return npCsConfigFields;
    }

    public String getLocationString() {
        return locationString;
    }

    public void rebindPatrolConfig(NPCsConfigFields fields) {
        java.util.Objects.requireNonNull(fields, "fields");
        if (fields.getPatrolRoute() != null) enablePatrolMovementSync();
        this.npCsConfigFields = fields;
    }

    public void enablePatrolMovementSync() {
        customModelMovementSynced = true;
        if (customModel != null) customModel.setSyncMovement(true);
    }

    public Location getSpawnLocation() {
        return spawnLocation;
    }

    public boolean setSpawnLocation() {
        Location location = ConfigurationLocation.serialize(locationString);
        if (location == null) return false;
        this.spawnLocation = location;
        return true;
    }

    public boolean getIsTalking() {
        return this.isTalking;
    }

    @Override
    public void chunkLoad() {
        spawn();
    }

    //This is not actually used because EntityTracker is the one managing the entity, not PersistentObjectTracker
    @Override
    public void chunkUnload() {
        remove(RemovalReason.CHUNK_UNLOAD);
    }

    @Override
    public void worldLoad(World world) {
        setSpawnLocation();
        if (PatrolService.hasConfiguredPatrol(this)) spawn();
    }

    @Override
    public void worldUnload() {
        spawnLocation.setWorld(null);
        remove(RemovalReason.WORLD_UNLOAD);
    }

    @Override
    public Location getPersistentLocation() {
        return PatrolService.materializationLocation(this).orElse(getSpawnLocation());
    }

    /** Re-keys the persistent handler without changing the authored route origin. */
    public void updatePatrolPersistentLocation(Location location) {
        if (location == null || persistentObjectHandler == null) return;
        persistentObjectHandler.updatePersistentLocation(location.clone());
    }

    /** Keeps role entities attached to the moving villager without driving the villager by teleport. */
    public void syncPatrolVisuals() {
        if (villager == null || !villager.isValid()) return;
        updateNameplateLocation();
    }

    @Override
    public String getWorldName() {
        if (getSpawnLocation() != null && getSpawnLocation().getWorld() != null)
            return getSpawnLocation().getWorld().getName();
        String world = null;
        if (locationString != null && !locationString.isEmpty())
            world = locationString.split(",")[0];
        return world;
    }

    private void initializeNameplate() {
        removeNameplate();
        refreshNameplate();
    }

    private boolean isGamblingDenOwner() {
        return "gambling_den_owner.yml".equals(npCsConfigFields.getFilename());
    }

    /** Changes rows in the existing role/name stack, including the model provider's stack. */
    private void refreshNameplate() {
        List<String> lines = new ArrayList<>();
        if (isGamblingDenOwner() && GamblingConfig.isGamblingEnabled())
            lines.add(ChatColorConverter.convert(GamblingConfig.getHouseEarningsLabel()
                    + GamblingEconomyHandler.getFormattedHouseEarnings()));
        String role = ChatColorConverter.convert(npCsConfigFields.getRole());
        String name = ChatColorConverter.convert(npCsConfigFields.getName());
        if (!role.isBlank()) lines.add(role);
        if (!name.isBlank()) lines.add(name);
        if (lines.equals(nameplateLines)) return;
        nameplateLineCount = lines.stream().mapToInt(line -> line.split("\\R", -1).length).sum();
        if (customModel != null && customModel.setNpcNameLines(lines, NAMEPLATE_SCALE, NAMEPLATE_LINE_GAP)) {
            villager.setCustomNameVisible(false);
            villager.setCustomName(null);
            nameplateLines = List.copyOf(lines);
            return;
        }
        List<String> completeLines = List.copyOf(lines);
        // ModelEngine keeps its own name. EliteMobs renders the role and any earnings row.
        if (customModel != null) {
            if (!name.isBlank()) lines.remove(lines.size() - 1);
        } else {
            villager.setCustomNameVisible(false);
            villager.setCustomName(null);
            if (isDisguised) DisguiseEntity.setDisguiseNameVisibility(false, villager, name);
        }
        if (nameplate == null) {
            nameplate = new StackedText();
            nameplate.setScale(NAMEPLATE_SCALE);
            nameplate.setLineGap(NAMEPLATE_LINE_GAP);
        }
        nameplate.setLines(lines);
        nameplateLines = completeLines;
        updateNameplateLocation();
    }

    private void updateNameplateLocation() {
        if (nameplate == null || villager == null || !villager.isValid()) return;
        nameplate.move(getNameplateLocation());
    }

    private Location getNameplateLocation() {
        if (customModel != null) return villager.getLocation().add(0, 2.3, 0);
        double height = isDisguised
                ? DisguiseEntity.getDisguiseHeight(villager, npCsConfigFields.getScale())
                : villager.getHeight();
        return villager.getLocation().add(0, height + 0.08 + hatRise(), 0);
    }

    /**
     * How far a hat on the body stands above its head, in blocks; 0 without one. FreeMinecraftModels puts its
     * Christmas hat in the head slot of villagers and says so on the entity ({@link #HAT_RISE_METADATA}, the rise at
     * scale 1). The name is the nameplate's bottom row, so without the lift the hat covers it (Frost, 2026-12-02).
     * Read on every nameplate update: the hat comes and goes with the season, the config and a reload.
     */
    private double hatRise() {
        for (MetadataValue value : villager.getMetadata(HAT_RISE_METADATA)) {
            double rise = value.asDouble();
            if (Double.isFinite(rise) && rise > 0) return Math.min(rise, 2) * npCsConfigFields.getScale();
        }
        return 0;
    }

    /** Anchor the marker to the same nameplate geometry rather than another body-height estimate. */
    public Location getQuestIndicatorLocation() {
        // StackedText rows occupy 0.225 blocks at native scale; the bottom row is the anchor.
        double stackHeight = (nameplateLineCount * 0.225
                + Math.max(0, nameplateLineCount - 1) * NAMEPLATE_LINE_GAP)
                * NAMEPLATE_SCALE;
        return getNameplateLocation().add(0, stackHeight - 0.08, 0);
    }

    private void removeNameplate() {
        if (nameplate != null) nameplate.remove();
        nameplate = null;
        nameplateLines = null;
    }

    /** One task owns ordinary NPC nameplate viewers. FMM owns modeled NPC nameplates. */
    public static void startNameplates() {
        if (nameplateTask != null) return;
        nameplateTask = new BukkitRunnable() {
            private int refreshCounter;

            @Override
            public void run() {
                boolean refreshEarnings = ++refreshCounter >= 10;
                if (refreshEarnings) refreshCounter = 0;
                var players = List.copyOf(Bukkit.getOnlinePlayers());
                for (NPCEntity npc : EntityTracker.getNpcEntities().values()) {
                    if (!npc.isValid()) continue;
                    if (refreshEarnings && npc.isGamblingDenOwner()) npc.refreshNameplate();
                    if (npc.nameplate == null) continue;
                    npc.updateNameplateLocation();
                    Location location = npc.villager.getLocation();
                    npc.nameplate.syncViewers(players.stream()
                            .filter(player -> player.getWorld().equals(location.getWorld())
                                    && player.getLocation().distanceSquared(location) <= 64 * 64
                                    && player.canSee(npc.villager)).toList());
                }
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 1L, 2L);
    }

    /**
     * Starts a cooldown for the talking state. Useful to avoid overlapping speech.
     */
    public void startTalkingCooldown() {
        this.isTalking = true;
        new BukkitRunnable() {
            @Override
            public void run() {
                isTalking = false;
            }
        }.runTaskLater(MetadataHandler.PLUGIN, 20 * 3L);
    }

    public void setTimeout() {
        if (npCsConfigFields.getTimeout() <= 0) return;
        new BukkitRunnable() {
            @Override
            public void run() {
                remove(RemovalReason.NPC_TIMEOUT);
            }
        }.runTaskLater(MetadataHandler.PLUGIN, (long) (npCsConfigFields.getTimeout() * 20 * 60));
    }

    /**
     * Sends a greeting to a player from the list of greetings the NPCEntity has
     *
     * @param player Player to send the greeting to
     */
    public void sayGreeting(Player player) {
        new NPCChatBubble(selectString(npCsConfigFields.getGreetings()), this, player);
    }

    /**
     * Sends a dialog message to a player from the list of dialog messages the NPCEntity has
     *
     * @param player Player to send the dialog to
     */
    public void sayDialog(Player player) {
        new NPCChatBubble(selectString(npCsConfigFields.getDialog()), this, player);
    }

    /**
     * Sends a farewell message to a player from the list of farewell messages the NPCEntity has
     *
     * @param player
     */
    public void sayFarewell(Player player) {
        new NPCChatBubble(selectString(npCsConfigFields.getFarewell()), this, player);
    }

    /**
     * Selects a string from a list of strings
     *
     * @param strings List of string to select from
     * @return Selected String
     */
    private String selectString(List<String> strings) {
        if (strings != null && !strings.isEmpty())
            return strings.get(ThreadLocalRandom.current().nextInt(strings.size()));
        return null;
    }

    private class InstancedNPCContainer {
        @Getter
        private final Location location;
        @Getter
        private final NPCEntity npcEntity;

        public InstancedNPCContainer(Location location, NPCEntity npcEntity) {
            this.location = location;
            this.npcEntity = npcEntity;
        }
    }

}
