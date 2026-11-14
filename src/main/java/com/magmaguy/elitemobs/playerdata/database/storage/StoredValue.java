package com.magmaguy.elitemobs.playerdata.database.storage;

/**
 * The four player-row values that used to be Java-serialized. Each keeps its legacy column, which is read once to
 * migrate a player and never written again, and gains a versioned JSON column that every write now targets.
 */
public enum StoredValue {
    QUESTS("QuestStatus", "QuestStatusJson", "quests"),
    QUEST_COOLDOWNS("PlayerQuestCooldowns", "PlayerQuestCooldownsJson", "quest cooldowns"),
    DUNGEON_BOSS_LOCKOUTS("DungeonBossLockouts", "DungeonBossLockoutsJson", "dungeon boss lockouts"),
    QUEST_LOCKOUTS("QuestLockouts", "QuestLockoutsJson", "quest lockouts");

    private final String legacyColumn;
    private final String jsonColumn;
    private final String description;

    StoredValue(String legacyColumn, String jsonColumn, String description) {
        this.legacyColumn = legacyColumn;
        this.jsonColumn = jsonColumn;
        this.description = description;
    }

    public String legacyColumn() {
        return legacyColumn;
    }

    public String jsonColumn() {
        return jsonColumn;
    }

    public String description() {
        return description;
    }
}
