package com.magmaguy.elitemobs.config.customquests;

import com.magmaguy.elitemobs.config.CustomConfigFields;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig.Rank;
import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;

public class CustomQuestsConfigFields extends CustomConfigFields {

    private static final Set<String> TRANSLATED_OBJECTIVE_DEFAULT_KEYS = Set.of("dialog", "npcName", "location");

    @Getter
    @Setter
    protected Map<String, Map<String, Object>> customObjectives = new HashMap();
    @Getter
    @Setter
    List<String> temporaryPermissions = new ArrayList<>();
    @Getter
    @Setter
    List<String> questAcceptDialog = new ArrayList<>();
    @Getter
    @Setter
    private int questLevel = 0;
    @Getter
    @Setter
    private List<?> customRewardsList = new ArrayList<>();
    @Getter
    @Setter
    private int rewardChoices;
    @Getter
    private double rewardChoiceChance = 1;
    @Getter
    private Rank classLootRank = Rank.TRASH;
    @Getter
    private String classLootDifficulty = "AUTO";
    @Getter
    @Setter
    //Required permission to accept quest
    private String questAcceptPermission = "";
    @Getter
    @Setter
    private List<String> questAcceptPermissions = null;
    @Getter
    //Permission which locks players out of a quest
    private String questLockoutPermission = "";
    @Getter
    @Setter
    private int questLockoutMinutes = -1;
    @Getter
    @Setter
    private String questName = "";
    @Getter
    @Setter
    private List<String> questLore = new ArrayList<>();
    @Getter
    @Setter
    private List<String> questCompleteDialog = new ArrayList<>();
    @Getter
    @Setter
    //placeholders: $player, $getWorld, $getX, $getY, $getZ
    private List<String> questCompleteCommands = new ArrayList<>();
    @Getter
    @Setter
    private String turnInNPC = "";
    @Getter
    @Setter
    private boolean trackable = true;
    @Getter
    @Setter
    private String questAcceptSound;
    @Getter
    @Setter
    private String questCompleteSound;


    public CustomQuestsConfigFields(String filename,
                                    boolean isEnabled,
                                    Map<String, Map<String, Object>> customQuestObjective,
                                    List<?> customQuestReward,
                                    int questLevel,
                                    String questName,
                                    List<String> questLore) {
        super(filename, isEnabled);
        this.customObjectives = customQuestObjective;
        this.customRewardsList = customQuestReward;
        this.questLevel = questLevel;
        this.questName = questName;
        this.questLore = questLore;
    }

    /**
     * Used by plugin-generated files (defaults)
     *
     * @param filename
     * @param isEnabled
     */
    public CustomQuestsConfigFields(String filename,
                                    boolean isEnabled) {
        super(filename, isEnabled);
    }

    public void setQuestLockoutPermission() {
        this.questLockoutPermission = "elitequest." + getFilename();
    }

    @Override
    public void processConfigFields() {
        this.isEnabled = processBoolean("isEnabled", isEnabled, true, true);
        if (fileConfiguration.contains("customObjectives") && fileConfiguration.get("customObjectives") instanceof List)
            updateOldStringFormat(fileConfiguration.getStringList("customObjectives"));
        this.customObjectives = processQuestObjectives();
        // A server's existing reward list may predate choices, or specify its own one-pick options.
        int defaultPicks = configHas("customRewards") ? 0 : rewardChoices;
        this.customRewardsList = processList("customRewards",
                customRewardsList == null ? new ArrayList<>() : new ArrayList<>(customRewardsList), new ArrayList<>(), true);
        this.rewardChoices = processInt("rewardChoices", defaultPicks, 0, false);
        if (fileConfiguration.contains("rewardChoices") && rewardChoices < 1) {
            Logger.warn("Invalid rewardChoices in " + filename + ". Expected a positive number of picks.");
            isEnabled = false;
        }
        Object chance = fileConfiguration.get("rewardChoiceChance", 1.0);
        if (chance instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 1) {
            rewardChoiceChance = number.doubleValue();
        } else {
            Logger.warn("Invalid rewardChoiceChance in " + filename + ". Expected a number from 0 to 1.");
            isEnabled = false;
        }
        try {
            classLootRank = Rank.valueOf(
                    fileConfiguration.getString("classLootRank", "TRASH").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            Logger.warn("Invalid classLootRank in " + filename + ". Using TRASH.");
            classLootRank = Rank.TRASH;
        }
        classLootDifficulty = fileConfiguration.getString("classLootDifficulty", "AUTO").toUpperCase(Locale.ROOT);
        if (!Set.of("AUTO", "NORMAL", "HARD", "MYTHIC").contains(classLootDifficulty)) {
            Logger.warn("Invalid classLootDifficulty in " + filename + ". Using AUTO.");
            classLootDifficulty = "AUTO";
        }
        this.questAcceptPermission = processString("questAcceptPermission", questAcceptPermission, null, false);
        this.questAcceptPermissions = processStringList("questAcceptPermissions", questAcceptPermissions, null, false);
        this.questLockoutPermission = processString("questLockoutPermission", questLockoutPermission, null, false);
        this.questLockoutMinutes = processInt("questLockoutMinutes", questLockoutMinutes, -1, false);
        this.questName = translatableText(filename, "name", processString("name", questName, filename, true));
        this.questLore = translatableText(filename, "questLore", processStringList("questLore", questLore, new ArrayList<>(), false));
        this.temporaryPermissions = processStringList("temporaryPermissions", temporaryPermissions, new ArrayList<>(), false);
        this.questAcceptDialog = translatableText(filename, "questAcceptDialog", processStringList("questAcceptDialog", questAcceptDialog, new ArrayList<>(), false));
        this.questCompleteDialog = translatableText(filename, "questCompleteMessage", processStringList("questCompleteMessage", questCompleteDialog, new ArrayList<>(), false));
        this.questCompleteCommands = processStringList("questCompleteCommands", questCompleteCommands, new ArrayList<>(), false);
        this.turnInNPC = processString("turnInNPC", turnInNPC, "", false);
        this.trackable = processBoolean("trackable", trackable, true, false);
        this.questLevel = processInt("questLevel", questLevel, 0, false);
        this.questAcceptSound = processString("questAcceptSound", questAcceptSound, "", false);
        this.questCompleteSound = processString("questCompleteSound", questCompleteSound, "", false);
        if (isEnabled) {
            try {
                com.magmaguy.elitemobs.quests.objectives.CustomObjectivesParser.processCustomObjectives(this);
            } catch (IllegalArgumentException invalidObjective) {
                isEnabled = false;
                Logger.warn("Quest " + filename + " was disabled because an objective is invalid: " + invalidObjective.getMessage());
            }
        }
    }

    private void updateOldStringFormat(List<String> oldList) {
        Map<String, Map<String, Object>> parsedObjectives = new HashMap<>();
        int counter = 0;
        for (String questObjectiveEntry : oldList) {
            counter++;
            Map<String, Object> parsedEntry = new HashMap<>();
            String[] individualEntries = questObjectiveEntry.split(":");
            for (String keyAndValue : individualEntries) {
                String[] keyAndValueArray = keyAndValue.split("=");
                String key = keyAndValueArray[0];
                Object value = null;
                if (keyAndValueArray.length > 1)
                    value = keyAndValueArray[1];
                if (value == null)
                    switch (key.toUpperCase(Locale.ROOT)) {
                        case "KILL_CUSTOM", "FETCH_ITEM", "DIALOG", "ARENA" -> {
                            value = key;
                            key = "objectiveType";
                        }
                        default ->
                                Logger.warn("Failed to correctly parse key " + key + " in " + filename + " while updating the old quest configuration format!");
                    }
                if (key.equalsIgnoreCase("dialog")) {
                    value = Arrays.stream(((String) value).split("\\n")).toList();
                }
                parsedEntry.put(key, value);
                Logger.info("Converted quest old entry to " + key + ": " + value);
            }
            parsedObjectives.put("Objective" + counter, parsedEntry);
        }
        fileConfiguration.set("customObjectives", parsedObjectives);
        customObjectives = parsedObjectives;
        try {
            fileConfiguration.save(file);
        } catch (Exception ex) {
            Logger.warn("Failed to save new custom objective format!");
        }
    }

    private Map<String, Map<String, Object>> processQuestObjectives() {
        Map<String, Object> rawMap;

        //write defaults
        if (fileConfiguration.getConfigurationSection("customObjectives") == null && !customObjectives.isEmpty()) {
            fileConfiguration.set("customObjectives", customObjectives);
            rawMap = new HashMap<>(customObjectives);

            Map<String, Map<String, Object>> parsedObjectives = new HashMap<>();
            for (Map.Entry<String, Map<String, Object>> maps : customObjectives.entrySet())
                parsedObjectives.put(maps.getKey(), parseQuestObjective(maps.getKey(), maps.getValue()));
            return parsedObjectives;

        } else {
            ConfigurationSection section = fileConfiguration.getConfigurationSection("customObjectives");
            rawMap = section == null ? null : section.getValues(false);
        }

        if (rawMap == null) {
            Logger.warn("Failed to parse custom objectives for " + filename);
            isEnabled = false;
            return new HashMap<>();
        }
        //Parse for the specific translatable elements
        Map<String, Map<String, Object>> parsedObjectives = new HashMap<>();
        for (Map.Entry<String, Object> maps : rawMap.entrySet()) {
            Map<String, Object> objectiveValues = new HashMap<>(((ConfigurationSection) maps.getValue()).getValues(false));
            if (!TranslationsConfig.isEnglish())
                objectiveValues = restoreTranslatedObjectiveDefaults(objectiveValues, customObjectives.get(maps.getKey()));
            Map<String, Object> parsedMap = parseQuestObjective(maps.getKey(), objectiveValues);
            parsedObjectives.put(maps.getKey(), parsedMap);
        }
        return parsedObjectives;
    }

    private Map<String, Object> parseQuestObjective(String objectiveName, Map<String, Object> objectiveValues) {
        Map<String, Object> parsedMap = new HashMap<>();
        for (Map.Entry<String, Object> entry : objectiveValues.entrySet())
            if (entry.getKey().equals("dialog"))
                parsedMap.put(entry.getKey(), translatableText(filename, "customObjectives." + objectiveName + "." + entry.getKey(), (List<String>) entry.getValue()));
            else if (entry.getKey().equals("npcName") || entry.getKey().equals("itemName")
                    || entry.getKey().equals("name") || entry.getKey().equals("location"))
                parsedMap.put(entry.getKey(), translatableText(filename, "customObjectives." + objectiveName + "." + entry.getKey(), (String) entry.getValue()));
            else
                parsedMap.put(entry.getKey(), entry.getValue());
        return parsedMap;
    }

    static Map<String, Object> restoreTranslatedObjectiveDefaults(Map<String, Object> objectiveValues, Map<String, Object> defaultObjectiveValues) {
        if (defaultObjectiveValues == null || defaultObjectiveValues.isEmpty()) return objectiveValues;

        Map<String, Object> restoredObjectiveValues = new HashMap<>(objectiveValues);
        for (String defaultKey : TRANSLATED_OBJECTIVE_DEFAULT_KEYS)
            if (!restoredObjectiveValues.containsKey(defaultKey) && defaultObjectiveValues.containsKey(defaultKey))
                restoredObjectiveValues.put(defaultKey, defaultObjectiveValues.get(defaultKey));
        return restoredObjectiveValues;
    }

}
