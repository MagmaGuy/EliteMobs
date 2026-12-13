package com.magmaguy.elitemobs.config.customquests.premade;

import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.config.customquests.GuildWeaponRewards;

import java.util.List;
import java.util.Map;

public class TestQuestConfig extends CustomQuestsConfigFields {
    public TestQuestConfig() {
        super("test_quest",
                true,
                Map.of("Objective1", Map.of("objectiveType", "KILL_CUSTOM",
                        "filename", "test_boss.yml",
                        "amount", 1)),
                GuildWeaponRewards.welcome(),
                0,
                "Kill the Test Boss",
                List.of("&cEnd the test boss' reign of terror!"));
        setRewardChoices(1);
    }
}
