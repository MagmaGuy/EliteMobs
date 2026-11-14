package com.magmaguy.elitemobs.playerdata.database.storage;

import com.google.gson.JsonParser;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfig;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.dungeons.DungeonBossLockout;
import com.magmaguy.elitemobs.mobconstructor.mobdata.aggressivemobs.EliteMobProperties;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestDto.LootEntryDto;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestDto.ObjectiveDto;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestDto.ObjectivesDto;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestDto.RewardDto;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.DynamicQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.QuestLockout;
import com.magmaguy.elitemobs.quests.objectives.*;
import com.magmaguy.elitemobs.quests.playercooldowns.PlayerQuestCooldowns;
import com.magmaguy.elitemobs.quests.playercooldowns.QuestCooldown;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** Each stored value goes DTO, JSON, DTO, runtime object and back to the same DTO. */
class PlayerDataJsonRoundTripTest {
    private static final UUID PLAYER = UUID.fromString("5f1c2b9e-1111-4a2b-9c3d-000000000001");
    private MockedStatic<CustomQuestsConfig> customQuestsConfig;
    private MockedStatic<EliteMobProperties> eliteMobProperties;

    @BeforeEach
    void loadContent() {
        HashMap<String, CustomQuestsConfigFields> quests = new HashMap<>();
        quests.put("frost_errand.yml", new CustomQuestsConfigFields("frost_errand.yml", true));
        quests.put("goblin_trouble.yml", new CustomQuestsConfigFields("goblin_trouble.yml", true));
        customQuestsConfig = mockStatic(CustomQuestsConfig.class);
        customQuestsConfig.when(CustomQuestsConfig::getCustomQuests).thenReturn(quests);
        EliteMobProperties zombie = mock(EliteMobProperties.class);
        when(zombie.getName(anyInt())).thenReturn("Level 12 Zombie");
        eliteMobProperties = mockStatic(EliteMobProperties.class);
        eliteMobProperties.when(() -> EliteMobProperties.getPluginData(EntityType.ZOMBIE)).thenReturn(zombie);
    }

    @AfterEach
    void unloadContent() {
        eliteMobProperties.close();
        customQuestsConfig.close();
    }

    @Test
    void customQuestMidProgressKeepsEveryObjective() throws Exception {
        QuestDto stored = new QuestDto(QuestDto.CUSTOM, id(1), PLAYER, "&bThe Frost Errand", "quartermaster.yml", "",
                5, true, "frost_errand.yml",
                new ObjectivesDto(id(11), false, false, false, List.of(
                        objective(ObjectiveDto.CUSTOM_KILL, 1, 3, false, "Frost Giant", "frost_giant.yml", null, null,
                                null, null, null, null, null, null, null),
                        objective(ObjectiveDto.FETCH, 2, 5, false, "Frost Shard", null, null, null, "frost_shard.yml",
                                true, null, null, null, null, null),
                        objective(ObjectiveDto.DIALOG, 1, 1, true, "Quartermaster", null, null, null, null, null,
                                "quartermaster.yml", "the frozen camp", List.of("Welcome back.", "Bring me the shards."),
                                null, null),
                        objective(ObjectiveDto.ARENA, 0, 1, false, "Ice Pit", null, null, null, null, null, null, null,
                                null, "ice_pit_arena.yml", null))),
                new RewardDto(RewardDto.FROM_CONFIG, 50, PLAYER, false, "frost_errand.yml", null));

        Quest quest = roundTrip(stored);

        CustomQuest custom = assertInstanceOf(CustomQuest.class, quest);
        assertEquals("frost_errand.yml", custom.getConfigurationFilename());
        assertNotNull(custom.getCustomQuestsConfigFields());
        assertEquals(id(1), quest.getQuestID());
        assertEquals(PLAYER, quest.getPlayerUUID());
        assertTrue(quest.isAccepted());
        assertEquals("quartermaster.yml", quest.getQuestGiver());
        assertSame(quest, quest.getQuestObjectives().getQuest());
        List<Objective> objectives = quest.getQuestObjectives().getObjectives();
        assertInstanceOf(CustomKillObjective.class, objectives.get(0));
        assertEquals(1, objectives.get(0).getCurrentAmount());
        assertEquals(3, objectives.get(0).getTargetAmount());
        CustomFetchObjective fetch = assertInstanceOf(CustomFetchObjective.class, objectives.get(1));
        assertEquals(2, fetch.getCurrentAmount());
        assertTrue(fetch.isReadyToPickUp());
        DialogObjective dialog = assertInstanceOf(DialogObjective.class, objectives.get(2));
        assertTrue(dialog.isObjectiveCompleted());
        assertEquals(List.of("Welcome back.", "Bring me the shards."), dialog.getDialog());
        ArenaObjective arena = assertInstanceOf(ArenaObjective.class, objectives.get(3));
        assertEquals("ice_pit_arena.yml", arena.getArenaFilename());
        assertEquals(50, quest.getQuestObjectives().getQuestReward().getRewardLevel());
        assertFalse(quest.getQuestObjectives().isOver());
    }

    @Test
    void dynamicKillQuestKeepsItsRolledReward() throws Exception {
        QuestDto stored = new QuestDto(QuestDto.DYNAMIC, id(2), PLAYER, "Kill 12 Level 12 Zombie", "", "", 12, true,
                null,
                new ObjectivesDto(id(12), false, false, false, List.of(
                        objective(ObjectiveDto.DYNAMIC_KILL, 4, 12, false, "Level 12 Zombie", null, "ZOMBIE", 12,
                                null, null, null, null, null, null, null))),
                new RewardDto(RewardDto.STORED, 12, PLAYER, true, null, List.of(
                        new LootEntryDto(LootEntryDto.CURRENCY, 1.0, 1, "", -1, 1, 72, null))));

        Quest quest = roundTrip(stored);

        assertInstanceOf(DynamicQuest.class, quest);
        DynamicKillObjective kill = assertInstanceOf(DynamicKillObjective.class,
                quest.getQuestObjectives().getObjectives().get(0));
        assertEquals(EntityType.ZOMBIE, kill.getEntityType());
        assertEquals(12, kill.getMinMobLevel());
        assertEquals(4, kill.getCurrentAmount());
        assertTrue(quest.getQuestObjectives().getQuestReward().isProceduralReward());
        assertEquals(1, quest.getQuestObjectives().getQuestReward().getCustomLootTable().getEntries().size());
    }

    @Test
    void completedQuestStaysWaitingForTurnIn() throws Exception {
        QuestDto stored = new QuestDto(QuestDto.CUSTOM, id(3), PLAYER, "Goblin Trouble", "guard_captain.yml",
                "mayor.yml", 3, true, "goblin_trouble.yml",
                new ObjectivesDto(id(13), true, false, false, List.of(
                        objective(ObjectiveDto.CUSTOM_KILL, 2, 2, true, "Goblin Chief", "goblin_chief.yml", null, null,
                                null, null, null, null, null, null, null))),
                new RewardDto(RewardDto.FROM_CONFIG, 30, PLAYER, false, "goblin_trouble.yml", null));

        Quest quest = roundTrip(stored);

        assertTrue(quest.getQuestObjectives().isCompletionRecorded());
        assertTrue(quest.getQuestObjectives().isOver());
        assertFalse(quest.getQuestObjectives().isTurnedIn());
        assertEquals("mayor.yml", quest.getStoredQuestTaker());
    }

    @Test
    void questWhoseFileIsGoneIsKeptVerbatim() throws Exception {
        String json = "{\"v\":1,\"quests\":[{\"type\":\"custom\",\"id\":\"" + id(4) + "\",\"player\":\"" + PLAYER
                + "\",\"name\":\"Removed\",\"giver\":\"npc.yml\",\"taker\":\"\",\"level\":2,\"accepted\":true,"
                + "\"config\":\"removed_quest.yml\",\"objectives\":{\"id\":\"" + id(14) + "\",\"over\":false,"
                + "\"forceOver\":false,\"turnedIn\":false,\"list\":[]},\"reward\":{\"source\":\"config\",\"level\":20,"
                + "\"player\":\"" + PLAYER + "\",\"procedural\":false,\"config\":\"removed_quest.yml\"},"
                + "\"futureField\":\"kept\"}]}";

        QuestStatusCodec.Decoded decoded = QuestStatusCodec.decode(json);

        assertTrue(decoded.quests().isEmpty());
        assertEquals(1, decoded.unresolved().size());
        assertTrue(decoded.skipped().get(0).contains("removed_quest.yml"));
        assertEquals(JsonParser.parseString(json), JsonParser.parseString(
                QuestStatusCodec.encode(decoded.quests(), decoded.unresolved())));
    }

    @Test
    void cooldownsRoundTrip() throws Exception {
        CooldownsDto stored = new CooldownsDto(List.of(
                new CooldownsDto.CooldownDto("elitequest.lockout.timed", false, 4102444800000L),
                new CooldownsDto.CooldownDto("elitequest.lockout.permanent", true, 0L)));

        CooldownsDto reparsed = CooldownsDto.fromJson(stored.toJson());
        assertEquals(stored, reparsed);
        PlayerQuestCooldowns cooldowns = CooldownCodec.toRuntime(reparsed);
        QuestCooldown timed = cooldowns.getQuestCooldowns().get(0);
        assertEquals("elitequest.lockout.timed", timed.getPermission());
        assertEquals(4102444800000L, timed.getTargetUnixTime());
        assertTrue(cooldowns.getQuestCooldowns().get(1).isPermanent());
        assertEquals(stored, CooldownCodec.toDto(cooldowns));
    }

    @Test
    void lockoutsRoundTrip() throws Exception {
        Map<String, Long> lockouts = new LinkedHashMap<>();
        lockouts.put("ice_dragon.yml:120,64,-40", 4102444800000L);
        lockouts.put("frost_giant.yml:5,70,9", 4102448400000L);
        String json = LockoutCodec.encode(lockouts);
        assertEquals(new LockoutsDto(lockouts), LockoutsDto.fromJson(json));

        DungeonBossLockout dungeon = LockoutCodec.decodeDungeonBossLockout(json);
        assertEquals(lockouts, dungeon.getLockouts());
        QuestLockout quest = LockoutCodec.decodeQuestLockout(LockoutCodec.encode(Map.of("daily_hunt.yml", 4102444800000L)));
        assertEquals(Map.of("daily_hunt.yml", 4102444800000L), quest.getLockouts());
        assertEquals(json, LockoutCodec.encode(dungeon.getLockouts()));
    }

    @Test
    void storedJsonIsAsciiAndKeepsOtherCharacters() throws Exception {
        Map<String, Long> lockouts = Map.of("§cdragon 日本 🐉.yml", 4102444800000L);
        String json = LockoutCodec.encode(lockouts);

        assertTrue(json.chars().allMatch(c -> c < 0x80), json);
        assertEquals(lockouts, LockoutCodec.decodeQuestLockout(json).getLockouts());
    }

    private static Quest roundTrip(QuestDto stored) throws Exception {
        String json = QuestStatusCodec.encode(List.of(), List.of(stored.toJson()));
        QuestStatusCodec.Decoded decoded = QuestStatusCodec.decode(json);
        assertEquals(List.of(), decoded.skipped());
        assertEquals(1, decoded.quests().size());
        assertEquals(stored, QuestDto.fromJson(stored.toJson()));
        Quest quest = decoded.quests().get(0);
        assertEquals(stored, QuestMapper.toDto(quest));
        assertEquals(json, QuestStatusCodec.encode(decoded.quests(), decoded.unresolved()));
        return quest;
    }

    private static ObjectiveDto objective(String type, int current, int target, boolean completed, String name,
                                          String boss, String entity, Integer minLevel, String item,
                                          Boolean readyToPickUp, String npc, String location, List<String> dialog,
                                          String arena, String classId) {
        return new ObjectiveDto(type, current, target, completed, name, boss, entity, minLevel, item, readyToPickUp,
                npc, location, dialog, arena, classId);
    }

    private static UUID id(int n) {
        return new UUID(0x0a00000000004000L, 0x8000000000000000L | n);
    }
}
