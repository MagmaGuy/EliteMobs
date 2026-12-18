package com.magmaguy.elitemobs.quests;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.PlayerDataLoadedEvent;
import com.magmaguy.elitemobs.api.QuestAcceptEvent;
import com.magmaguy.elitemobs.api.QuestRewardEvent;
import com.magmaguy.elitemobs.api.QuestProgressionEvent;
import com.magmaguy.elitemobs.config.QuestsConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.config.npcs.NPCsConfig;
import com.magmaguy.elitemobs.config.npcs.NPCsConfigFields;
import com.magmaguy.elitemobs.dungeons.EMPackage;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.RegionalBossEntity;
import com.magmaguy.elitemobs.parties.PartyManager;
import com.magmaguy.elitemobs.parties.PartySidebar;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestStatusCodec;
import com.magmaguy.elitemobs.quests.objectives.*;
import com.magmaguy.elitemobs.treasurechest.TreasureChest;
import com.magmaguy.elitemobs.utils.BossBarOrderManager;
import com.magmaguy.elitemobs.utils.ConfigurationLocation;
import com.magmaguy.elitemobs.utils.SimpleScoreboard;
import com.magmaguy.elitemobs.wormhole.WormholeNavigation;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.SpigotMessage;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public class QuestTracking {

    private static final double VERTICAL_ENTER_RADIUS = 4;
    private static final double VERTICAL_EXIT_RADIUS = 6;
    private static final double VERTICAL_ENTER_HEIGHT = 5;
    private static final double VERTICAL_EXIT_HEIGHT = 3;
    // Destinations backed by a loaded entity are re-read this often, so walking NPCs and moving bosses stay current.
    private static final long LIVE_REFRESH_TICKS = 10L;
    // The full lookup reruns quickly while nothing is loaded, to notice a target loading in, and rarely otherwise.
    // Spawns, deaths, unloads, world changes and quest progress also refresh it at once.
    private static final long FULL_REFRESH_TICKS_WITHOUT_LIVE_TARGETS = 20L * 10L;
    private static final long FULL_REFRESH_TICKS_WITH_LIVE_TARGETS = 20L * 30L;
    // Far targets this much higher or lower, and this steep relative to their horizontal distance, get a height arrow
    // beside their compass symbol. Smaller exit values keep the arrow steady while the player bobs around the edge.
    private static final double FAR_HEIGHT_ENTER = 10;
    private static final double FAR_HEIGHT_EXIT = 7;
    private static final double FAR_STEEPNESS_ENTER = 1D / 3D;
    private static final double FAR_STEEPNESS_EXIT = 1D / 4D;

    // PlaceholderAPI reads the tracked quest from scoreboard and chat threads.
    @Getter
    private static final ConcurrentHashMap<UUID, QuestTracking> playerTrackingQuests = new ConcurrentHashMap<>();
    private final Player player;
    @Getter
    private final Quest quest;
    private final List<Location> turnInNPCs = new ArrayList<>();
    private List<ObjectiveDestinations> objectiveDestinations = new ArrayList<>();
    private BukkitTask locationRefresher;
    private BukkitTask compassTask;
    private BossBar compassBar;
    private boolean questIsDone = false;
    private boolean stopped = false;
    private boolean wasWaiting;
    private boolean refreshQueued;
    private Set<VerticalDestination> previousVerticalDestinations = new HashSet<>();
    private Set<VerticalDestination> verticalDestinations = new HashSet<>();
    private boolean targetsAbove;
    private boolean targetsBelow;
    // Destination Location instances that follow a loaded entity, updated in place between full lookups.
    private Map<Location, Supplier<Location>> liveTargets = new IdentityHashMap<>();
    // Only set during a full lookup: live positions found so far, and those that reached a destination list.
    private Map<Location, Supplier<Location>> liveCandidates;
    private Map<Location, Supplier<Location>> collectingLiveTargets;
    private long ticksSinceFullRefresh = FULL_REFRESH_TICKS_WITH_LIVE_TARGETS;
    // Only set during a full lookup: the instanced dungeons each destination list leads into, by list instance, for
    // targets that exist only inside dungeon copies; and blueprint world names already matched to their dungeon.
    private Map<List<Location>, Set<String>> collectingDungeons;
    private Map<String, Optional<String>> dungeonsByWorldName;
    private final Set<String> turnInDungeons = new LinkedHashSet<>();
    // Portals to aim at when no destination is in the player's world, worked out once per full lookup.
    private List<Location> navigationEntries = List.of();
    private String unreachableDungeonName;
    private Set<VerticalDestination> previousFarHeightCues = new HashSet<>();
    private Set<VerticalDestination> farHeightCues = new HashSet<>();

    private void queueLocationRefresh() {
        if (stopped || refreshQueued) return;
        refreshQueued = true;
        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            refreshQueued = false;
            if (!stopped && player.isOnline()) updateLocations(quest);
        });
    }

    public QuestTracking(Player player, Quest quest) {
        this.player = player;
        this.quest = quest;
        startLocationGetter();
        startCompass();
        playerTrackingQuests.put(player.getUniqueId(), this);
        quest.getQuestObjectives().displayLazyObjectivesScoreboard(player);
        // Every tracker starts here (accept, manual track, auto-next, restore), so this is where the choice is saved.
        // stop() never writes: quit, shutdown, reload, completion and abandon all pass through it (EliteMobs#255).
        PlayerData.setTrackedQuestRecord(player.getUniqueId(), quest.getQuestID().toString());
    }

    public static boolean isTracking(Player player) {
        return playerTrackingQuests.containsKey(player.getUniqueId());
    }

    public static void shutdown() {
        new HashMap<>(playerTrackingQuests).values().forEach(QuestTracking::stop);
    }

    public static void toggleTracking(Player player, String questID) {
        Quest quest = PlayerData.getQuest(player.getUniqueId(), questID);
        if (quest == null) {
            player.sendMessage(QuestsConfig.getQuestTrackingInvalidMessage());
            return;
        }
        toggleTracking(player, quest);
    }

    /** Asking for the tracked quest again stops tracking it; asking for another quest switches to that one. */
    public static void toggleTracking(Player player, Quest quest) {
        QuestTracking current = playerTrackingQuests.get(player.getUniqueId());
        if (current != null && (quest == null || current.getQuest().getQuestID().equals(quest.getQuestID()))) {
            current.stop();
            PlayerData.setTrackedQuestRecord(player.getUniqueId(), QuestStatusCodec.UNTRACKED);
            return;
        }
        startTracking(player, quest);
    }

    /**
     * Tracks {@code quest}, replacing whatever the player tracked before. A quest that cannot be tracked leaves the
     * current tracker as it is. Returns whether the player now tracks {@code quest}.
     */
    public static boolean startTracking(Player player, Quest quest) {
        if (quest == null) {
            player.sendMessage(QuestsConfig.getQuestTrackingInvalidMessage());
            return false;
        }
        //Only custom quests carry a trackable flag; dynamic quests are always trackable
        if (quest instanceof CustomQuest customQuest && !customQuest.getCustomQuestsConfigFields().isTrackable())
            return false;
        QuestTracking current = playerTrackingQuests.get(player.getUniqueId());
        if (current != null) {
            if (current.getQuest().getQuestID().equals(quest.getQuestID())) return true;
            current.stop();
        }
        new QuestTracking(player, quest);
        return true;
    }

    /**
     * The quest to track again when a player's data loads (EliteMobs#255): the recorded quest while it is still an
     * accepted, unfinished, trackable quest of theirs; nothing after they untracked or once the recorded quest is gone;
     * with no record, the most recently accepted eligible quest when quests are tracked on accept.
     */
    static Quest questToRestore(String record, List<Quest> quests, boolean autoTrackOnAccept) {
        if (quests == null || quests.isEmpty()) return null;
        if (record == null) {
            if (!autoTrackOnAccept) return null;
            for (int i = quests.size() - 1; i >= 0; i--)
                if (restorable(quests.get(i))) return quests.get(i);
            return null;
        }
        if (record.equals(QuestStatusCodec.UNTRACKED)) return null;
        for (Quest quest : quests)
            if (quest != null && quest.getQuestID().toString().equals(record))
                return restorable(quest) ? quest : null;
        return null;
    }

    private static boolean restorable(Quest quest) {
        if (quest == null || !quest.isAccepted() || quest.getQuestObjectives() == null
                || quest.getQuestObjectives().isTurnedIn()) return false;
        //Only custom quests carry a trackable flag; dynamic quests are always trackable
        return !(quest instanceof CustomQuest customQuest) || customQuest.getCustomQuestsConfigFields().isTrackable();
    }

    /** Whether the player's tracker is on this quest. */
    public static boolean isTracking(Player player, Quest quest) {
        QuestTracking current = playerTrackingQuests.get(player.getUniqueId());
        return current != null && quest != null && current.getQuest().getQuestID().equals(quest.getQuestID());
    }

    public void refreshScoreboard() {
        quest.getQuestObjectives().displayLazyObjectivesScoreboard(player);
    }

    private void startLocationGetter() {
        locationRefresher = new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    stop();
                    return;
                }
                // Dying keeps the quest tracked; destinations resume after the respawn.
                if (player.isDead()) return;
                ticksSinceFullRefresh += LIVE_REFRESH_TICKS;
                long fullRefreshTicks = liveTargets.isEmpty()
                        ? FULL_REFRESH_TICKS_WITHOUT_LIVE_TARGETS
                        : FULL_REFRESH_TICKS_WITH_LIVE_TARGETS;
                if (ticksSinceFullRefresh >= fullRefreshTicks) updateLocations(quest);
                else refreshLiveTargets();
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 0L, LIVE_REFRESH_TICKS);
    }

    private void refreshLiveTargets() {
        for (Map.Entry<Location, Supplier<Location>> target : liveTargets.entrySet()) {
            Location current = target.getValue().get();
            if (current == null || current.getWorld() == null) {
                // The entity died or unloaded; a full lookup falls back to its saved or authored location.
                queueLocationRefresh();
                return;
            }
            Location destination = target.getKey();
            destination.setWorld(current.getWorld());
            destination.setX(current.getX());
            destination.setY(current.getY());
            destination.setZ(current.getZ());
        }
    }

    // Registers a position read from a loaded entity; it becomes a live target if it reaches a destination list.
    private Location live(Location location, Supplier<Location> source) {
        if (location != null && liveCandidates != null) liveCandidates.put(location, source);
        return location;
    }

    public void updateLocations(Quest quest) {
        ticksSinceFullRefresh = 0;
        liveCandidates = new IdentityHashMap<>();
        collectingLiveTargets = new IdentityHashMap<>();
        collectingDungeons = new IdentityHashMap<>();
        dungeonsByWorldName = new HashMap<>();
        try {
            resolveDestinations(quest);
            resolveNavigation();
        } finally {
            liveTargets = collectingLiveTargets;
            liveCandidates = null;
            collectingLiveTargets = null;
            collectingDungeons = null;
            dungeonsByWorldName = null;
        }
    }

    // Picks the portals the compass points at when nothing is in the player's world: for each destination in another
    // world the wormhole landing closest to it, and for each dungeon objective the nearest portal that starts it.
    private void resolveNavigation() {
        List<Location> entries = new ArrayList<>();
        Set<String> dungeons = new LinkedHashSet<>();
        Location from = player.getLocation();
        if (questIsDone) {
            for (Location destination : turnInNPCs) addDirectEntry(entries, from, destination);
            dungeons.addAll(turnInDungeons);
        } else {
            for (ObjectiveDestinations objective : objectiveDestinations) {
                for (Location destination : objective.getDestinations()) addDirectEntry(entries, from, destination);
                dungeons.addAll(objective.getDungeons());
            }
        }
        String unreachable = null;
        for (String dungeon : dungeons) {
            Location launcher = WormholeNavigation.findInstanceLauncher(from, dungeon);
            if (launcher != null) addDistinctEntry(entries, launcher);
            else if (unreachable == null) unreachable = dungeon;
        }
        navigationEntries = entries;
        unreachableDungeonName = unreachable == null ? null : dungeonDisplayName(unreachable);
    }

    private void addDirectEntry(List<Location> entries, Location from, Location destination) {
        if (destination == null || destination.getWorld() == null || destination.getWorld().equals(from.getWorld()))
            return;
        addDistinctEntry(entries, WormholeNavigation.findDirectWormholeEntry(from, destination));
    }

    private void addDistinctEntry(List<Location> entries, Location entry) {
        if (entry == null) return;
        for (Location existing : entries)
            if (isSameBlockLocation(existing, entry)) return;
        entries.add(entry);
    }

    private static String dungeonDisplayName(String packageFilename) {
        EMPackage emPackage = EMPackage.getEmPackages().get(packageFilename);
        String name = emPackage == null || emPackage.getContentPackagesConfigFields() == null
                ? null : emPackage.getContentPackagesConfigFields().getName();
        return name == null ? packageFilename : ChatColorConverter.convert(name);
    }

    // The dungeons a destination list leads into; only meaningful during a full lookup.
    private Set<String> dungeonsFor(List<Location> locations) {
        if (collectingDungeons == null) return new LinkedHashSet<>();
        return collectingDungeons.computeIfAbsent(locations, ignored -> new LinkedHashSet<>());
    }

    private String dungeonForWorldName(String worldName) {
        if (worldName == null) return null;
        if (dungeonsByWorldName == null) return WormholeNavigation.instancedPackageForWorldName(worldName);
        return dungeonsByWorldName.computeIfAbsent(worldName,
                name -> Optional.ofNullable(WormholeNavigation.instancedPackageForWorldName(name))).orElse(null);
    }

    private void resolveDestinations(Quest quest) {
        List<ObjectiveDestinations> destinations = new ArrayList<>();
        DestinationLookup lookup = new DestinationLookup();
        if (!quest.getQuestObjectives().isOver()) {
            questIsDone = false;
            turnInNPCs.clear();
            turnInDungeons.clear();
            for (Objective objective : quest.getQuestObjectives().getObjectives())
                if (objective != null && !objective.isObjectiveCompleted())
                    if (objective instanceof CustomKillObjective)
                        destinations.addAll(getKillLocations((CustomKillObjective) objective, lookup));
                    else if (objective instanceof DialogObjective)
                        destinations.addAll(getDialogLocations((DialogObjective) objective));
                    else if (objective instanceof ClassUnlockObjective unlock && unlock.getNpcFilename() != null)
                        destinations.add(new ObjectiveDestinations(unlock, getNPCLocations(unlock.getNpcFilename())));
                    else if (objective instanceof CustomFetchObjective)
                        destinations.addAll(getFetchLocations((CustomFetchObjective) objective, lookup));
            objectiveDestinations = destinations;
        } else {
            questIsDone = true;
            getTurnInNPC();
        }
    }

    private List<ObjectiveDestinations> getKillLocations(CustomKillObjective customKillObjective, DestinationLookup lookup) {
        List<ObjectiveDestinations> destinations = new ArrayList<>();
        List<Location> locations = getCustomBossLocations(customKillObjective.getCustomBossFilename(), lookup);
        destinations.add(new ObjectiveDestinations(customKillObjective, locations));
        return destinations;
    }

    private List<ObjectiveDestinations> getDialogLocations(DialogObjective dialogObjective) {
        List<ObjectiveDestinations> destinations = new ArrayList<>();
        destinations.add(new ObjectiveDestinations(dialogObjective, getNPCLocations(dialogObjective.getNpcFilename())));
        return destinations;
    }

    private List<ObjectiveDestinations> getFetchLocations(CustomFetchObjective objective, DestinationLookup lookup) {
        List<Location> locations = new ArrayList<>();
        for (String filename : CustomBossesConfig.bossesDropping(objective.getKey())) {
            List<Location> bossLocations = getCustomBossLocations(filename, lookup);
            bossLocations.forEach(location -> addLocation(locations, location));
            dungeonsFor(locations).addAll(dungeonsFor(bossLocations));
            if (!bossLocations.isEmpty() || !dungeonsFor(bossLocations).isEmpty()) continue;
            // The item drops from a later phase file, which has no spawn points or loaded copies under its own
            // name: the boss is where its phase 1 file says it is.
            for (String owner : CustomBossesConfig.phaseOwners(filename)) {
                List<Location> ownerLocations = getCustomBossLocations(owner, lookup);
                ownerLocations.forEach(location -> addLocation(locations, location));
                dungeonsFor(locations).addAll(dungeonsFor(ownerLocations));
            }
        }
        for (TreasureChest chest : TreasureChest.chestsDropping(objective.getKey()))
            addLocation(locations, chest.getLocation());
        return List.of(new ObjectiveDestinations(objective, locations));
    }

    private void getTurnInNPC() {
        turnInNPCs.clear();
        turnInDungeons.clear();
        List<Location> locations = getNPCLocations(quest.getQuestTaker());
        turnInNPCs.addAll(locations);
        turnInDungeons.addAll(dungeonsFor(locations));
    }

    private final class DestinationLookup {
        private final Map<String, List<Location>> resolved = new HashMap<>();
        private Map<String, List<Location>> loaded;

        private List<Location> loaded(String filename) {
            if (loaded == null) {
                loaded = new HashMap<>();
                for (EliteEntity entity : EntityTracker.getEliteMobEntities().values()) {
                    if (!(entity instanceof CustomBossEntity boss)) continue;
                    String identity = boss.getPhaseBossEntity() != null
                            ? boss.getPhaseBossEntity().getPhase1Config().getFilename()
                            : boss.getCustomBossesConfigFields().getFilename();
                    Location location = entity.isValid()
                            ? live(entity.getLocation(), () -> entity.isValid() ? entity.getLocation() : null)
                            : entity.getLocation();
                    loaded.computeIfAbsent(identity, ignored -> new ArrayList<>()).add(location);
                }
            }
            return loaded.getOrDefault(filename, List.of());
        }
    }

    private List<Location> getNPCLocations(String npcFilename) {
        List<Location> locations = new ArrayList<>();
        if (npcFilename == null) return locations;
        NPCsConfigFields npcsConfigFields = NPCsConfig.getNpcEntities().get(npcFilename);
        if (npcsConfigFields == null || !npcsConfigFields.isEnabled()) return locations;
        // Runtime NPCs carry the cloned world. A loaded one is followed where it stands, so a patrolling NPC
        // is tracked as it walks; an unloaded one falls back to its saved patrol position.
        for (var npc : EntityTracker.getNpcEntities().values()) {
            if (!npcFilename.equals(npc.getNPCsConfigFields().getFilename())) continue;
            Location location = npc.isValid()
                    ? live(npc.getVillager().getLocation(), () -> npc.isValid() ? npc.getVillager().getLocation() : null)
                    : npc.getPersistentLocation();
            if (location != null && player.getWorld().equals(location.getWorld()))
                addLocation(locations, location);
        }
        if (!locations.isEmpty()) return locations;
        if (npcsConfigFields.isInstanced()) {
            // NPCs may not have materialized yet. Resolve their authored coordinates only
            // against this player's matching dungeon, never another party's copy or blueprint.
            List<String> authored = new ArrayList<>();
            if (npcsConfigFields.getLocations() != null) authored.addAll(npcsConfigFields.getLocations());
            if (npcsConfigFields.getSpawnLocation() != null) authored.add(npcsConfigFields.getSpawnLocation());
            if (PlayerData.getMatchInstance(player) instanceof DungeonInstance dungeon
                    && player.getWorld().equals(dungeon.getWorld())) {
                for (String raw : authored)
                    if (raw != null && !raw.isBlank() && dungeon.getContentPackagesConfigFields().getWorldName()
                            .equals(ConfigurationLocation.worldName(raw)))
                        addLocation(locations, ConfigurationLocation.serializeWithInstance(dungeon.getWorld(), raw));
            } else {
                // Outside the dungeon, the blueprint coordinates name the dungeon to point the player towards.
                addLocationStrings(locations, authored);
            }
            return locations;
        }
        addLocationStrings(locations, npcsConfigFields.getLocations());
        addLocationString(locations, npcsConfigFields.getSpawnLocation());
        return locations;
    }

    private List<Location> getCustomBossLocations(String customBossFilename, DestinationLookup lookup) {
        List<Location> cached = lookup.resolved.get(customBossFilename);
        if (cached != null) return cached;
        List<Location> locations = new ArrayList<>();
        if (customBossFilename == null) return locations;
        CustomBossesConfigFields customBossesConfigFields = CustomBossesConfig.getCustomBoss(customBossFilename);
        if (customBossesConfigFields != null)
            RegionalBossEntity.getRegionalBossEntities(customBossesConfigFields)
                    .forEach(regionalBossEntity -> addRegionalBossLocation(locations, regionalBossEntity));
        // Spawned copies come before the authored spawn points, so a boss inside the player's own dungeon is
        // followed where it is; copies in other parties' dungeons only name that dungeon.
        if (locations.isEmpty())
            lookup.loaded(customBossFilename).forEach(location -> addLocation(locations, location));
        if (locations.isEmpty() && dungeonsFor(locations).isEmpty() && customBossesConfigFields != null)
            addLocationStrings(locations, customBossesConfigFields.getSpawnLocations());
        lookup.resolved.put(customBossFilename, locations);
        return locations;
    }

    private void addRegionalBossLocation(List<Location> locations, RegionalBossEntity regionalBossEntity) {
        Location location = regionalBossEntity.isValid()
                ? live(regionalBossEntity.getLocation(),
                () -> regionalBossEntity.isValid() ? regionalBossEntity.getLocation() : null)
                : regionalBossEntity.getLocation();
        if (location == null)
            location = regionalBossEntity.getPersistentLocation();
        addLocation(locations, location);
    }

    private boolean tracksSource(CustomBossEntity boss) {
        String current = boss.getCustomBossesConfigFields().getFilename();
        String identity = boss.getPhaseBossEntity() == null ? current
                : boss.getPhaseBossEntity().getPhase1Config().getFilename();
        for (Objective objective : quest.getQuestObjectives().getObjectives()) {
            if (objective == null || objective.isObjectiveCompleted()) continue;
            if (objective instanceof CustomKillObjective kill && identity.equals(kill.getCustomBossFilename())) return true;
            if (objective instanceof CustomFetchObjective fetch) {
                Set<String> sources = CustomBossesConfig.bossesDropping(fetch.getKey());
                if (sources.contains(identity) || sources.contains(current)) return true;
            }
        }
        return false;
    }

    private void addLocationStrings(List<Location> locations, List<String> rawLocations) {
        if (rawLocations == null) return;
        rawLocations.forEach(rawLocation -> addLocationString(locations, rawLocation));
    }

    private void addLocationString(List<Location> locations, String rawLocation) {
        if (rawLocation == null || rawLocation.isBlank()) return;
        if (PlayerData.getMatchInstance(player) instanceof DungeonInstance dungeon
                && dungeon.getContentPackagesConfigFields().getWorldName().equals(ConfigurationLocation.worldName(rawLocation))) {
            addLocation(locations, ConfigurationLocation.serializeWithInstance(dungeon.getWorld(), rawLocation));
            return;
        }
        // Coordinates in an instanced dungeon's blueprint world, which is never loaded, lead into that dungeon.
        String blueprintDungeon = dungeonForWorldName(ConfigurationLocation.worldName(rawLocation));
        if (blueprintDungeon != null) {
            dungeonsFor(locations).add(blueprintDungeon);
            return;
        }
        addLocation(locations, ConfigurationLocation.serialize(rawLocation, true));
    }

    private void addLocation(List<Location> locations, Location location) {
        if (location == null || location.getWorld() == null) return;
        // A loaded copy belonging to another party must not suppress the authored
        // destination fallback for the player's own instance.
        var match = PlayerData.getMatchInstance(player);
        if (match instanceof DungeonInstance dungeon && !location.getWorld().equals(dungeon.getWorld())) return;
        if (!(match instanceof DungeonInstance)) {
            // Outside any dungeon, a target in another party's dungeon copy leads into that dungeon instead.
            String copiedDungeon = WormholeNavigation.instancedPackageForWorld(location.getWorld());
            if (copiedDungeon != null) {
                dungeonsFor(locations).add(copiedDungeon);
                return;
            }
        }
        for (Location existingLocation : locations)
            if (isSameBlockLocation(existingLocation, location))
                return;
        locations.add(location);
        Supplier<Location> source = liveCandidates == null ? null : liveCandidates.get(location);
        if (source != null) collectingLiveTargets.put(location, source);
    }

    private boolean isSameBlockLocation(Location location1, Location location2) {
        if (location1 == null || location2 == null || location1.getWorld() == null || location2.getWorld() == null)
            return false;
        return location1.getWorld().equals(location2.getWorld()) &&
                location1.getBlockX() == location2.getBlockX() &&
                location1.getBlockY() == location2.getBlockY() &&
                location1.getBlockZ() == location2.getBlockZ();
    }

    public void stop() {
        if (stopped) return;
        stopped = true;
        previousVerticalDestinations.clear();
        verticalDestinations.clear();
        previousFarHeightCues.clear();
        farHeightCues.clear();
        liveTargets = new IdentityHashMap<>();
        playerTrackingQuests.remove(player.getUniqueId());
        resetPlayerScoreboard();
        if (locationRefresher != null) locationRefresher.cancel();
        if (compassTask != null) compassTask.cancel();
        if (compassBar != null) {
            BossBarOrderManager.hide(player, compassBar);
            compassBar.removeAll();
        }
    }

    private void resetPlayerScoreboard() {
        if (!player.isOnline()) return;
        Runnable resetScoreboard = () -> {
            if (!player.isOnline() || Bukkit.getScoreboardManager() == null) return;
            if (PartySidebar.isEnabled() && PartyManager.isInParty(player.getUniqueId()))
                PartySidebar.refresh(player);
            else
                SimpleScoreboard.clearScoreboard(player);
        };
        if (Bukkit.isPrimaryThread()) {
            resetScoreboard.run();
        } else if (MetadataHandler.PLUGIN != null && MetadataHandler.PLUGIN.isEnabled()) {
            Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, resetScoreboard);
        }
    }

    private void startCompass() {
        compassBar = Bukkit.createBossBar("", BarColor.GREEN, BarStyle.SOLID, BarFlag.PLAY_BOSS_MUSIC);
        compassTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    stop();
                    return;
                }
                updateCompassContents();
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 0L, 1L);
    }

    private void updateCompassContents() {
        // Reuse both sets, retaining hysteresis only for destinations seen in consecutive frames.
        Set<VerticalDestination> reusable = previousVerticalDestinations;
        previousVerticalDestinations = verticalDestinations;
        verticalDestinations = reusable;
        verticalDestinations.clear();
        Set<VerticalDestination> reusableFarCues = previousFarHeightCues;
        previousFarHeightCues = farHeightCues;
        farHeightCues = reusableFarCues;
        farHeightCues.clear();
        targetsAbove = false;
        targetsBelow = false;
        var match = PlayerData.getMatchInstance(player);
        boolean waiting = match != null && match.isWaitingPlayer(player);
        if (waiting != wasWaiting) {
            wasWaiting = waiting;
            updateLocations(quest);
        }
        if (waiting) {
            previousVerticalDestinations.clear();
            previousFarHeightCues.clear();
            compassBar.setTitle(QuestsConfig.getQuestWaitingForDungeonStart());
            BossBarOrderManager.show(player, compassBar);
            return;
        }
        //for reference, character 32 is straight ahead
        String compassText = "---------------------------------------------------------------";
        List<LocationAndSymbol> locationAndSymbols = projectLocations();
        if (!locationAndSymbols.isEmpty() || targetsAbove || targetsBelow)
            for (LocationAndSymbol pair : locationAndSymbols)
                compassText = drawSymbol(compassText, pair);
        else {
            World otherWorld = null;
            boolean destinationInThisWorld = false;
            if (questIsDone) {
                for (Location location : turnInNPCs) {
                    if (location == null || location.getWorld() == null) continue;
                    if (location.getWorld().equals(player.getWorld())) destinationInThisWorld = true;
                    else otherWorld = location.getWorld();
                }
            } else {
                for (ObjectiveDestinations objective : objectiveDestinations)
                    for (Location location : objective.getDestinations()) {
                        if (location == null || location.getWorld() == null) continue;
                        if (location.getWorld().equals(player.getWorld())) destinationInThisWorld = true;
                        else otherWorld = location.getWorld();
                    }
            }

            // A destination behind the player in this world leaves the compass blank.
            if (!destinationInThisWorld) {
                if (!navigationEntries.isEmpty()) {
                    for (Location entry : navigationEntries) {
                        LocationAndSymbol pair = processLocations(entry, null);
                        if (pair != null) compassText = drawSymbol(compassText, pair);
                    }
                } else if (unreachableDungeonName != null)
                    compassText = QuestsConfig.getQuestDestinationInInstance().replace("$dungeon", unreachableDungeonName);
                else if (otherWorld != null)
                    compassText = QuestsConfig.getQuestDestinationInOtherWorld().replace("$world", otherWorld.getName());
                else
                    compassText = QuestsConfig.getNoQuestDestinationFound();
            }
        }

        // Draw last so another objective at the same bearing cannot hide the height cue.
        if (targetsAbove || targetsBelow) {
            String arrow = targetsAbove ? (targetsBelow ? "↕" : "↑") : "↓";
            compassText = compassText.substring(0, 31) + arrow + compassText.substring(32);
        }
        compassBar.setTitle(compassText);
        BossBarOrderManager.show(player, compassBar);
    }

    private List<LocationAndSymbol> projectLocations() {
        List<LocationAndSymbol> parsedVectors = new ArrayList<>();
        if (questIsDone) {
            for (Location location : new ArrayList<>(turnInNPCs)) {
                LocationAndSymbol locationAndSymbol = processLocations(location, null);
                if (locationAndSymbol != null) parsedVectors.add(locationAndSymbol);
            }
        } else
            for (ObjectiveDestinations iteratedObjectiveDestinations : new ArrayList<>(objectiveDestinations))
                for (Location location : iteratedObjectiveDestinations.getDestinations()) {
                    LocationAndSymbol locationAndSymbol = processLocations(location, iteratedObjectiveDestinations.getObjective());
                    if (locationAndSymbol != null) parsedVectors.add(locationAndSymbol);
                }
        return parsedVectors;
    }

    private LocationAndSymbol processLocations(Location location, Objective objective) {
        if (location == null || location.getWorld() == null) return null;
        if (player.getWorld().equals(location.getWorld())) {
            Location playerLocation = player.getLocation();
            double deltaX = location.getX() - playerLocation.getX();
            double deltaY = location.getY() - playerLocation.getY();
            double deltaZ = location.getZ() - playerLocation.getZ();
            double horizontalDistanceSquared = deltaX * deltaX + deltaZ * deltaZ;
            VerticalDestination destination = new VerticalDestination(verticalKey(location), deltaY > 0);
            boolean wasVertical = previousVerticalDestinations.contains(destination);
            double radius = wasVertical ? VERTICAL_EXIT_RADIUS : VERTICAL_ENTER_RADIUS;
            // Compare feet to feet so camera pitch, sneaking and eye height do not affect the cue.
            boolean heightRequiresArrow = wasVertical ? Math.abs(deltaY) > VERTICAL_EXIT_HEIGHT
                    : Math.abs(deltaY) >= VERTICAL_ENTER_HEIGHT;
            if (horizontalDistanceSquared <= radius * radius && heightRequiresArrow) {
                verticalDestinations.add(destination);
                if (deltaY > 0) targetsAbove = true;
                else targetsBelow = true;
                return null;
            }
            double angle = getAngle(deltaX, deltaZ, playerLocation.getYaw());
            if (Math.abs(angle) > Math.PI / 2D) return null;
            //Convert to degrees, each character has a resolution of 3 degrees
            return new LocationAndSymbol((int) (angle * 57D / 3D),
                    getSymbol(objective) + farHeightArrow(destination, deltaY, horizontalDistanceSquared));
        }
        return null;
    }

    // A far target well above or below gets an arrow beside its symbol, so a tower top or a cave reads at a glance.
    private String farHeightArrow(VerticalDestination destination, double deltaY, double horizontalDistanceSquared) {
        boolean wasShown = previousFarHeightCues.contains(destination);
        double minimumHeight = wasShown ? FAR_HEIGHT_EXIT : FAR_HEIGHT_ENTER;
        double steepness = wasShown ? FAR_STEEPNESS_EXIT : FAR_STEEPNESS_ENTER;
        double height = Math.abs(deltaY);
        if (height < minimumHeight || height * height < steepness * steepness * horizontalDistanceSquared) return "";
        farHeightCues.add(destination);
        return deltaY > 0 ? "↑" : "↓";
    }

    // Symbols can carry a height arrow, so they replace as many compass characters as they are long.
    private static String drawSymbol(String compassText, LocationAndSymbol pair) {
        int end = Math.min(compassText.length(), pair.getKey() + pair.getValue().length());
        return compassText.substring(0, pair.getKey()) + pair.getValue() + compassText.substring(end);
    }

    private double getAngle(double deltaX, double deltaZ, float yaw) {
        if (deltaX == 0 && deltaZ == 0) return 0;
        double facingX = -Math.sin(Math.toRadians(yaw));
        double facingZ = Math.cos(Math.toRadians(yaw));
        // atan2 also works when looking straight up/down, without normalizing a zero vector.
        return Math.atan2(facingX * deltaZ - facingZ * deltaX, facingX * deltaX + facingZ * deltaZ);
    }

    // Ignore target yaw/pitch when locations refresh; direction changes must cross the entry threshold again.
    private record VerticalDestination(Object key, boolean above) {}

    // A live target moves, so its hysteresis follows the destination instance it updates in place. Other targets
    // are keyed by position, which a full lookup rebuilding the same location keeps.
    private Object verticalKey(Location location) {
        return liveTargets.containsKey(location)
                ? new LiveKey(location)
                : new PointKey(location.getWorld().getUID(), location.getX(), location.getY(), location.getZ());
    }

    private record PointKey(UUID worldId, double x, double y, double z) {}

    private record LiveKey(Location destination) {
        @Override
        public boolean equals(Object other) {
            return other instanceof LiveKey key && key.destination == destination;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(destination);
        }
    }

    private String getSymbol(Objective objective) {
        //case for portals
        if (objective == null) return "⬯";

        if (questIsDone)
            return "⦿";
        if (objective instanceof KillObjective)
            return "☠";
        else if (objective instanceof DialogObjective)
            return "⦿";
        else if (objective instanceof CustomFetchObjective)
            return "⚔";
        return "⦿";
    }

    public static class QuestTrackingEvents implements Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onTargetSpawn(com.magmaguy.elitemobs.api.EliteMobSpawnEvent event) {
            if (!(event.getEliteMobEntity() instanceof CustomBossEntity boss)) return;
            for (QuestTracking tracking : playerTrackingQuests.values())
                if (tracking.player.getWorld().equals(event.getEntity().getWorld()) && tracking.tracksSource(boss))
                    tracking.queueLocationRefresh();
        }
        @EventHandler
        public void onWorldChanged(PlayerChangedWorldEvent event) {
            Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
                QuestTracking tracking = getPlayerTrackingQuests().get(event.getPlayer().getUniqueId());
                if (tracking != null) tracking.updateLocations(tracking.getQuest());
            });
        }

        /** Brings the tracker back after a relog or {@code /em reload}, silently, unless the player already tracks. */
        @EventHandler(priority = EventPriority.MONITOR)
        public void onPlayerDataLoaded(PlayerDataLoadedEvent event) {
            Player player = event.getPlayer();
            if (!player.isOnline() || isTracking(player)) return;
            Quest quest = questToRestore(PlayerData.getTrackedQuestRecord(player.getUniqueId()),
                    PlayerData.getQuests(player.getUniqueId()), QuestsConfig.isAutoTrackQuestsOnAccept());
            if (quest != null) new QuestTracking(player, quest);
        }

        @EventHandler
        public void onPlayerLogout(PlayerQuitEvent event) {
            QuestTracking questTracking = getPlayerTrackingQuests().get(event.getPlayer().getUniqueId());
            if (questTracking == null) return;
            questTracking.stop();
        }

        @EventHandler(ignoreCancelled = true)
        public void onQuestProgressEvent(QuestProgressionEvent event) {
            //if (event.getObjective().isObjectiveCompleted()) return;
            if (!isTracking(event.getPlayer())) return;
            if (!getPlayerTrackingQuests().get(event.getPlayer().getUniqueId()).getQuest().getQuestID().equals(event.getQuest().getQuestID()))
                return;
            getPlayerTrackingQuests().get(event.getPlayer().getUniqueId()).queueLocationRefresh();
            getPlayerTrackingQuests().get(event.getPlayer().getUniqueId()).refreshScoreboard();
        }

        @EventHandler(ignoreCancelled = true)
        public void onQuestCompleteEvent(QuestRewardEvent event) {
            if (!isTracking(event.getPlayer())) return;
            if (!getPlayerTrackingQuests().get(event.getPlayer().getUniqueId()).getQuest().getQuestID().equals(event.getQuest().getQuestID()))
                return;
            getPlayerTrackingQuests().get(event.getPlayer().getUniqueId()).stop();
            if (!QuestsConfig.isAutoTrackNextQuestOnCompletion()) return;
            //Completing the tracked quest hands tracking to the player's next active
            //quest instead of leaving the compass empty. Deferred a tick so every
            //completion listener (turn-in, rewards, quest removal) settles first;
            //the completed quest is excluded by ID in case it still lingers.
            Player player = event.getPlayer();
            UUID completedQuestID = event.getQuest().getQuestID();
            Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
                if (!player.isOnline() || isTracking(player)) return;
                List<Quest> activeQuests = PlayerData.getQuests(player.getUniqueId());
                if (activeQuests == null) return;
                for (Quest nextQuest : new ArrayList<>(activeQuests)) {
                    if (nextQuest == null || nextQuest.getQuestID().equals(completedQuestID)) continue;
                    if (nextQuest instanceof CustomQuest customQuest
                            && !customQuest.getCustomQuestsConfigFields().isTrackable()) continue;
                    new QuestTracking(player, nextQuest);
                    player.sendMessage(QuestsConfig.getQuestAutoTrackNextMessage()
                            .replace("$questName", nextQuest.getQuestName() == null ? "" : nextQuest.getQuestName()));
                    return;
                }
            });
        }

        @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
        public void onQuestAcceptEvent(QuestAcceptEvent event) {
            //Dynamic quests are always trackable; only custom quests carry a trackable flag
            if (event.getQuest() instanceof CustomQuest customQuest && !customQuest.getCustomQuestsConfigFields().isTrackable())
                return;
            if (QuestsConfig.isAutoTrackQuestsOnAccept()) {
                startTracking(event.getPlayer(), event.getQuest());
                event.getPlayer().spigot().sendMessage(SpigotMessage.commandHoverMessage(
                        QuestsConfig.getChatTrackingMessage(),
                        QuestsConfig.getChatTrackingHover(),
                        QuestsConfig.getChatTrackingCommand().replace("$questID", event.getQuest().getQuestID().toString())
                ));
            } else
                event.getPlayer().spigot().sendMessage(SpigotMessage.commandHoverMessage(
                        QuestsConfig.getChatTrackMessage(),
                        QuestsConfig.getChatTrackHover(),
                        QuestsConfig.getChatTrackCommand().replace("$questID", event.getQuest().getQuestID().toString())
                ));
        }

    }

    private class ObjectiveDestinations {
        @Getter
        private final Objective objective;
        @Getter
        private final List<Location> destinations;
        // Instanced dungeons whose copies hold this objective's targets.
        @Getter
        private final Set<String> dungeons;

        private ObjectiveDestinations(Objective objective, List<Location> destinations) {
            this.objective = objective;
            this.destinations = destinations;
            this.dungeons = Set.copyOf(dungeonsFor(destinations));
        }
    }

    private class LocationAndSymbol {
        @Getter
        private final int key;
        @Getter
        private final String value;

        private LocationAndSymbol(int key, String value) {
            //adjust the key to the center of the compass display
            this.key = key + 31;
            this.value = value;
        }
    }

}
