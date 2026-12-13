package com.magmaguy.elitemobs.config.customquests;

import com.magmaguy.magmacore.config.CustomConfig;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

public class CustomQuestsConfig extends CustomConfig {
    private static HashMap<String, CustomQuestsConfigFields> customQuests = new HashMap<>();
    private static final Set<String> fetchItems = new HashSet<>();

    public CustomQuestsConfig() {
        super("customquests", "com.magmaguy.elitemobs.config.customquests.premade", CustomQuestsConfigFields.class);
        customQuests = new HashMap<>();
        fetchItems.clear();
        for (String key : super.getCustomConfigFieldsHashMap().keySet()) {
            var quest = (CustomQuestsConfigFields) super.getCustomConfigFieldsHashMap().get(key);
            customQuests.put(key, quest);
            // A later quest may require the exact custom item awarded by an earlier one.
            for (var objective : quest.getCustomObjectives().values())
                if ("FETCH_ITEM".equalsIgnoreCase(String.valueOf(objective.get("objectiveType")))
                        && objective.get("filename") instanceof String item)
                    fetchItems.add(item.endsWith(".yml") ? item : item + ".yml");
        }
    }

    public static boolean isFetchItem(String filename) {
        return fetchItems.contains(filename);
    }

    public static HashMap<String, CustomQuestsConfigFields> getCustomQuests() {
        return customQuests;
    }
}
