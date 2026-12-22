package com.magmaguy.elitemobs.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class QuestTurnInObjectiveFormatTest {

    @Test
    void defaultTurnInObjectiveHasNoStrayProgressDigit() {
        assertEquals("&aTalk to $npcName", QuestsConfig.DEFAULT_QUEST_TURN_IN_OBJECTIVE);
    }

    @Test
    void repairsTheLegacyValueAlreadySavedInQuestsYaml() {
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("questTurnInObjective", "&a2Talk to $npcName");

        QuestsConfig.repairStoredLegacyTurnInObjective(configuration);

        assertEquals("&aTalk to $npcName", configuration.getString("questTurnInObjective"));
    }

    @Test
    void anArenaObjectiveHasAChatLineLikeEveryOtherObjective() throws Exception {
        var arena = org.mockito.Mockito.mock(com.magmaguy.elitemobs.quests.objectives.ArenaObjective.class);
        org.mockito.Mockito.when(arena.getArenaFilename()).thenReturn("wood_league.yml");
        org.mockito.Mockito.when(arena.isObjectiveCompleted()).thenReturn(true);
        org.mockito.Mockito.when(arena.getCurrentAmount()).thenReturn(1);
        org.mockito.Mockito.when(arena.getTargetAmount()).thenReturn(1);
        var line = QuestsConfig.class.getDeclaredField("arenaQuestChatProgressionMessage");
        var color = QuestsConfig.class.getDeclaredField("completedColorCode");
        line.setAccessible(true);
        color.setAccessible(true);
        Object previousLine = line.get(null), previousColor = color.get(null);
        line.set(null, "Complete $arenaName: $color$current/$target");
        color.set(null, "");
        try (var arenas = org.mockito.Mockito.mockStatic(com.magmaguy.elitemobs.config.customarenas.CustomArenasConfig.class)) {
            assertEquals("Complete wood_league.yml: 1/1", QuestsConfig.getQuestChatProgressionMessage(arena));
        } finally {
            line.set(null, previousLine);
            color.set(null, previousColor);
        }
    }

    @Test
    void repairsTheLegacyPrefixInAColorConvertedTranslation() {
        assertEquals(
                "§aHabla con $npcName",
                QuestsConfig.repairLegacyTurnInObjective("§a2Habla con $npcName"));
    }

    @Test
    void leavesCustomFormattingAndNullValuesAlone() {
        assertEquals(
                "&b2 visits remaining for $npcName",
                QuestsConfig.repairLegacyTurnInObjective("&b2 visits remaining for $npcName"));
        assertNull(QuestsConfig.repairLegacyTurnInObjective(null));

        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("questTurnInObjective", "&b2 visits remaining for $npcName");
        QuestsConfig.repairStoredLegacyTurnInObjective(configuration);
        assertEquals("&b2 visits remaining for $npcName", configuration.getString("questTurnInObjective"));
    }
}
