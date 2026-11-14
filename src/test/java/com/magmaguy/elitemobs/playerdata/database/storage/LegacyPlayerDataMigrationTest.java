package com.magmaguy.elitemobs.playerdata.database.storage;

import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfig;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.dungeons.DungeonBossLockout;
import com.magmaguy.elitemobs.mobconstructor.mobdata.aggressivemobs.EliteMobProperties;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.DynamicQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.QuestLockout;
import com.magmaguy.elitemobs.quests.objectives.*;
import com.magmaguy.elitemobs.quests.playercooldowns.PlayerQuestCooldowns;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockito.MockedStatic;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/**
 * Reads values written by the public 10.9.14 classes (see src/test/resources/playerdata/legacy-10.9.14) through the
 * filtered legacy reader and the JSON conversion.
 */
class LegacyPlayerDataMigrationTest {
    private MockedStatic<CustomQuestsConfig> customQuestsConfig;
    private MockedStatic<EliteMobProperties> eliteMobProperties;
    private final HashMap<String, CustomQuestsConfigFields> loadedQuests = new HashMap<>();
    private final Map<EntityType, EliteMobProperties> loadedMobs = new EnumMap<>(EntityType.class);

    @BeforeEach
    void mockContent() {
        customQuestsConfig = mockStatic(CustomQuestsConfig.class);
        customQuestsConfig.when(CustomQuestsConfig::getCustomQuests).thenReturn(loadedQuests);
        eliteMobProperties = mockStatic(EliteMobProperties.class);
        eliteMobProperties.when(() -> EliteMobProperties.getPluginData(any(EntityType.class)))
                .thenAnswer(call -> loadedMobs.get(call.<EntityType>getArgument(0)));
    }

    @AfterEach
    void unmockContent() {
        eliteMobProperties.close();
        customQuestsConfig.close();
        if (MockBukkit.isMocked()) MockBukkit.unmock();
    }

    @Test
    void legacyQuestListMigratesWithProgress() {
        loadAllContent();
        StoredValueReader.Outcome<QuestStatusCodec.Decoded> outcome = readQuests(fixture("quest-status.b64"));

        assertFalse(outcome.failed(), outcome.failure());
        assertNotNull(outcome.migratedJson());
        List<Quest> quests = outcome.value().quests();
        assertEquals(3, quests.size());

        CustomQuest errand = assertInstanceOf(CustomQuest.class, quests.get(0));
        assertEquals(UUID.fromString("0a000000-0000-4000-8000-000000000001"), errand.getQuestID());
        assertEquals("frost_errand.yml", errand.getConfigurationFilename());
        assertEquals("quartermaster.yml", errand.getQuestGiver());
        assertTrue(errand.isAccepted());
        assertEquals(5, errand.getQuestLevel());
        List<Objective> objectives = errand.getQuestObjectives().getObjectives();
        assertEquals(5, objectives.size());
        assertInstanceOf(CustomKillObjective.class, objectives.get(0));
        assertEquals(1, objectives.get(0).getCurrentAmount());
        CustomFetchObjective fetch = assertInstanceOf(CustomFetchObjective.class, objectives.get(1));
        assertEquals(2, fetch.getCurrentAmount());
        assertEquals(5, fetch.getTargetAmount());
        assertTrue(fetch.isReadyToPickUp());
        assertTrue(assertInstanceOf(DialogObjective.class, objectives.get(2)).isObjectiveCompleted());
        assertEquals("ice_pit_arena.yml", assertInstanceOf(ArenaObjective.class, objectives.get(3)).getArenaFilename());
        assertEquals("ranger", assertInstanceOf(ClassUnlockObjective.class, objectives.get(4)).getClassId());
        assertEquals(50, errand.getQuestObjectives().getQuestReward().getRewardLevel());

        DynamicQuest hunt = assertInstanceOf(DynamicQuest.class, quests.get(1));
        DynamicKillObjective kill = assertInstanceOf(DynamicKillObjective.class, hunt.getQuestObjectives().getObjectives().get(0));
        assertEquals(EntityType.ZOMBIE, kill.getEntityType());
        assertEquals(4, kill.getCurrentAmount());
        assertEquals(12, kill.getTargetAmount());
        assertTrue(hunt.getQuestObjectives().getQuestReward().isProceduralReward());

        CustomQuest done = assertInstanceOf(CustomQuest.class, quests.get(2));
        assertTrue(done.getQuestObjectives().isCompletionRecorded());
        assertFalse(done.getQuestObjectives().isTurnedIn());
        assertEquals("mayor.yml", done.getStoredQuestTaker());

        // Reading the stored JSON back gives the same document.
        assertEquals(outcome.migratedJson(), QuestStatusCodec.encode(quests, outcome.value().unresolved()));
    }

    @Test
    void legacyQuestsWhoseContentIsGoneAreKeptInTheJson() throws Exception {
        StoredValueReader.Outcome<QuestStatusCodec.Decoded> outcome = readQuests(fixture("quest-status.b64"));

        assertFalse(outcome.failed(), outcome.failure());
        assertTrue(outcome.value().quests().isEmpty());
        assertEquals(3, outcome.value().unresolved().size());
        assertEquals(3, outcome.value().skipped().size());

        // Once the content is back, the preserved records load.
        loadAllContent();
        assertEquals(3, QuestStatusCodec.decode(outcome.migratedJson()).quests().size());
    }

    @Test
    void legacyDynamicQuestWithUnreadableItemKeepsItsCurrency() {
        MockBukkit.mock();
        loadAllContent();
        StoredValueReader.Outcome<QuestStatusCodec.Decoded> outcome = readQuests(fixture("quest-status-item-reward.b64"));

        assertFalse(outcome.failed(), outcome.failure());
        Quest quest = outcome.value().quests().get(0);
        assertTrue(quest.getQuestObjectives().isCompletionRecorded());
        assertFalse(quest.getQuestObjectives().getQuestReward().isProceduralReward());
        // The 10.9.14 item entry held no readable item; only its currency entry is rebuilt.
        assertEquals(1, quest.getQuestObjectives().getQuestReward().getCustomLootTable().getEntries().size());
    }

    @Test
    void legacyCooldownsAndLockoutsMigrate() {
        StoredValueReader.Outcome<PlayerQuestCooldowns> cooldowns = StoredValueReader.read(StoredValue.QUEST_COOLDOWNS,
                null, fixture("player-quest-cooldowns.b64"), CooldownCodec::decode, CooldownCodec::fromLegacy);
        assertFalse(cooldowns.failed(), cooldowns.failure());
        assertEquals(2, cooldowns.value().getQuestCooldowns().size());
        assertEquals("elitequest.lockout.timed", cooldowns.value().getQuestCooldowns().get(0).getPermission());
        assertEquals(4102444800000L, cooldowns.value().getQuestCooldowns().get(0).getTargetUnixTime());
        assertFalse(cooldowns.value().getQuestCooldowns().get(0).isPermanent());
        assertTrue(cooldowns.value().getQuestCooldowns().get(1).isPermanent());

        StoredValueReader.Outcome<DungeonBossLockout> dungeon = StoredValueReader.read(StoredValue.DUNGEON_BOSS_LOCKOUTS,
                null, fixture("dungeon-boss-lockouts.b64"), LockoutCodec::decodeDungeonBossLockout,
                LockoutCodec::fromLegacyDungeonBossLockout);
        assertFalse(dungeon.failed(), dungeon.failure());
        assertEquals(Map.of("ice_dragon.yml:120,64,-40", 4102444800000L, "frost_giant.yml:5,70,9", 4102448400000L),
                dungeon.value().getLockouts());

        StoredValueReader.Outcome<QuestLockout> quest = StoredValueReader.read(StoredValue.QUEST_LOCKOUTS, null,
                fixture("quest-lockouts.b64"), LockoutCodec::decodeQuestLockout, LockoutCodec::fromLegacyQuestLockout);
        assertFalse(quest.failed(), quest.failure());
        assertEquals(Map.of("daily_hunt.yml", 4102444800000L), quest.value().getLockouts());
    }

    @Test
    void jsonColumnWinsOverLegacyColumn() {
        String json = CooldownCodec.encode(PlayerQuestCooldowns.initializePlayer());
        StoredValueReader.Outcome<PlayerQuestCooldowns> outcome = StoredValueReader.read(StoredValue.QUEST_COOLDOWNS,
                json, fixture("player-quest-cooldowns.b64"), CooldownCodec::decode, CooldownCodec::fromLegacy);
        assertFalse(outcome.failed());
        assertNull(outcome.migratedJson());
        assertTrue(outcome.value().getQuestCooldowns().isEmpty());
    }

    @Test
    void classOutsideTheAllowListIsRejected() throws Exception {
        String date = serialize(new ArrayList<>(List.of(new Date(0))));
        StoredValueException rejected = assertThrows(StoredValueException.class, () -> LegacyObjectReader.read(date));
        assertTrue(rejected.getMessage().contains("java.util.Date"), rejected.getMessage());

        StoredValueReader.Outcome<QuestStatusCodec.Decoded> outcome = readQuests(date);
        assertTrue(outcome.failed());
        assertNull(outcome.value());
        assertNull(outcome.migratedJson());
        assertTrue(outcome.failure().contains("QuestStatus"), outcome.failure());
    }

    @Test
    void corruptLegacyBlobIsLeftAsItWas() {
        String stored = fixture("quest-status.b64");
        String corrupt = stored.substring(0, (stored.length() / 2) & ~3);
        String before = new String(corrupt);

        StoredValueReader.Outcome<QuestStatusCodec.Decoded> outcome = readQuests(corrupt);

        assertTrue(outcome.failed());
        assertNull(outcome.value());
        // Nothing to write: the caller stores JSON only from migratedJson.
        assertNull(outcome.migratedJson());
        assertEquals(before, corrupt);
        assertTrue(outcome.failure().contains("legacy column QuestStatus"), outcome.failure());

        StoredValueReader.Outcome<QuestStatusCodec.Decoded> notBase64 = readQuests("%%% not base64 %%%");
        assertTrue(notBase64.failed());
        assertNull(notBase64.migratedJson());
    }

    @Test
    void corruptJsonIsNotReplacedByTheLegacyValue() {
        StoredValueReader.Outcome<PlayerQuestCooldowns> outcome = StoredValueReader.read(StoredValue.QUEST_COOLDOWNS,
                "{\"v\":1,\"cooldowns\":[", fixture("player-quest-cooldowns.b64"), CooldownCodec::decode,
                CooldownCodec::fromLegacy);
        assertTrue(outcome.failed());
        assertNull(outcome.value());
        assertNull(outcome.migratedJson());
        assertTrue(outcome.failure().contains("PlayerQuestCooldownsJson"), outcome.failure());

        StoredValueReader.Outcome<PlayerQuestCooldowns> newer = StoredValueReader.read(StoredValue.QUEST_COOLDOWNS,
                "{\"v\":2,\"cooldowns\":[]}", null, CooldownCodec::decode, CooldownCodec::fromLegacy);
        assertTrue(newer.failed());
        assertNull(newer.migratedJson());
    }

    @Test
    void legacyValueOfTheWrongTypeFails() {
        StoredValueReader.Outcome<QuestStatusCodec.Decoded> outcome = readQuests(fixture("quest-lockouts.b64"));
        assertTrue(outcome.failed());
        assertNull(outcome.migratedJson());
    }

    private void loadAllContent() {
        loadedQuests.put("frost_errand.yml", new CustomQuestsConfigFields("frost_errand.yml", true));
        loadedQuests.put("goblin_trouble.yml", new CustomQuestsConfigFields("goblin_trouble.yml", true));
        loadedMobs.put(EntityType.ZOMBIE, mobNamed("Level 12 Zombie"));
        loadedMobs.put(EntityType.SKELETON, mobNamed("Level 20 Skeleton"));
    }

    private static EliteMobProperties mobNamed(String name) {
        EliteMobProperties properties = mock(EliteMobProperties.class);
        when(properties.getName(anyInt())).thenReturn(name);
        return properties;
    }

    private static StoredValueReader.Outcome<QuestStatusCodec.Decoded> readQuests(String legacy) {
        return StoredValueReader.read(StoredValue.QUESTS, null, legacy, QuestStatusCodec::decode,
                QuestStatusCodec::fromLegacy);
    }

    private static String fixture(String name) {
        try (InputStream input = LegacyPlayerDataMigrationTest.class
                .getResourceAsStream("/playerdata/legacy-10.9.14/" + name)) {
            assertNotNull(input, name);
            return new String(input.readAllBytes(), StandardCharsets.US_ASCII).trim();
        } catch (IOException failure) {
            throw new AssertionError(failure);
        }
    }

    private static String serialize(Object value) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(value);
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }
}
