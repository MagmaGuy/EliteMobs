package com.magmaguy.elitemobs.playerdata.database;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DatabaseConfig;
import com.magmaguy.elitemobs.api.PlayerDataLoadedEvent;
import com.magmaguy.elitemobs.dungeons.DungeonBossLockout;
import com.magmaguy.elitemobs.instanced.MatchInstance;
import com.magmaguy.elitemobs.playerdata.database.storage.CooldownCodec;
import com.magmaguy.elitemobs.playerdata.database.storage.LockoutCodec;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestStatusCodec;
import com.magmaguy.elitemobs.playerdata.database.storage.StoredValue;
import com.magmaguy.elitemobs.playerdata.database.storage.StoredValueReader;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.playercooldowns.PlayerQuestCooldowns;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.CombatLevelCalculator;
import com.magmaguy.elitemobs.utils.ConfigurationLocation;
import com.google.gson.JsonElement;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.scheduler.BukkitRunnable;

import javax.annotation.Nullable;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerData {

    @Getter
    private static final String DATABASE_NAME = "player_data.db";
    @Getter
    private static final String PLAYER_DATA_TABLE_NAME = "PlayerData";
    @Getter
    private static final ConcurrentHashMap<UUID, PlayerData> playerDataHashMap = new ConcurrentHashMap<>();
    private static final Map<UUID, PlayerData> loadingPlayers = new ConcurrentHashMap<>();
    private static final Map<UUID, List<DeferredDatabaseValue>> deferredDatabaseValues = new HashMap<>();
    /*
     * Stored values that could not be read for a player. Their stored value is kept as it is: writes to that value
     * are skipped until the player's next login, unless an admin resets it.
     */
    private static final Map<UUID, Set<StoredValue>> unreadableStoredValues = new ConcurrentHashMap<>();
    // Currency stored as cents (1.00 coin = 100 cents) to eliminate IEEE 754 drift.
    private long currencyCents;
    @Getter
    @Setter
    private int score;
    @Getter
    @Setter
    private int kills;
    @Getter
    @Setter
    private int highestLevelKilled;
    @Getter
    @Setter
    private int deaths;
    @Getter
    @Setter
    private int questsCompleted;
    @Getter
    @Setter
    private int dungeonsCompleted;
    @Getter
    @Setter
    private List<Quest> quests = new ArrayList<>();
    // Saved quest records whose content is not loaded, written back unchanged with every quest save.
    private List<JsonElement> unresolvedQuestRecords = new ArrayList<>();
    // The quest the player last chose to track, QuestStatusCodec.UNTRACKED, or null for no record. Saved with the quests.
    private String trackedQuestRecord;
    private boolean skippedQuestsReported = false;
    @Getter
    @Setter
    private PlayerQuestCooldowns playerQuestCooldowns = null;
    @Getter
    @Setter
    private Location backTeleportLocation;
    @Getter
    @Setter
    private boolean useBookMenus;
    @Getter
    @Setter
    private boolean dismissEMStatusScreenMessage;
    @Getter
    @Setter
    private MatchInstance matchInstance = null;
    @Getter
    @Setter
    private DungeonBossLockout dungeonBossLockout = null;
    @Getter
    @Setter
    private com.magmaguy.elitemobs.quests.QuestLockout questLockout = null;

    // Skill XP fields - each skill has independent progression
    @Getter
    private long skillXP_ARMOR = 0;
    @Getter
    private long skillXP_SWORDS = 0;
    @Getter
    private long skillXP_AXES = 0;
    @Getter
    private long skillXP_BOWS = 0;
    @Getter
    private long skillXP_CROSSBOWS = 0;
    @Getter
    private long skillXP_TRIDENTS = 0;
    @Getter
    private long skillXP_HOES = 0;
    @Getter
    private long skillXP_MACES = 0;
    @Getter
    private long skillXP_SPEARS = 0;
    @Getter
    private long skillXP_STAVES = 0;
    @Getter
    private long skillXP_WANDS = 0;

    public void setSkillXP_ARMOR(long xp) {
        skillXP_ARMOR = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_SWORDS(long xp) {
        skillXP_SWORDS = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_AXES(long xp) {
        skillXP_AXES = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_BOWS(long xp) {
        skillXP_BOWS = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_CROSSBOWS(long xp) {
        skillXP_CROSSBOWS = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_TRIDENTS(long xp) {
        skillXP_TRIDENTS = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_HOES(long xp) {
        skillXP_HOES = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_MACES(long xp) {
        skillXP_MACES = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_SPEARS(long xp) {
        skillXP_SPEARS = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_STAVES(long xp) {
        skillXP_STAVES = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public void setSkillXP_WANDS(long xp) {
        skillXP_WANDS = xp;
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    // Skill bonus selections - JSON string mapping skill types to selected skill IDs
    @Getter
    @Setter
    private String skillBonusSelections = "{}";

    // Gambling debt - tracks how much the player owes from gambling. Stored as cents.
    private long gamblingDebtCents = 0;

    /*
     * Set to true only once readExistingData()/writeNewData() has finished populating every field.
     * The instance is published only after hydration and any writes deferred during the load have
     * been applied, so map presence and this flag become visible together.
     */
    private volatile boolean databaseDataLoaded = false;

    public PlayerData(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null) {
            Logger.warn("EliteMobs did not initialize player data for uuid " + uuid + " because Minecraft does not recognize this as a valid player!");
            return;
        }
        PermissionAttachment permissionAttachment = player.addAttachment(MetadataHandler.PLUGIN);
        permissionAttachment.setPermission("elitequest.*", false);
        String playerName = player.getName();
        if (loadingPlayers.putIfAbsent(uuid, this) != null) return;
        unreadableStoredValues.remove(uuid);
        new BukkitRunnable() {
            @Override
            public void run() {
                try {
                    boolean exists = PlayerDataRepository.readPlayer(uuid, resultSet -> readExistingData(uuid, resultSet));
                    if (!exists) writeNewData(uuid, playerName);

                    while (true) {
                        List<DeferredDatabaseValue> deferred;
                        synchronized (PlayerDataRepository.stateMonitor()) {
                            if (loadingPlayers.get(uuid) != PlayerData.this) return;
                            deferred = deferredDatabaseValues.remove(uuid);
                            if (deferred == null || deferred.isEmpty()) {
                                databaseDataLoaded = true;
                                playerDataHashMap.put(uuid, PlayerData.this);
                                CombatLevelCalculator.invalidateOnlineCombatLevel();
                                loadingPlayers.remove(uuid, PlayerData.this);
                                break;
                            }
                        }
                        // New writes are deferred into the next batch while this one is persisted.
                        // Publish only after all batches are replayed, without blocking state access on SQL.
                        try {
                            for (DeferredDatabaseValue value : deferred)
                                PlayerDataRepository.updateNow(uuid, value.values());
                        } catch (RuntimeException failure) {
                            synchronized (PlayerDataRepository.stateMonitor()) {
                                List<DeferredDatabaseValue> newer = deferredDatabaseValues.remove(uuid);
                                if (newer != null) deferred.addAll(newer);
                                deferredDatabaseValues.put(uuid, deferred);
                            }
                            throw failure;
                        }
                        PlayerDataRepository.readPlayer(uuid, resultSet -> readExistingData(uuid, resultSet));
                    }
                } catch (Exception e) {
                    Logger.warn("Something went wrong while generating a new player entry. This is bad! Tell the dev.");
                    Logger.warn(e.getClass().getName() + ": " + e.getMessage());
                    if (playerDataHashMap.remove(uuid, PlayerData.this))
                        CombatLevelCalculator.invalidateOnlineCombatLevel();
                    synchronized (PlayerDataRepository.stateMonitor()) {
                        loadingPlayers.remove(uuid, PlayerData.this);
                    }
                }
                if (databaseDataLoaded) scheduleBukkitInitialization(uuid, player);
            }
        }.runTaskAsynchronously(MetadataHandler.PLUGIN);
    }

    public static PlayerData getPlayerData(UUID player) {
        return playerDataHashMap.get(player);
    }

    public static void updateQuestStatus(UUID uuid) {
        PlayerData playerData = playerDataHashMap.get(uuid);
        // A player who is not loaded has no quest changes to save: their stored quests are already current.
        if (playerData == null) return;
        List<Quest> playerQuests = playerData.quests == null ? new ArrayList<>() : playerData.quests;
        try {
            if (!isUnreadable(uuid, StoredValue.QUESTS))
                setDatabaseValue(uuid, StoredValue.QUESTS.jsonColumn(),
                        QuestStatusCodec.encode(playerQuests, playerData.unresolvedQuestRecords, playerData.trackedQuestRecord));
            playerData.quests = playerQuests;
        } catch (Exception ex) {
            Logger.warn("Failed to serialize player quest data!");
            ex.printStackTrace();
        }
    }

    public static void clearPlayerData(UUID uuid) {
        Quest.releasePlayerSession(uuid);
        playerDataHashMap.remove(uuid);
        unreadableStoredValues.remove(uuid);
        CombatLevelCalculator.invalidateOnlineCombatLevel();
    }

    public static boolean isInMemory(Player player) {
        return playerDataHashMap.containsKey(player.getUniqueId());
    }

    public static boolean isInMemory(UUID uuid) {
        return playerDataHashMap.containsKey(uuid);
    }

    /**
     * Whether the player's data is both in memory AND fully populated from the database.
     * New sessions are published atomically after hydration, but this explicit predicate keeps
     * callers independent from that implementation detail.
     */
    public static boolean isDataLoaded(UUID uuid) {
        PlayerData playerData = playerDataHashMap.get(uuid);
        return playerData != null && playerData.databaseDataLoaded;
    }

    public static String getDisplayName(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseString(uuid, "DisplayName");
        return Bukkit.getPlayer(uuid).getCustomName();
    }

    public static void setDisplayName(UUID uuid, String displayName) {
        setDatabaseValue(uuid, "DisplayName", displayName);
    }

    public static double getCurrency(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseLong(uuid, "CurrencyCents") / 100.0;
        return playerDataHashMap.get(uuid).currencyCents / 100.0;
    }

    public static double getCurrency(UUID uuid, boolean databaseAccess) {
        if (!isInMemory(uuid))
            if (databaseAccess)
                return getDatabaseLong(uuid, "CurrencyCents") / 100.0;
            else
                return 0;
        return playerDataHashMap.get(uuid).currencyCents / 100.0;
    }

    public static void setCurrency(UUID uuid, double currency) {
        long cents = Math.round(currency * 100.0);
        setDatabaseValues(uuid, Map.of("CurrencyCents", cents, "CurrencyV2", cents / 100.0));
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).currencyCents = cents;
    }

    /** One native economy snapshot keeps accepted proceeds and collected debt in the same SQL update. */
    public static void setCurrencyAndGamblingDebt(UUID uuid, double currency, double debt) {
        long currencyValue = Math.round(currency * 100.0);
        long debtValue = Math.round(Math.max(0, Math.min(500, debt)) * 100.0);
        setDatabaseValues(uuid, Map.of("CurrencyCents", currencyValue, "CurrencyV2", currencyValue / 100.0,
                "GamblingDebtCents", debtValue, "GamblingDebt", debtValue / 100.0));
        PlayerData loaded = playerDataHashMap.get(uuid);
        if (loaded != null) {
            loaded.currencyCents = currencyValue;
            loaded.gamblingDebtCents = debtValue;
        }
    }

    public static List<Quest> getQuests(UUID uuid) {
        try {
            if (!isInMemory(uuid))
                return readStoredQuests(uuid);
            if (playerDataHashMap.get(uuid) == null) return new ArrayList<>();
            return playerDataHashMap.get(uuid).quests == null ? new ArrayList<>() : playerDataHashMap.get(uuid).quests;
        } catch (Exception ex) {
            return new ArrayList<>();
        }
    }

    public static Quest getQuest(UUID uuid, String questID) {
        try {
            UUID questUUID = UUID.fromString(questID);
            return getQuest(uuid, questUUID);
        } catch (Exception ex) {
            Logger.warn("Failed to convert quest ID from command into a valid UUID format!");
            return null;
        }
    }

    public static Quest getQuest(UUID uuid, UUID questUUID) {
        List<Quest> questList = null;
        try {
            if (!isInMemory(uuid))
                questList = readStoredQuests(uuid);
            else
                questList = playerDataHashMap.get(uuid).quests;
        } catch (Exception ex) {
            return null;
        }
        for (Quest iteratedQuest : questList)
            if (iteratedQuest.getQuestID().equals(questUUID))
                return iteratedQuest;
        return null;
    }

    public static void resetQuests(UUID uuid) {
        Quest.releasePlayerSession(uuid);
        ArrayList<Quest> resetQuests = new ArrayList<>();
        try {
            // An explicit reset replaces the stored quests, including any that could not be read.
            setDatabaseValue(uuid, StoredValue.QUESTS.jsonColumn(), QuestStatusCodec.encode(resetQuests, List.of()));
            clearUnreadable(uuid, StoredValue.QUESTS);
            PlayerData playerData = playerDataHashMap.get(uuid);
            if (playerData != null) {
                playerData.quests = resetQuests;
                playerData.unresolvedQuestRecords = new ArrayList<>();
                playerData.trackedQuestRecord = null; // The reset document above holds no record either.
            }
        } catch (Exception ex) {
            Logger.warn("Failed to reset player quest data!");
            ex.printStackTrace();
        }
    }

    public static void removeQuest(UUID uuid, Quest quest) {
        if (quest == null) return;
        if (quest instanceof CustomQuest customQuest) customQuest.releaseTemporaryPermissions();
        playerDataHashMap.get(uuid).quests.removeIf(iteratedQuest -> iteratedQuest.getQuestID().equals(quest.getQuestID()));
        updateQuestStatus(uuid);
    }

    /** The saved tracked-quest record: a quest id, {@link QuestStatusCodec#UNTRACKED}, or null for none. */
    @Nullable
    public static String getTrackedQuestRecord(UUID uuid) {
        PlayerData playerData = playerDataHashMap.get(uuid);
        return playerData == null ? null : playerData.trackedQuestRecord;
    }

    /**
     * Saves which quest the player tracks, with their quests, so the tracker returns after a relog or reload. A quest
     * id or {@link QuestStatusCodec#UNTRACKED}; an unchanged record writes nothing.
     */
    public static void setTrackedQuestRecord(UUID uuid, String record) {
        PlayerData playerData = playerDataHashMap.get(uuid);
        if (playerData == null || !QuestStatusCodec.validTrackedRecord(record)) return;
        if (record.equals(playerData.trackedQuestRecord)) return;
        playerData.trackedQuestRecord = record;
        updateQuestStatus(uuid);
    }

    public static void addQuest(UUID uuid, Quest quest) {
        if (playerDataHashMap.get(uuid).quests.stream().anyMatch(current -> current.getQuestID().equals(quest.getQuestID()))) return;
        playerDataHashMap.get(uuid).quests.add(quest);
        updateQuestStatus(uuid);
    }

    public static void updateQuestStatus(UUID uuid, Quest quest) {
        updateQuestStatus(uuid);
    }

    @Nullable
    public static PlayerQuestCooldowns getPlayerQuestCooldowns(UUID uuid) {
        try {
            if (!isInMemory(uuid))
                return readFromDatabase(uuid, StoredValue.QUEST_COOLDOWNS, CooldownCodec::decode,
                        CooldownCodec::fromLegacy).value();
            if (playerDataHashMap.get(uuid) == null) return PlayerQuestCooldowns.initializePlayer();
            return playerDataHashMap.get(uuid).playerQuestCooldowns == null ? PlayerQuestCooldowns.initializePlayer() : playerDataHashMap.get(uuid).playerQuestCooldowns;
        } catch (Exception ex) {
            return null;
        }
    }

    public static void resetPlayerQuestCooldowns(UUID uuid) {
        // An explicit reset replaces the stored cooldowns, including ones that could not be read.
        clearUnreadable(uuid, StoredValue.QUEST_COOLDOWNS);
        updatePlayerQuestCooldowns(uuid, PlayerQuestCooldowns.initializePlayer());
    }

    public static void updatePlayerQuestCooldowns(UUID uuid, PlayerQuestCooldowns playerQuestCooldowns) {
        try {
            if (!isUnreadable(uuid, StoredValue.QUEST_COOLDOWNS))
                setDatabaseValue(uuid, StoredValue.QUEST_COOLDOWNS.jsonColumn(), CooldownCodec.encode(playerQuestCooldowns));
            if (playerDataHashMap.containsKey(uuid))
                playerDataHashMap.get(uuid).playerQuestCooldowns = playerQuestCooldowns;
        } catch (Exception ex) {
            Logger.warn("Failed to register player quest cooldowns!");
            ex.printStackTrace();
        }
    }

    @Nullable
    public static DungeonBossLockout getDungeonBossLockout(UUID uuid) {
        try {
            if (!isInMemory(uuid)) {
                DungeonBossLockout stored = readFromDatabase(uuid, StoredValue.DUNGEON_BOSS_LOCKOUTS,
                        LockoutCodec::decodeDungeonBossLockout, LockoutCodec::fromLegacyDungeonBossLockout).value();
                return stored == null ? new DungeonBossLockout() : stored;
            }
            if (playerDataHashMap.get(uuid) == null) return new DungeonBossLockout();
            return playerDataHashMap.get(uuid).dungeonBossLockout == null ? new DungeonBossLockout() : playerDataHashMap.get(uuid).dungeonBossLockout;
        } catch (Exception ex) {
            return new DungeonBossLockout();
        }
    }

    public static void updateDungeonBossLockout(UUID uuid, DungeonBossLockout dungeonBossLockout) {
        try {
            // Clean up expired lockouts before saving
            dungeonBossLockout.cleanupExpiredLockouts();
            if (!isUnreadable(uuid, StoredValue.DUNGEON_BOSS_LOCKOUTS))
                setDatabaseValue(uuid, StoredValue.DUNGEON_BOSS_LOCKOUTS.jsonColumn(),
                        LockoutCodec.encode(dungeonBossLockout.getLockouts()));
            if (playerDataHashMap.containsKey(uuid))
                playerDataHashMap.get(uuid).dungeonBossLockout = dungeonBossLockout;
        } catch (Exception ex) {
            Logger.warn("Failed to update dungeon boss lockouts!");
            ex.printStackTrace();
        }
    }

    @Nullable
    public static com.magmaguy.elitemobs.quests.QuestLockout getQuestLockout(UUID uuid) {
        try {
            if (!isInMemory(uuid)) {
                com.magmaguy.elitemobs.quests.QuestLockout stored = readFromDatabase(uuid, StoredValue.QUEST_LOCKOUTS,
                        LockoutCodec::decodeQuestLockout, LockoutCodec::fromLegacyQuestLockout).value();
                return stored == null ? new com.magmaguy.elitemobs.quests.QuestLockout() : stored;
            }
            if (playerDataHashMap.get(uuid) == null) return new com.magmaguy.elitemobs.quests.QuestLockout();
            return playerDataHashMap.get(uuid).questLockout == null ? new com.magmaguy.elitemobs.quests.QuestLockout() : playerDataHashMap.get(uuid).questLockout;
        } catch (Exception ex) {
            return new com.magmaguy.elitemobs.quests.QuestLockout();
        }
    }

    public static void resetQuestLockouts(UUID uuid) {
        // An explicit reset replaces the stored lockouts, including ones that could not be read.
        clearUnreadable(uuid, StoredValue.QUEST_LOCKOUTS);
        updateQuestLockout(uuid, new com.magmaguy.elitemobs.quests.QuestLockout());
    }

    public static void updateQuestLockout(UUID uuid, com.magmaguy.elitemobs.quests.QuestLockout questLockout) {
        try {
            // Clean up expired lockouts before saving
            questLockout.cleanupExpiredLockouts();
            if (!isUnreadable(uuid, StoredValue.QUEST_LOCKOUTS))
                setDatabaseValue(uuid, StoredValue.QUEST_LOCKOUTS.jsonColumn(), LockoutCodec.encode(questLockout.getLockouts()));
            if (playerDataHashMap.containsKey(uuid))
                playerDataHashMap.get(uuid).questLockout = questLockout;
        } catch (Exception ex) {
            Logger.warn("Failed to update quest lockouts!");
            ex.printStackTrace();
        }
    }

    public static void setDatabaseValue(UUID uuid, String key, Object value) {
        setDatabaseValues(uuid, java.util.Collections.singletonMap(key, value));
    }

    private static void setDatabaseValues(UUID uuid, Map<String, Object> values) {
        if (values.get("Score") instanceof Number number)
            PlayerDataRepository.updateCachedScore(uuid, number.intValue());
        Map<String, Object> snapshot = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(values));
        synchronized (PlayerDataRepository.stateMonitor()) {
            if (loadingPlayers.containsKey(uuid)) {
                deferredDatabaseValues.computeIfAbsent(uuid, ignored -> new ArrayList<>())
                        .add(new DeferredDatabaseValue(snapshot));
                return;
            }
        }
        PlayerDataRepository.enqueueUpdate(uuid, snapshot);
    }

    private static Object getDatabaseBlob(UUID uuid, String value) {
        byte[] bytes = (byte[]) PlayerDataRepository.getBlob(uuid, value);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    // ==================== STORED QUEST, COOLDOWN AND LOCKOUT VALUES ====================

    private static boolean isUnreadable(UUID uuid, StoredValue storedValue) {
        Set<StoredValue> unreadable = unreadableStoredValues.get(uuid);
        return unreadable != null && unreadable.contains(storedValue);
    }

    private static void clearUnreadable(UUID uuid, StoredValue storedValue) {
        Set<StoredValue> unreadable = unreadableStoredValues.get(uuid);
        if (unreadable != null) unreadable.remove(storedValue);
    }

    /** Keeps the stored value untouched: it is not written again until the player's next login or an admin reset. */
    private static void markUnreadable(UUID uuid, StoredValue storedValue, String failure) {
        if (!unreadableStoredValues.computeIfAbsent(uuid, ignored -> ConcurrentHashMap.newKeySet()).add(storedValue))
            return;
        Logger.warn("Could not read the stored " + storedValue.description() + " of player " + uuid + ": " + failure
                + ". The stored data is kept unchanged. This player has no " + storedValue.description()
                + " until it can be read, and changes to them are not saved until their next login.");
    }

    /** Reads one value for a player who is not loaded. Nothing is migrated or written. */
    private static <T> StoredValueReader.Outcome<T> readFromDatabase(UUID uuid, StoredValue storedValue,
                                                                     StoredValueReader.JsonDecoder<T> decoder,
                                                                     StoredValueReader.LegacyConverter converter) {
        String json = getDatabaseString(uuid, storedValue.jsonColumn());
        String legacy = json == null ? (String) getDatabaseBlob(uuid, storedValue.legacyColumn()) : null;
        StoredValueReader.Outcome<T> outcome = StoredValueReader.read(storedValue, json, legacy, decoder, converter);
        if (outcome.failed()) markUnreadable(uuid, storedValue, outcome.failure());
        return outcome;
    }

    private static List<Quest> readStoredQuests(UUID uuid) {
        QuestStatusCodec.Decoded decoded = readFromDatabase(uuid, StoredValue.QUESTS, QuestStatusCodec::decode,
                QuestStatusCodec::fromLegacy).value();
        return decoded == null ? new ArrayList<>() : decoded.quests();
    }

    /**
     * Reads one value from the row being loaded. A value found only in the legacy column is converted, and its JSON
     * is queued for the JSON column on the normal player write path. A value that cannot be read is left as stored.
     */
    private static <T> StoredValueReader.Outcome<T> readFromRow(UUID uuid, ResultSet resultSet, StoredValue storedValue,
                                                                StoredValueReader.JsonDecoder<T> decoder,
                                                                StoredValueReader.LegacyConverter converter) throws SQLException {
        String json = resultSet.getString(storedValue.jsonColumn());
        String legacy = null;
        if (json == null) {
            byte[] legacyBytes = resultSet.getBytes(storedValue.legacyColumn());
            if (legacyBytes != null) legacy = new String(legacyBytes, StandardCharsets.UTF_8);
        }
        StoredValueReader.Outcome<T> outcome = StoredValueReader.read(storedValue, json, legacy, decoder, converter);
        if (outcome.failed()) markUnreadable(uuid, storedValue, outcome.failure());
        else if (outcome.migratedJson() != null) setDatabaseValue(uuid, storedValue.jsonColumn(), outcome.migratedJson());
        return outcome;
    }

    public static int getScore(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseInteger(uuid, "Score");
        return playerDataHashMap.get(uuid).score;
    }

    public static void incrementScore(UUID uuid, int levelToIncrement) {
        setDatabaseValue(uuid, "Score", getScore(uuid) + levelToIncrement * 2);
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).score += (levelToIncrement * 2);
    }

    public static void decrementScore(UUID uuid) {
        setDatabaseValue(uuid, "Score", getScore(uuid) - 100);
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).score -= 100;
    }

    public static int getKills(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseInteger(uuid, "Kills");
        return playerDataHashMap.get(uuid).kills;
    }

    public static void incrementKills(UUID uuid) {
        setDatabaseValue(uuid, "Kills", getKills(uuid) + 1);
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).kills += 1;
    }

    public static int getHighestLevelKilled(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseInteger(uuid, "HighestLevelKilled");
        return playerDataHashMap.get(uuid).highestLevelKilled;
    }

    public static void setHighestLevelKilled(UUID uuid, int tentativeNewLevel) {
        if (tentativeNewLevel < getHighestLevelKilled(uuid)) return;
        setDatabaseValue(uuid, "HighestLevelKilled", tentativeNewLevel);
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).highestLevelKilled = tentativeNewLevel;
    }

    public static int getDeaths(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseInteger(uuid, "Deaths");
        return playerDataHashMap.get(uuid).deaths;
    }

    public static void incrementDeaths(UUID uuid) {
        setDatabaseValue(uuid, "Deaths", getDeaths(uuid) + 1);
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).deaths += 1;
    }

    public static int getQuestsCompleted(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseInteger(uuid, "QuestsCompleted");
        return playerDataHashMap.get(uuid).questsCompleted;
    }

    public static void incrementQuestsCompleted(UUID uuid) {
        setDatabaseValue(uuid, "QuestsCompleted", getQuestsCompleted(uuid) + 1);
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).questsCompleted += 1;
    }

    public static int getDungeonsCompleted(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseInteger(uuid, "DungeonsCompleted");
        return playerDataHashMap.get(uuid).dungeonsCompleted;
    }

    public static void incrementDungeonsCompleted(UUID uuid) {
        setDatabaseValue(uuid, "DungeonsCompleted", getDungeonsCompleted(uuid) + 1);
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).dungeonsCompleted += 1;
    }

    /**
     * Returns this player's competition rank by EliteMobs score. Equal scores share a rank and the
     * following position is skipped (for example, 1, 1, 3). This never performs JDBC work on the
     * caller's thread; {@link ScoreRank#unavailable()} is returned until the asynchronous cache is ready.
     */
    public static ScoreRank getScoreRank(UUID uuid) {
        if (!isDataLoaded(uuid)) return ScoreRank.unavailable();
        return PlayerDataRepository.getScoreRank(uuid);
    }

    public record ScoreRank(int position, int playerCount) {
        public static ScoreRank unavailable() {
            return new ScoreRank(0, 0);
        }

        public boolean isAvailable() {
            return position > 0 && playerCount > 0;
        }
    }

    public static Location getBackTeleportLocation(Player player) {
        if (!isInMemory(player.getUniqueId()))
            return ConfigurationLocation.serialize(getDatabaseString(player.getUniqueId(), "BackTeleportLocation"));
        return playerDataHashMap.get(player.getUniqueId()).backTeleportLocation;
    }

    public static void setBackTeleportLocation(Player player, Location location) {
        setDatabaseValue(player.getUniqueId(), "BackTeleportLocation", ConfigurationLocation.deserialize(location));
        playerDataHashMap.get(player.getUniqueId()).backTeleportLocation = location;
    }

    public static boolean getUseBookMenus(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseBoolean(uuid, "UseBookMenus");
        return playerDataHashMap.get(uuid).useBookMenus;
    }

    public static void setUseBookMenus(Player player, boolean use) {
        setDatabaseValue(player.getUniqueId(), "UseBookMenus", use);
        playerDataHashMap.get(player.getUniqueId()).useBookMenus = use;
    }

    public static boolean getDismissEMStatusScreenMessage(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseBoolean(uuid, "DismissEMStatusScreenMessage");
        return playerDataHashMap.get(uuid).dismissEMStatusScreenMessage;
    }

    public static void setDismissEMStatusScreenMessage(Player player, boolean use) {
        setDatabaseValue(player.getUniqueId(), "DismissEMStatusScreenMessage", use);
        playerDataHashMap.get(player.getUniqueId()).dismissEMStatusScreenMessage = use;
    }

    public static MatchInstance getMatchInstance(Player player) {
        if (player == null || playerDataHashMap.get(player.getUniqueId()) == null) return null;
        return playerDataHashMap.get(player.getUniqueId()).matchInstance;
    }

    public static void setMatchInstance(Player player, MatchInstance newMatchInstance) {
        if (playerDataHashMap.get(player.getUniqueId()) != null)
            playerDataHashMap.get(player.getUniqueId()).matchInstance = newMatchInstance;
    }

    // ==================== SKILL XP METHODS ====================

    /**
     * Gets the total XP for a specific skill.
     *
     * @param uuid      The player's UUID
     * @param skillType The skill type to check
     * @return The total XP for that skill
     */
    public static long getSkillXP(UUID uuid, SkillType skillType) {
        PlayerData data = playerDataHashMap.get(uuid);
        // Combat and inventory events must never block the server thread on JDBC while a login load
        // is in flight. Their callers either defer enforcement until isDataLoaded() or safely treat
        // an unavailable skill as zero for the brief loading window.
        return data == null ? 0 : getSkillXPByType(data, skillType);
    }

    /**
     * Sets the total XP for a specific skill.
     *
     * @param uuid      The player's UUID
     * @param skillType The skill type to set
     * @param xp        The new total XP value
     */
    public static void setSkillXP(UUID uuid, SkillType skillType, long xp) {
        String columnName = skillType.getColumnName();
        setDatabaseValue(uuid, columnName, xp);
        if (playerDataHashMap.containsKey(uuid))
            setSkillXPByType(playerDataHashMap.get(uuid), skillType, xp);
    }

    /**
     * Adds XP to a specific skill.
     *
     * @param uuid      The player's UUID
     * @param skillType The skill type to add XP to
     * @param xpToAdd   The amount of XP to add
     * @return The new total XP for that skill
     */
    public static long addSkillXP(UUID uuid, SkillType skillType, long xpToAdd) {
        // An increment is relative to the hydrated value. Never turn a temporary loading fallback
        // of zero into an absolute write that would overwrite the player's real stored XP.
        if (!isDataLoaded(uuid)) return 0;
        long currentXP = getSkillXP(uuid, skillType);
        long newXP = currentXP + xpToAdd;
        setSkillXP(uuid, skillType, newXP);
        return newXP;
    }

    /**
     * Gets the XP for all skills as an array.
     *
     * @param uuid The player's UUID
     * @return Array of XP values indexed by SkillType ordinal
     */
    public static long[] getAllSkillXP(UUID uuid) {
        long[] xpArray = new long[SkillType.values().length];
        for (SkillType skillType : SkillType.values()) {
            xpArray[skillType.ordinal()] = getSkillXP(uuid, skillType);
        }
        return xpArray;
    }

    /**
     * Gets the player's overall combat level.
     * This replaces the old guild rank system.
     *
     * @param uuid The player's UUID
     * @return The player's combat level (average of top 2 weapons + armor)
     */
    public static int getPlayerLevel(UUID uuid) {
        return com.magmaguy.elitemobs.skills.CombatLevelCalculator.calculateCombatLevel(uuid);
    }

    /**
     * Gets the player's skill level for a specific skill type.
     *
     * @param uuid The player's UUID
     * @param skillType The skill type to check
     * @return The skill level (1-100+)
     */
    public static int getSkillLevel(UUID uuid, SkillType skillType) {
        long xp = getSkillXP(uuid, skillType);
        return com.magmaguy.elitemobs.skills.SkillXPCalculator.levelFromTotalXP(xp);
    }

    /**
     * Helper method to get skill XP from a PlayerData instance by SkillType.
     */
    private static long getSkillXPByType(PlayerData playerData, SkillType skillType) {
        return switch (skillType) {
            case ARMOR -> playerData.skillXP_ARMOR;
            case SWORDS -> playerData.skillXP_SWORDS;
            case AXES -> playerData.skillXP_AXES;
            case BOWS -> playerData.skillXP_BOWS;
            case CROSSBOWS -> playerData.skillXP_CROSSBOWS;
            case TRIDENTS -> playerData.skillXP_TRIDENTS;
            case HOES -> playerData.skillXP_HOES;
            case MACES -> playerData.skillXP_MACES;
            case SPEARS -> playerData.skillXP_SPEARS;
            case STAVES -> playerData.skillXP_STAVES;
            case WANDS -> playerData.skillXP_WANDS;
        };
    }

    /**
     * Helper method to set skill XP on a PlayerData instance by SkillType.
     */
    private static void setSkillXPByType(PlayerData playerData, SkillType skillType, long xp) {
        switch (skillType) {
            case ARMOR -> playerData.setSkillXP_ARMOR(xp);
            case SWORDS -> playerData.setSkillXP_SWORDS(xp);
            case AXES -> playerData.setSkillXP_AXES(xp);
            case BOWS -> playerData.setSkillXP_BOWS(xp);
            case CROSSBOWS -> playerData.setSkillXP_CROSSBOWS(xp);
            case TRIDENTS -> playerData.setSkillXP_TRIDENTS(xp);
            case HOES -> playerData.setSkillXP_HOES(xp);
            case MACES -> playerData.setSkillXP_MACES(xp);
            case SPEARS -> playerData.setSkillXP_SPEARS(xp);
            case STAVES -> playerData.setSkillXP_STAVES(xp);
            case WANDS -> playerData.setSkillXP_WANDS(xp);
        }
    }

    // ==================== SKILL BONUS SELECTION METHODS ====================

    /**
     * Gets the skill bonus selections JSON string for a player.
     *
     * @param uuid The player's UUID
     * @return JSON string of skill bonus selections (or "{}" if none)
     */
    public static String getSkillBonusSelections(UUID uuid) {
        if (!isInMemory(uuid)) {
            String dbValue = getDatabaseString(uuid, "SkillBonusSelections");
            return dbValue != null ? dbValue : "{}";
        }
        PlayerData data = playerDataHashMap.get(uuid);
        return data != null ? data.skillBonusSelections : "{}";
    }

    /**
     * Sets the skill bonus selections JSON string for a player.
     *
     * @param uuid       The player's UUID
     * @param selections JSON string of skill bonus selections
     */
    public static void setSkillBonusSelections(UUID uuid, String selections) {
        setDatabaseValue(uuid, "SkillBonusSelections", selections);
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).skillBonusSelections = selections;
    }

    // ==================== GAMBLING DEBT METHODS ====================

    /**
     * Gets the gambling debt for a player.
     *
     * @param uuid The player's UUID
     * @return The amount of debt the player owes
     */
    public static double getGamblingDebt(UUID uuid) {
        if (!isInMemory(uuid))
            return getDatabaseLong(uuid, "GamblingDebtCents") / 100.0;
        PlayerData data = playerDataHashMap.get(uuid);
        return data != null ? data.gamblingDebtCents / 100.0 : 0;
    }

    /**
     * Sets the gambling debt for a player.
     * Debt is clamped between 0 and the maximum allowed debt.
     *
     * @param uuid The player's UUID
     * @param debt The new debt amount
     */
    public static void setGamblingDebt(UUID uuid, double debt) {
        // Clamp debt to valid range (0 to max debt)
        debt = Math.max(0, Math.min(500, debt));
        long cents = Math.round(debt * 100.0);
        setDatabaseValues(uuid, Map.of("GamblingDebtCents", cents, "GamblingDebt", cents / 100.0));
        if (playerDataHashMap.containsKey(uuid))
            playerDataHashMap.get(uuid).gamblingDebtCents = cents;
    }

    /**
     * Adds to the player's gambling debt.
     *
     * @param uuid   The player's UUID
     * @param amount The amount of debt to add
     */
    public static void addGamblingDebt(UUID uuid, double amount) {
        double currentDebt = getGamblingDebt(uuid);
        setGamblingDebt(uuid, currentDebt + amount);
    }

    /**
     * Reduces the player's gambling debt.
     *
     * @param uuid   The player's UUID
     * @param amount The amount of debt to reduce
     */
    public static void reduceGamblingDebt(UUID uuid, double amount) {
        double currentDebt = getGamblingDebt(uuid);
        setGamblingDebt(uuid, currentDebt - amount);
    }

    /**
     * Checks if the player is in gambling debt.
     *
     * @param uuid The player's UUID
     * @return true if the player has gambling debt
     */
    public static boolean hasGamblingDebt(UUID uuid) {
        return getGamblingDebt(uuid) > 0;
    }

    private static Boolean getDatabaseBoolean(UUID uuid, String value) {
        return PlayerDataRepository.getBoolean(uuid, value);
    }

    private static String getDatabaseString(UUID uuid, String value) {
        return PlayerDataRepository.getString(uuid, value);
    }

    private static Integer getDatabaseInteger(UUID uuid, String value) {
        return PlayerDataRepository.getInteger(uuid, value);
    }

    private static Long getDatabaseLong(UUID uuid, String value) {
        return PlayerDataRepository.getLong(uuid, value);
    }

    public static Connection getConnection() throws Exception {
        return PlayerDataRepository.connection();
    }

    public static void initializeDatabaseConnection() {
        new File(MetadataHandler.PLUGIN.getDataFolder().getPath() + "/data").mkdirs();
        try {
            PlayerDataRepository.beginInitialization();
            GenerateDatabase.generate();
            Logger.info("Opened database successfully");
            PlayerDataRepository.migrateCurrencyToCents();
            // Legacy import owns one transaction and completes before any asynchronous player load
            // can observe or modify the migrated rows.
            new PortOldData();
            PlayerDataRepository.loadScoreRankingCacheAsync();
            for (Player player : Bukkit.getOnlinePlayers())
                new PlayerData(player.getUniqueId());
        } catch (Exception e) {
            Logger.warn(e.getClass().getName() + ": " + e.getMessage());
            Logger.warn("Failed to establish a connection to the " + (DatabaseConfig.useMySQL
                    ? "MySQL database. Player data will not be saved! Is your MySQL configuration valid and is your MySQL server running?"
                    : "SQLite database. Player data will not be saved!"));
            e.printStackTrace();
        }
    }

    public static void closeConnection() {
        Map<UUID, List<DeferredDatabaseValue>> remaining;
        synchronized (PlayerDataRepository.stateMonitor()) {
            playerDataHashMap.clear();
            unreadableStoredValues.clear();
            CombatLevelCalculator.invalidateOnlineCombatLevel();
            loadingPlayers.clear();
            remaining = new HashMap<>(deferredDatabaseValues);
            deferredDatabaseValues.clear();
        }
        remaining.forEach((uuid, updates) -> updates.forEach(update ->
                PlayerDataRepository.enqueueUpdate(uuid, update.values())));
        PlayerDataRepository.close();
    }

    private void readExistingData(UUID uuid, ResultSet resultSet) throws Exception {
        // CurrencyCents is the source of truth; startup migration backfills it from legacy CurrencyV2.
        currencyCents = resultSet.getLong("CurrencyCents");
        score = resultSet.getInt("Score");
        kills = resultSet.getInt("Kills");
        highestLevelKilled = resultSet.getInt("HighestLevelKilled");
        deaths = resultSet.getInt("Deaths");
        questsCompleted = resultSet.getInt("QuestsCompleted");
        dungeonsCompleted = resultSet.getInt("DungeonsCompleted");
        backTeleportLocation = ConfigurationLocation.serialize(resultSet.getString("BackTeleportLocation"));

        StoredValueReader.Outcome<QuestStatusCodec.Decoded> storedQuests = readFromRow(uuid, resultSet,
                StoredValue.QUESTS, QuestStatusCodec::decode, QuestStatusCodec::fromLegacy);
        if (storedQuests.failed()) {
            quests = new ArrayList<>();
            unresolvedQuestRecords = new ArrayList<>();
        } else if (storedQuests.value() != null) {
            quests = storedQuests.value().quests();
            unresolvedQuestRecords = new ArrayList<>(storedQuests.value().unresolved());
            trackedQuestRecord = storedQuests.value().tracked();
            if (!storedQuests.value().skipped().isEmpty() && !skippedQuestsReported) {
                skippedQuestsReported = true;
                Logger.warn("Player " + uuid + " has saved quests whose content is not loaded: "
                        + String.join("; ", storedQuests.value().skipped())
                        + ". They stay saved unchanged and come back when that content is loaded again.");
            }
        }

        StoredValueReader.Outcome<PlayerQuestCooldowns> storedCooldowns = readFromRow(uuid, resultSet,
                StoredValue.QUEST_COOLDOWNS, CooldownCodec::decode, CooldownCodec::fromLegacy);
        if (storedCooldowns.failed()) playerQuestCooldowns = PlayerQuestCooldowns.initializePlayer();
        else if (storedCooldowns.value() != null) playerQuestCooldowns = storedCooldowns.value();

        if (resultSet.getObject("UseBookMenus") != null) {
            useBookMenus = resultSet.getBoolean("UseBookMenus");
        } else {
            useBookMenus = true;
            setDatabaseValue(uuid, "UseBookMenus", true);
        }

        if (resultSet.getObject("DismissEMStatusScreenMessage") != null) {
            dismissEMStatusScreenMessage = resultSet.getBoolean("DismissEMStatusScreenMessage");
        } else {
            dismissEMStatusScreenMessage = false;
            setDatabaseValue(uuid, "DismissEMStatusScreenMessage", false);
        }

        DungeonBossLockout storedDungeonLockout = readFromRow(uuid, resultSet, StoredValue.DUNGEON_BOSS_LOCKOUTS,
                LockoutCodec::decodeDungeonBossLockout, LockoutCodec::fromLegacyDungeonBossLockout).value();
        dungeonBossLockout = storedDungeonLockout == null ? new DungeonBossLockout() : storedDungeonLockout;
        // Clean up expired lockouts on load
        dungeonBossLockout.cleanupExpiredLockouts();

        com.magmaguy.elitemobs.quests.QuestLockout storedQuestLockout = readFromRow(uuid, resultSet,
                StoredValue.QUEST_LOCKOUTS, LockoutCodec::decodeQuestLockout, LockoutCodec::fromLegacyQuestLockout).value();
        questLockout = storedQuestLockout == null ? new com.magmaguy.elitemobs.quests.QuestLockout() : storedQuestLockout;
        // Clean up expired lockouts on load
        questLockout.cleanupExpiredLockouts();

        // Read skill XP values
        skillXP_ARMOR = resultSet.getLong("SkillXP_ARMOR");
        skillXP_SWORDS = resultSet.getLong("SkillXP_SWORDS");
        skillXP_AXES = resultSet.getLong("SkillXP_AXES");
        skillXP_BOWS = resultSet.getLong("SkillXP_BOWS");
        skillXP_CROSSBOWS = resultSet.getLong("SkillXP_CROSSBOWS");
        skillXP_TRIDENTS = resultSet.getLong("SkillXP_TRIDENTS");
        skillXP_HOES = resultSet.getLong("SkillXP_HOES");
        // Optional skill columns were introduced at different times. Read each one independently
        // so one missing column in an older schema cannot erase valid values from the others.
        skillXP_MACES = readOptionalSkillXp(resultSet, "SkillXP_MACES");
        skillXP_SPEARS = readOptionalSkillXp(resultSet, "SkillXP_SPEARS");
        skillXP_STAVES = readOptionalSkillXp(resultSet, "SkillXP_STAVES");
        skillXP_WANDS = readOptionalSkillXp(resultSet, "SkillXP_WANDS");

        // Read skill bonus selections
        String skillSelections = resultSet.getString("SkillBonusSelections");
        skillBonusSelections = (skillSelections != null) ? skillSelections : "{}";

        // Read gambling debt (cents column is source of truth; startup migration backfills it).
        gamblingDebtCents = resultSet.getLong("GamblingDebtCents");

        Logger.info("User " + uuid + " data successfully read!");
    }

    private static long readOptionalSkillXp(ResultSet resultSet, String columnName) {
        try {
            return resultSet.getLong(columnName);
        } catch (SQLException ignored) {
            // GenerateDatabase adds missing optional columns during the schema upgrade path.
            return 0;
        }
    }

    private void writeNewData(UUID uuid, String playerName) throws Exception {
        currencyCents = 0;
        score = 0;
        kills = 0;
        highestLevelKilled = 0;
        deaths = 0;
        questsCompleted = 0;
        // Initialize all skill XP to 0
        skillXP_ARMOR = 0;
        skillXP_SWORDS = 0;
        skillXP_AXES = 0;
        skillXP_BOWS = 0;
        skillXP_CROSSBOWS = 0;
        skillXP_TRIDENTS = 0;
        skillXP_HOES = 0;
        skillXP_MACES = 0;
        skillXP_SPEARS = 0;
        skillXP_STAVES = 0;
        skillXP_WANDS = 0;
        // Initialize skill bonus selections to empty
        skillBonusSelections = "{}";
        useBookMenus = true;
        dismissEMStatusScreenMessage = false;
        dungeonBossLockout = new DungeonBossLockout();
        questLockout = new com.magmaguy.elitemobs.quests.QuestLockout();
        // Initialize gambling debt to 0
        gamblingDebtCents = 0;
        PlayerDataRepository.insertNewPlayer(uuid, playerName);
        Logger.info("No player entry detected, generating new entry!");
    }

    private void scheduleBukkitInitialization(UUID uuid, Player sessionPlayer) {
        if (!MetadataHandler.PLUGIN.isEnabled()) return;
        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player != sessionPlayer || playerDataHashMap.get(uuid) != this) {
                if (playerDataHashMap.remove(uuid, this))
                    CombatLevelCalculator.invalidateOnlineCombatLevel();
                return;
            }
            for (Quest quest : new ArrayList<>(quests))
                if (quest instanceof CustomQuest customQuest && quest.isAccepted() && !quest.getQuestObjectives().isTurnedIn())
                    customQuest.applyTemporaryPermissions(player);
            if (playerQuestCooldowns != null)
                playerQuestCooldowns.startCooldowns(uuid);
            Bukkit.getPluginManager().callEvent(new PlayerDataLoadedEvent(player));
        });
    }

    public static class PlayerDataEvents implements Listener {
        @EventHandler(priority = EventPriority.LOWEST)
        public void onPlayerLogin(PlayerJoinEvent event) {
            UUID playerUuid = event.getPlayer().getUniqueId();
            Player sessionPlayer = event.getPlayer();
            synchronized (PlayerDataRepository.stateMonitor()) {
                loadingPlayers.remove(playerUuid);
                clearPlayerData(playerUuid);
            }
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (Bukkit.getPlayer(playerUuid) != sessionPlayer) return;
                    new PlayerData(playerUuid);
                }
            }.runTaskLater(MetadataHandler.PLUGIN, 20);
        }

        @EventHandler
        public void onPlayerLogout(PlayerQuitEvent event) {
            CombatLevelCalculator.invalidateOnlineCombatLevel();
            UUID playerUuid = event.getPlayer().getUniqueId();
            String playerName = event.getPlayer().getName();
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (Bukkit.getPlayer(playerUuid) != null) return;
                    clearPlayerData(playerUuid);
                    setDisplayName(playerUuid, playerName);
                }
            }.runTaskLater(MetadataHandler.PLUGIN, 20);
        }
    }

    private record DeferredDatabaseValue(Map<String, Object> values) {
    }

}
