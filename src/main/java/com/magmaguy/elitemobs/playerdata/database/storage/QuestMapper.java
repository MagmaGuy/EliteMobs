package com.magmaguy.elitemobs.playerdata.database.storage;

import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfig;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.items.customloottable.CurrencyCustomLootEntry;
import com.magmaguy.elitemobs.items.customloottable.CustomLootEntry;
import com.magmaguy.elitemobs.items.customloottable.CustomLootTable;
import com.magmaguy.elitemobs.items.customloottable.EliteCustomLootEntry;
import com.magmaguy.elitemobs.items.customloottable.ItemStackCustomLootEntry;
import com.magmaguy.elitemobs.mobconstructor.mobdata.aggressivemobs.EliteMobProperties;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestDto.LootEntryDto;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestDto.ObjectiveDto;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestDto.ObjectivesDto;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestDto.RewardDto;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.DynamicQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.objectives.*;
import com.magmaguy.elitemobs.quests.rewards.QuestReward;
import com.magmaguy.elitemobs.quests.rewards.QuestRewardOffer;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig.Difficulty;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.List;

/**
 * Maps quests to {@link QuestDto} and back. Saving reads only the quest objects, never configuration. Loading
 * rebuilds through the quest classes' persistence methods and looks up the quest file, the custom reward table and
 * the dynamic objective's mob settings, which are the content a saved quest depends on.
 */
public final class QuestMapper {
    private QuestMapper() {
    }

    public static QuestDto toDto(Quest quest) {
        String type;
        String config = null;
        if (quest.getClass() == CustomQuest.class) {
            type = QuestDto.CUSTOM;
            config = ((CustomQuest) quest).getConfigurationFilename();
        } else if (quest.getClass() == DynamicQuest.class) {
            type = QuestDto.DYNAMIC;
        } else throw new IllegalArgumentException("quest type " + quest.getClass().getName() + " cannot be saved");
        QuestObjectives objectives = quest.getQuestObjectives();
        if (objectives == null) throw new IllegalArgumentException("quest " + quest.getQuestID() + " has no objectives");
        List<ObjectiveDto> list = null;
        if (objectives.getObjectives() != null) {
            list = new ArrayList<>(objectives.getObjectives().size());
            for (Objective objective : objectives.getObjectives()) list.add(objectiveDto(objective));
        }
        return new QuestDto(type, quest.getQuestID(), quest.getPlayerUUID(), quest.getQuestName(),
                quest.getQuestGiver(), quest.getStoredQuestTaker(), quest.getQuestLevel(), quest.isAccepted(), config,
                new ObjectivesDto(objectives.getUuid(), objectives.isCompletionRecorded(), objectives.isForceOver(),
                        objectives.isTurnedIn(), list),
                rewardDto(quest, objectives.getQuestReward()));
    }

    private static ObjectiveDto objectiveDto(Objective objective) {
        if (objective == null) return null;
        int current = objective.getCurrentAmount();
        int target = objective.getTargetAmount();
        boolean completed = objective.isObjectiveCompleted();
        String name = ObjectiveRestoration.storedName(objective);
        Class<?> type = objective.getClass();
        if (type == CustomKillObjective.class)
            return new ObjectiveDto(ObjectiveDto.CUSTOM_KILL, current, target, completed, name,
                    ((CustomKillObjective) objective).getCustomBossFilename(),
                    null, null, null, null, null, null, null, null, null);
        if (type == DynamicKillObjective.class) {
            DynamicKillObjective kill = (DynamicKillObjective) objective;
            return new ObjectiveDto(ObjectiveDto.DYNAMIC_KILL, current, target, completed, name, null,
                    kill.getEntityType() == null ? null : kill.getEntityType().name(), kill.getMinMobLevel(),
                    null, null, null, null, null, null, null);
        }
        if (type == CustomFetchObjective.class) {
            CustomFetchObjective fetch = (CustomFetchObjective) objective;
            return new ObjectiveDto(ObjectiveDto.FETCH, current, target, completed, name, null, null, null,
                    fetch.getKey(), fetch.isReadyToPickUp(), null, null, null, null, null);
        }
        if (type == DialogObjective.class) {
            DialogObjective dialog = (DialogObjective) objective;
            return new ObjectiveDto(ObjectiveDto.DIALOG, current, target, completed, name, null, null, null, null,
                    null, dialog.getNpcFilename(), dialog.getTargetLocation(),
                    dialog.getDialog() == null ? null : new ArrayList<>(dialog.getDialog()), null, null);
        }
        if (type == ArenaObjective.class)
            return new ObjectiveDto(ObjectiveDto.ARENA, current, target, completed, name, null, null, null, null,
                    null, null, null, null, ((ArenaObjective) objective).getArenaFilename(), null);
        if (type == ClassUnlockObjective.class) {
            ClassUnlockObjective unlock = (ClassUnlockObjective) objective;
            return new ObjectiveDto(ObjectiveDto.CLASS_UNLOCK, current, target, completed, name, null, null, null,
                    null, null, unlock.getNpcFilename(), null, null, null, unlock.getClassId());
        }
        throw new IllegalArgumentException("objective type " + type.getName() + " cannot be saved");
    }

    private static RewardDto rewardDto(Quest quest, QuestReward reward) {
        if (reward == null) return null;
        // A custom quest's reward is its quest file's reward list; the file name is the whole reference.
        if (quest instanceof CustomQuest customQuest)
            return new RewardDto(RewardDto.FROM_CONFIG, reward.getRewardLevel(), reward.getPlayerUUID(),
                    reward.isProceduralReward(), customQuest.getConfigurationFilename(), null, pendingOffer(customQuest, reward));
        CustomLootTable table = reward.getCustomLootTable();
        List<LootEntryDto> entries = null;
        if (table != null) {
            entries = new ArrayList<>(table.getEntries().size());
            for (CustomLootEntry entry : table.getEntries()) entries.add(lootEntryDto(entry));
        }
        return new RewardDto(RewardDto.STORED, reward.getRewardLevel(), reward.getPlayerUUID(),
                reward.isProceduralReward(), null, entries);
    }

    private static QuestDto.PendingOffer pendingOffer(CustomQuest quest, QuestReward reward) {
        if (reward.getOffer() == null) return null;
        var snapshot = reward.getOffer().snapshot(reward.getCustomLootTable());
        return new QuestDto.PendingOffer(offerDefinition(quest.getCustomQuestsConfigFields(), reward.getCustomLootTable()),
                snapshot.level(), snapshot.difficulty().name(), snapshot.picks(),
                snapshot.items().stream().map(ItemStackText::toText).toList());
    }

    // A changed definition or a different set of installed models must never bind saved stacks to other entries.
    private static String offerDefinition(CustomQuestsConfigFields fields, CustomLootTable table) {
        String identity = fields.getFilename() + "|" + fields.getCustomRewardsList() + "|" + fields.getClassLootRank()
                + "|" + fields.getClassLootDifficulty() + "|" + table.getRewardChoices();
        // Keep the original fingerprint for quests whose picks were always guaranteed.
        if (table.getRewardChoiceChance() != 1) identity += "|" + table.getRewardChoiceChance();
        var names = java.util.stream.Stream.concat(table.getEntries().stream(), table.getChoices().stream())
                .map(e -> e instanceof EliteCustomLootEntry custom
                        ? custom.getFilename() : e.getClass().getSimpleName()).toList();
        return java.util.UUID.nameUUIDFromBytes((identity + names).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    private static LootEntryDto lootEntryDto(CustomLootEntry entry) {
        if (entry != null && entry.getClass() == CurrencyCustomLootEntry.class)
            return new LootEntryDto(LootEntryDto.CURRENCY, entry.getChance(), entry.getAmount(), entry.getPermission(),
                    entry.getWave(), entry.getItemLevel(), ((CurrencyCustomLootEntry) entry).getCurrencyAmount(), null);
        // Dynamic quests from before 10.0.4 carried a fixed item reward.
        if (entry != null && entry.getClass() == ItemStackCustomLootEntry.class)
            return new LootEntryDto(LootEntryDto.ITEM, entry.getChance(), entry.getAmount(), entry.getPermission(),
                    entry.getWave(), entry.getItemLevel(), null,
                    ItemStackText.toText(((ItemStackCustomLootEntry) entry).generateItemStack()));
        throw new IllegalArgumentException("reward entry " + (entry == null ? "null" : entry.getClass().getName())
                + " cannot be saved for a dynamic quest");
    }

    /** Rebuilds a saved quest. Content that no longer exists throws {@link MissingContentException}. */
    public static Quest toRuntime(QuestDto dto) throws MissingContentException {
        if (dto.id() == null) throw new IllegalArgumentException("quest without an ID");
        CustomQuestsConfigFields fields = null;
        if (QuestDto.CUSTOM.equals(dto.type())) fields = questFile(dto.config());
        List<Objective> objectives = null;
        if (dto.objectives().list() != null) {
            objectives = new ArrayList<>(dto.objectives().list().size());
            for (ObjectiveDto objective : dto.objectives().list())
                objectives.add(objective == null ? null : toObjective(objective, dto.level()));
        }
        QuestReward reward = dto.reward() == null ? null : toReward(dto.reward());
        QuestObjectives questObjectives = QuestObjectives.restore(dto.objectives().id(), objectives, reward,
                dto.objectives().over(), dto.objectives().turnedIn(), dto.objectives().forceOver());
        Quest quest = fields != null
                ? CustomQuest.restore(dto.player(), dto.id(), fields, questObjectives, dto.level(), dto.name())
                : DynamicQuest.restore(dto.player(), dto.id(), questObjectives, dto.level(), dto.name());
        quest.setQuestGiver(dto.giver());
        quest.setQuestTaker(dto.taker());
        quest.setAccepted(dto.accepted());
        return quest;
    }

    private static CustomQuestsConfigFields questFile(String filename) throws MissingContentException {
        CustomQuestsConfigFields fields = CustomQuestsConfig.getCustomQuests().get(filename);
        if (fields == null) throw new MissingContentException("quest file " + filename + " is not loaded");
        return fields;
    }

    private static Objective toObjective(ObjectiveDto dto, int questLevel) throws MissingContentException {
        Objective objective = switch (dto.type()) {
            case ObjectiveDto.CUSTOM_KILL -> new CustomKillObjective(dto.boss(), dto.target(), questLevel);
            case ObjectiveDto.DYNAMIC_KILL -> dynamicKill(dto);
            case ObjectiveDto.FETCH -> {
                CustomFetchObjective fetch = new CustomFetchObjective(dto.target(), dto.name(), dto.item());
                fetch.setReadyToPickUp(dto.readyToPickUp());
                yield fetch;
            }
            case ObjectiveDto.DIALOG -> new DialogObjective(dto.npc(), dto.name(), dto.location(),
                    dto.dialog() == null ? null : new ArrayList<>(dto.dialog()));
            case ObjectiveDto.ARENA -> ObjectiveRestoration.arena(dto.name(), dto.arena());
            case ObjectiveDto.CLASS_UNLOCK -> new ClassUnlockObjective(dto.classId(), dto.name(), dto.npc());
            default -> throw new IllegalArgumentException("unknown objective type " + dto.type());
        };
        objective.setObjectiveName(dto.name());
        ObjectiveRestoration.restoreProgress(objective, dto.current(), dto.target(), dto.completed());
        return objective;
    }

    private static DynamicKillObjective dynamicKill(ObjectiveDto dto) throws MissingContentException {
        EntityType entityType;
        try {
            entityType = EntityType.valueOf(dto.entity());
        } catch (IllegalArgumentException unknown) {
            throw new MissingContentException("entity type " + dto.entity() + " does not exist on this server");
        }
        if (EliteMobProperties.getPluginData(entityType) == null)
            throw new MissingContentException("entity type " + dto.entity() + " has no elite mob settings");
        return new DynamicKillObjective(dto.target(), entityType, dto.minLevel());
    }

    private static QuestReward toReward(RewardDto dto) throws MissingContentException {
        CustomLootTable table = null;
        if (RewardDto.FROM_CONFIG.equals(dto.source())) {
            table = new CustomLootTable(questFile(dto.config()));
        } else if (dto.entries() != null) {
            table = new CustomLootTable();
            for (LootEntryDto entry : dto.entries()) {
                if (LootEntryDto.CURRENCY.equals(entry.kind())) table.generateCurrencyEntry(entry.currency());
                else if (entry.item() != null) table.generateEliteEntry(ItemStackText.fromText(entry.item()));
                // An item entry whose item could not be read gave nothing before and is left out.
                else continue;
                CustomLootEntry restored = table.getEntries().get(table.getEntries().size() - 1);
                restored.setChance(entry.chance());
                restored.setAmount(entry.amount());
                restored.setPermission(entry.permission());
                restored.setWave(entry.wave());
                restored.setItemLevel(entry.itemLevel());
            }
        }
        var reward = QuestReward.restore(dto.level(), dto.player(), table, dto.procedural());
        if (reward.hasChoices() && dto.pending() != null && RewardDto.FROM_CONFIG.equals(dto.source())) {
            var fields = questFile(dto.config());
            var pending = dto.pending();
            if (pending.definition().equals(offerDefinition(fields, table))) {
                reward.restoreOffer(fields, new QuestRewardOffer.Snapshot(pending.level(), Difficulty.valueOf(pending.difficulty()),
                        pending.picks() == null ? table.getRewardChoices() : pending.picks(),
                        pending.items().stream().map(text -> text == null ? null : ItemStackText.fromText(text)).toList()));
            }
        }
        return reward;
    }
}
