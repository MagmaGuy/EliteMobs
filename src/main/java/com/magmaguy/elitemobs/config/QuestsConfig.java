package com.magmaguy.elitemobs.config;

import com.magmaguy.elitemobs.config.customarenas.CustomArenasConfig;
import com.magmaguy.elitemobs.config.customarenas.CustomArenasConfigFields;
import com.magmaguy.elitemobs.quests.objectives.ArenaObjective;
import com.magmaguy.elitemobs.quests.objectives.ClassUnlockObjective;
import com.magmaguy.elitemobs.quests.objectives.CustomFetchObjective;
import com.magmaguy.elitemobs.quests.objectives.DialogObjective;
import com.magmaguy.elitemobs.quests.objectives.KillObjective;
import com.magmaguy.elitemobs.quests.objectives.Objective;
import com.magmaguy.magmacore.config.ConfigurationFile;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class QuestsConfig extends ConfigurationFile {

    private static final String QUEST_TURN_IN_OBJECTIVE_KEY = "questTurnInObjective";
    static final String DEFAULT_QUEST_TURN_IN_OBJECTIVE = "&aTalk to $npcName";

    @Getter
    private static boolean requireQuestTurnIn;
    @Getter
    private static boolean classWeaponRewards;
    @Getter
    private static List<String> classWeaponRewardItems = List.of();
    @Getter
    private static String questJoinMessage;
    @Getter
    private static String questLeaveMessage;
    @Getter
    private static String questCompleteMessage;
    @Getter
    private static String leaveWhenNoActiveQuestsExist;
    @Getter
    private static boolean useQuestAcceptTitles;
    @Getter
    private static String questStartTitle;
    @Getter
    private static String questStartSubtitle;
    @Getter
    private static boolean useQuestCompleteTitles;
    @Getter
    private static String questCompleteTitle;
    @Getter
    private static String questCompleteSubtitle;
    @Getter
    private static boolean useQuestLeaveTitles;
    @Getter
    private static String questLeaveTitle;
    @Getter
    private static String questLeaveSubtitle;
    @Getter
    private static String questFailMessage;
    @Getter
    private static String questFailTitle;
    @Getter
    private static String questFailSubtitle;
    @Getter
    private static boolean doQuestChatProgression;
    @Getter
    private static String ongoingColorCode;
    @Getter
    private static String completedColorCode;
    @Getter
    private static boolean binaryObjectiveStatusEnabled;
    @Getter
    private static String binaryObjectiveIncompleteSymbol;
    @Getter
    private static String binaryObjectiveCompleteSymbol;
    @Getter
    private static String killQuestChatProgressionMessage;
    @Getter
    private static String fetchQuestChatProgressionMessage;
    @Getter
    private static String dialogQuestChatProgressionMessage;
    @Getter
    private static String classUnlockQuestChatProgressionMessage;
    @Getter
    private static boolean useQuestScoreboards;
    @Getter
    private static String killQuestScoreboardProgressionLine;
    @Getter
    private static String fetchQuestScoreboardProgressionLine;
    @Getter
    private static String dialogQuestScoreboardProgressionLine;
    @Getter
    private static String classUnlockQuestScoreboardProgressionLine;
    @Getter
    private static String arenaQuestScoreboardProgressionLine;
    @Getter
    private static int maximumActiveQuests;
    @Getter
    private static String questCapMessage;
    @Getter
    private static List<EntityType> questEntityTypes = new ArrayList<>();
    @Getter
    private static String chatTrackMessage;
    @Getter
    private static String chatTrackHover;
    @Getter
    private static String chatTrackCommand;
    @Getter
    private static String chatTrackingMessage;
    @Getter
    private static String chatTrackingHover;
    @Getter
    private static String chatTrackingCommand;
    @Getter
    private static boolean autoTrackQuestsOnAccept;
    @Getter
    private static boolean autoTrackNextQuestOnCompletion;
    @Getter
    private static String questAutoTrackNextMessage;
    @Getter
    private static String questAbandonConfirmationText;
    @Getter
    private static String questAbandonConfirmationHover;
    @Getter
    private static String questAbandonArmedName;
    @Getter
    private static List<String> questAbandonArmedLore;
    @Getter
    private static String noQuestDestinationFound;
    @Getter
    private static String questDestinationInOtherWorld;
    @Getter
    private static String questDestinationInInstance;
    @Getter
    private static String questAlreadyCompletedMessage;
    @Getter
    private static String questPrerequisitesMissingMessage;
    @Getter
    private static String lowRankDynamicQuestWarning;
    @Getter
    private static String questTurnInObjective;
    @Getter
    private static int horizontalCharacterLimitBedrockMenu;
    @Getter
    private static int itemEntryCharacterLimitBedrockMenu;
    @Getter
    private static String previousInventoryPage;
    @Getter
    private static String nextInventoryPage;
    @Getter
    private static String rewardPreviewUnavailable;
    @Getter
    private static String questLockoutSubtitle;
    @Getter
    private static String questLockoutChatMessage;
    @Getter
    private static String invalidQuestIdMessage;
    @Getter
    private static String invalidQuestNpcMessage;
    @Getter
    private static String invalidQuestMessage;
    @Getter
    private static String questTrackingInvalidMessage;
    @Getter
    private static String questTurnInStatus;
    @Getter
    private static String questAcceptedStatus;
    @Getter
    private static String questBackToStatusMenu;
    @Getter
    private static String questAbandonText;
    @Getter
    private static boolean useQuestDialogueBossBars;
    @Getter
    private static boolean hideQuestScoreboardDuringQuestDialogue;
    @Getter
    private static int questDialogueCharactersPerLine;
    @Getter
    private static int questDialogueCharactersPerTick;
    @Getter
    private static String questDialogueNamePrefix;
    @Getter
    private static String questDialogueNameSuffix;
    @Getter
    private static String questDialogueLinePrefix;
    @Getter
    private static String questDialogueLineSuffix;
    @Getter
    private static int questDialogueBoxOffsetX;
    @Getter
    private static int questDialogueNameOffsetX;
    @Getter
    private static int questDialogueLineOffsetX;
    @Getter
    private static int questDialoguePromptOffsetX;
    @Getter
    private static String questDialoguePromptText;

    public QuestsConfig() {
        super("Quests.yml");
    }

    private static List<EntityType> setEntityTypes(FileConfiguration fileConfiguration, File file) {
        List<String> entityTypes = new ArrayList<>(new ArrayList<>(List.of(
                EntityType.BLAZE.toString(),
                EntityType.CAVE_SPIDER.toString(),
                EntityType.DROWNED.toString(),
                EntityType.ELDER_GUARDIAN.toString(),
                EntityType.ENDERMAN.toString(),
                EntityType.ENDERMITE.toString(),
                EntityType.EVOKER.toString(),
                EntityType.GHAST.toString(),
                EntityType.GUARDIAN.toString(),
                EntityType.HUSK.toString(),
                EntityType.ILLUSIONER.toString(),
                EntityType.IRON_GOLEM.toString(),
                EntityType.PILLAGER.toString(),
                EntityType.RAVAGER.toString(),
                EntityType.SILVERFISH.toString(),
                EntityType.SKELETON.toString(),
                EntityType.SPIDER.toString(),
                EntityType.STRAY.toString(),
                EntityType.VINDICATOR.toString(),
                EntityType.WITCH.toString(),
                EntityType.WITHER_SKELETON.toString(),
                EntityType.WOLF.toString(),
                EntityType.ZOMBIE.toString()
        )));

        List<String> laterEntities = new ArrayList<>(List.of(
                EntityType.HOGLIN.toString(),
                EntityType.ZOGLIN.toString(),
                EntityType.PIGLIN_BRUTE.toString(),
                EntityType.PIGLIN.toString(),
                EntityType.ZOMBIFIED_PIGLIN.toString()));
        entityTypes.addAll(laterEntities);

        List<?> configuredTypes = ConfigurationEngine.setList(file, fileConfiguration, "questEntityTypes", entityTypes, false);

        List<EntityType> parsedTypes = new ArrayList<>();
        for (Object configured : configuredTypes)
            try {
                EntityType type = EntityType.valueOf(String.valueOf(configured));
                if (!com.magmaguy.elitemobs.config.mobproperties.MobPropertiesConfig.getMobProperties().containsKey(type))
                    throw new IllegalArgumentException("Not supported for dynamic kill quests");
                parsedTypes.add(type);
            } catch (IllegalArgumentException ex) {
                Logger.warn("Entity type " + configured + " is not supported for dynamic quests.");
            }
        if (parsedTypes.isEmpty()) Logger.warn("questEntityTypes has no usable entries. Dynamic quest offers are disabled until this is corrected.");
        return parsedTypes;
    }

    public static String getQuestChatProgressionMessage(Objective objective) {
        String newString = "";
        if (objective instanceof KillObjective)
            newString = killQuestChatProgressionMessage;
        else if (objective instanceof CustomFetchObjective)
            newString = fetchQuestChatProgressionMessage;
        else if (objective instanceof DialogObjective)
            newString = dialogQuestChatProgressionMessage;
        else if (objective instanceof ClassUnlockObjective)
            newString = classUnlockQuestChatProgressionMessage;
        newString = newString.replace("$name", safeObjectiveName(objective));
        newString = newString.replace("$current", objective.getCurrentAmount() + "");
        newString = newString.replace("$target", objective.getTargetAmount() + "");
        if (!objective.isObjectiveCompleted())
            return newString.replace("$color", ongoingColorCode);
        else
            return newString.replace("$color", completedColorCode);
    }

    public static String getQuestScoreboardProgressionLine(Objective objective) {
        if (objective == null) Logger.warn("Objective is null!");

        String newString = "";
        if (objective instanceof KillObjective)
            newString = killQuestScoreboardProgressionLine;
        else if (objective instanceof CustomFetchObjective)
            newString = fetchQuestScoreboardProgressionLine;
        else if (objective instanceof DialogObjective)
            newString = dialogQuestScoreboardProgressionLine;
        else if (objective instanceof ClassUnlockObjective)
            newString = classUnlockQuestScoreboardProgressionLine;
        else if (objective instanceof ArenaObjective arenaObjective) {
            CustomArenasConfigFields arenaFields = CustomArenasConfig.getCustomArena(arenaObjective.getArenaFilename());
            String arenaDisplayName = arenaFields != null && arenaFields.getArenaName() != null
                    ? arenaFields.getArenaName()
                    : arenaObjective.getArenaFilename();
            newString = arenaQuestScoreboardProgressionLine.replace("$arenaName", arenaDisplayName);
        }
        // Single-step objectives (e.g. "talk to") show a status symbol instead of a meaningless "0/1",
        // and read as a struck-through checklist item once done. Counted objectives keep their x/y.
        if (binaryObjectiveStatusEnabled && objective != null
                && !(objective instanceof ArenaObjective) && objective.getTargetAmount() <= 1) {
            String label = binaryObjectiveLabel(newString);
            String body = (label.isEmpty() ? "" : label + " ") + ChatColor.stripColor(safeObjectiveName(objective));
            if (objective.isObjectiveCompleted())
                return binaryObjectiveCompleteSymbol + " " + completedColorCode + ChatColor.STRIKETHROUGH + body;
            return binaryObjectiveIncompleteSymbol + " " + body;
        }
        newString = newString.replace("$name", safeObjectiveName(objective));
        newString = newString.replace("$current", objective.getCurrentAmount() + "");
        newString = newString.replace("$target", objective.getTargetAmount() + "");
        if (!objective.isObjectiveCompleted())
            return newString.replace("$color", ongoingColorCode);
        else
            return newString.replace("$color", completedColorCode);
    }

    // Extracts the plain verb portion of a scoreboard template (the text before "$name", minus the
    // leading bullet/colour codes), e.g. "&7➤ Talk to &f$name..." -> "Talk to". Keeps translations intact.
    private static String binaryObjectiveLabel(String template) {
        if (template == null) return "";
        int index = template.indexOf("$name");
        String before = index >= 0 ? template.substring(0, index) : template;
        before = ChatColor.stripColor(before).replaceAll("^[^\\p{L}]+", "");
        return before.trim();
    }

    private static String safeObjectiveName(Objective objective) {
        if (objective == null || objective.getObjectiveName() == null) return "";
        String strippedName = ChatColor.stripColor(objective.getObjectiveName());
        return ChatColor.WHITE + (strippedName == null ? "" : strippedName);
    }

    /** Repairs the exact legacy prefix in both YAML defaults and color-converted translations. */
    static String repairLegacyTurnInObjective(String value) {
        if (value == null || !value.contains("$npcName")) return value;
        if (value.startsWith("&a2")) return "&a" + value.substring(3);
        String convertedPrefix = ChatColor.GREEN + "2";
        if (value.startsWith(convertedPrefix))
            return ChatColor.GREEN + value.substring(convertedPrefix.length());
        return value;
    }

    static void repairStoredLegacyTurnInObjective(FileConfiguration configuration) {
        String configured = configuration.getString(QUEST_TURN_IN_OBJECTIVE_KEY);
        String repaired = repairLegacyTurnInObjective(configured);
        if (!Objects.equals(configured, repaired))
            configuration.set(QUEST_TURN_IN_OBJECTIVE_KEY, repaired);
    }

    @Override
    public void initializeValues() {
        // Dialogue boss bars are exclusive by design. Keeping this opt-out would allow a
        // configuration value that can break the dialogue layout.
        fileConfiguration.set("hideKeyedBossBarsDuringQuestDialogue", null);

        requireQuestTurnIn = ConfigurationEngine.setBoolean(
                List.of("Sets if quests have to be returned to quest givers to complete the quest."),
                fileConfiguration, "requireQuestTurnIn", true);
        classWeaponRewards = ConfigurationEngine.setBoolean(
                List.of("Replace mismatched custom quest weapons with a weapon for the player's active class at the same level.",
                        "A quest can override classWeaponRewards in its own file. Class training, fetch items and scripted items keep their original rewards.",
                        "If no configured alternative fits, try an enabled procedural weapon, then keep the original."),
                fileConfiguration, "classWeaponRewards", false);
        ConfigurationEngine.setList(
                List.of("Ordered custom item filenames approved as class weapon rewards, for example [my_staff.yml, my_wand.yml].",
                        "Use same-level weapons or scalable CLASS_LOOT templates. Only available, permitted weapons qualify."),
                file, fileConfiguration, "classWeaponRewardItems", List.of(), false);
        classWeaponRewardItems = fileConfiguration.getStringList("classWeaponRewardItems");
        questJoinMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent when a quest is accepted."),
                file, fileConfiguration, "questJoinMessage", "&aYou have accepted the quest $questName &a!", true);
        questLeaveMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent when a quest is abandoned."),
                file, fileConfiguration, "questLeaveMessage", "&cYou have abandoned the quest $questName &c!", true);
        questCompleteMessage = ConfigurationEngine.setString(
                List.of("Sets message sent when a quest is completed."),
                file, fileConfiguration, "questCompleteMessage", "&2You completed the quest $questName &2!", true);
        leaveWhenNoActiveQuestsExist = ConfigurationEngine.setString(
                List.of("Sets the message sent when a player tried to abandon a quest when none are active."),
                file, fileConfiguration, "leaveWhenNoActiveQuestsExist", "&cYou don't currently have an active quest!", true);
        useQuestAcceptTitles = ConfigurationEngine.setBoolean(
                List.of("Sets if some of the messages related to quests will use titles instead of chat messages."),
                fileConfiguration, "useQuestAcceptTitles", true);
        questStartTitle = ConfigurationEngine.setString(
                List.of("Sets the title sent when a players starts a quest."),
                file, fileConfiguration, "questStartTitle", "&aQuest Accepted!", true);
        questStartSubtitle = ConfigurationEngine.setString(
                List.of("Sets the subtitle sent when a players starts a quest."),
                file, fileConfiguration, "questStartSubtitle", "$questName", false);
        useQuestCompleteTitles = ConfigurationEngine.setBoolean(
                List.of("Sets if titles will be sent when players complete a quest."),
                fileConfiguration, "useQuestCompleteTitles", true);
        questCompleteTitle = ConfigurationEngine.setString(
                List.of("Sets the title sent when a player completes a quest."),
                file, fileConfiguration, "questCompleteTitle", "&2Quest Completed!", true);
        questCompleteSubtitle = ConfigurationEngine.setString(
                List.of("Sets the subtitle sent when a player completes a quest."),
                file, fileConfiguration, "questCompleteSubtitle", "$questName", true);
        useQuestLeaveTitles = ConfigurationEngine.setBoolean(
                List.of("Sets if titles are sent when players leave quests.."),
                fileConfiguration, "useQuestLeaveTitles", true);
        questLeaveTitle = ConfigurationEngine.setString(
                List.of("Sets the title sent when a player leaves a quest."),
                file, fileConfiguration, "questLeaveTitle", "&cQuest Abandoned!", true);
        questLeaveSubtitle = ConfigurationEngine.setString(
                List.of("Sets the subtitle sent when a player leaves a quest."),
                file, fileConfiguration, "questLeaveSubtitle", "$questName", false);
        questFailMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent when a quest is failed (/em quest fail)."),
                file, fileConfiguration, "questFailMessage", "&cYou have failed the quest $questName &c!", true);
        questFailTitle = ConfigurationEngine.setString(
                List.of("Sets the title sent when a player fails a quest. Uses the useQuestLeaveTitles setting."),
                file, fileConfiguration, "questFailTitle", "&cQuest Failed!", true);
        questFailSubtitle = ConfigurationEngine.setString(
                List.of("Sets the subtitle sent when a player fails a quest."),
                file, fileConfiguration, "questFailSubtitle", "$questName", false);
        doQuestChatProgression = ConfigurationEngine.setBoolean(
                List.of("Sets if messages are sent on chat reporting quest objective progression."),
                fileConfiguration, "doQuestChatProgression", true);
        ongoingColorCode = ConfigurationEngine.setString(
                List.of("Sets the color codes for ongoing objectives."),
                file, fileConfiguration, "ongoingQuestColorCode", "&c", false);
        completedColorCode = ConfigurationEngine.setString(
                List.of("Sets the color codes for completed objectives."),
                file, fileConfiguration, "completedQuestColorCode", "&a", false);
        binaryObjectiveStatusEnabled = ConfigurationEngine.setBoolean(
                List.of("Sets if single-step scoreboard objectives (target of 1, e.g. 'talk to') show a status symbol",
                        "instead of a meaningless '0/1' counter. Completed objectives are shown struck through."),
                fileConfiguration, "binaryObjectiveStatusEnabled", true);
        binaryObjectiveIncompleteSymbol = ConfigurationEngine.setString(
                List.of("Symbol shown before an incomplete single-step objective when binaryObjectiveStatusEnabled is true."),
                file, fileConfiguration, "binaryObjectiveIncompleteSymbol", "&7➤", false);
        binaryObjectiveCompleteSymbol = ConfigurationEngine.setString(
                List.of("Symbol shown before a completed single-step objective when binaryObjectiveStatusEnabled is true."),
                file, fileConfiguration, "binaryObjectiveCompleteSymbol", "&a✔", false);
        killQuestChatProgressionMessage = ConfigurationEngine.setString(
                List.of("Sets the formatting for progression messages of kill quests."),
                file, fileConfiguration, "killQuestChatProgressionMessage", "&8[EliteMobs] &7➤ Kill &f$name&7: $color$current&7/$color$target", true);
        fetchQuestChatProgressionMessage = ConfigurationEngine.setString(
                List.of("Sets the formatting for progression messages of fetch quests."),
                file, fileConfiguration, "fetchQuestChatProgressionMessage", "&8[EliteMobs] &7➤ Get &f$name&7: $color$current&7/$color$target", true);
        dialogQuestChatProgressionMessage = ConfigurationEngine.setString(
                List.of("Sets the formatting for progression messages of dialog quests."),
                file, fileConfiguration, "dialogQuestChatProgressionMessage", "&8[EliteMobs] &7➤ Talk to &f$name&7: $color$current&7/$color$target", true);
        maximumActiveQuests = ConfigurationEngine.setInt(
                List.of("Sets the maximum amount of accepted quests a player can have."),
                fileConfiguration, "maximumActiveQuests", 10);
        questCapMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to players when trying to accept an amount of quests that exceed the active quest cap."),
                file, fileConfiguration, "questCapMessage", "&8[EliteMobs] &cYou have reached the maximum amount of active quests (10)! " +
                        "&4Abandon or complete at least one active quest if you want to get more quests!", true);

        useQuestScoreboards = ConfigurationEngine.setBoolean(
                List.of("Sets if scoreboards messages will be used for quests."),
                fileConfiguration, "useQuestScoreboards", true);

        killQuestScoreboardProgressionLine = ConfigurationEngine.setString(
                List.of("Sets the formatting for scoreboard progression messages of kill quests."),
                file, fileConfiguration, "killQuestScoreboardProgressionMessage", "&7➤ Kill &f$name&7: $color$current&7/$color$target", true);
        fetchQuestScoreboardProgressionLine = ConfigurationEngine.setString(
                List.of("Sets the formatting for scoreboard progression message of fetch quests."),
                file, fileConfiguration, "fetchQuestScoreboardProgressionMessage", "&7➤ Get &f$name&7: $color$current&7/$color$target", true);
        dialogQuestScoreboardProgressionLine = ConfigurationEngine.setString(
                List.of("Sets the formatting for scoreboard progression messages of dialog quests."),
                file, fileConfiguration, "dialogQuestScoreboardProgressionMessage", "&7➤ Talk to &f$name&7: $color$current&7/$color$target", true);
        classUnlockQuestChatProgressionMessage = ConfigurationEngine.setString(
                List.of("Progress message for unlocking a class."), file, fileConfiguration,
                "classUnlockQuestChatProgressionMessage", "&8[EliteMobs] &7Unlock &f$name&7: $color$current&7/$color$target", true);
        classUnlockQuestScoreboardProgressionLine = ConfigurationEngine.setString(
                List.of("Scoreboard objective for unlocking a class."), file, fileConfiguration,
                "classUnlockQuestScoreboardProgressionMessage", "&7Unlock &f$name&7: $color$current&7/$color$target", true);
        arenaQuestScoreboardProgressionLine = ConfigurationEngine.setString(
                List.of("Sets the formatting for scoreboard progression messages of arena quests."),
                file, fileConfiguration, "arenaQuestScoreboardProgressionMessage", "&7➤ Complete &f$arenaName", true);

        questEntityTypes = setEntityTypes(fileConfiguration, file);

        chatTrackMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to players to activate quest tracking."),
                file, fileConfiguration, "chatTrackMessage", "&8[EliteMobs]&2 Click here to track your quest!", true);
        chatTrackHover = ConfigurationEngine.setString(
                List.of("Sets the hover message of the quest tracking message."),
                file, fileConfiguration, "chatTrackHover", "&2Click to track!", true);
        chatTrackCommand = ConfigurationEngine.setString(
                List.of("Sets the command sent when clicking on the tracking message. You really should not modify this."),
                file, fileConfiguration, "chatTrackCommand", "/elitemobs quest track $questID", false);

        chatTrackingMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to players when activating quest tracking."),
                file, fileConfiguration, "chatTrackingMessage", "&8[EliteMobs]&9 You are now tracking a quest!", true);
        chatTrackingHover = ConfigurationEngine.setString(
                List.of("Sets the hover message of the quest tracking enabled message."),
                file, fileConfiguration, "chatTrackingHover", "&2Click to untrack/track! /em -> Quests to track a different quest!", true);
        chatTrackingCommand = ConfigurationEngine.setString(
                List.of("Sets the command sent when click on the quest tracking activation message. You really should not modify this."),
                file, fileConfiguration, "chatTrackingCommand", "/elitemobs quest track $questID", false);

        autoTrackQuestsOnAccept = ConfigurationEngine.setBoolean(
                List.of("Sets if quests are automatically tracked when accepted."),
                fileConfiguration, "autoTrackQuestsOnAccept", true);

        autoTrackNextQuestOnCompletion = ConfigurationEngine.setBoolean(
                List.of("Sets if completing the tracked quest automatically starts tracking another active quest."),
                fileConfiguration, "autoTrackNextQuestOnCompletion", true);
        questAutoTrackNextMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent when tracking switches to the next active quest after completing one."),
                file, fileConfiguration, "questAutoTrackNextMessage", "&8[EliteMobs]&9 Now tracking: &f$questName", true);

        questAbandonConfirmationText = ConfigurationEngine.setString(
                List.of("Sets the confirmation message shown when a player clicks to abandon a quest.",
                        "Abandoning starts the quest's full cooldown, so it requires a second click to confirm."),
                file, fileConfiguration, "questAbandonConfirmationText",
                "&cAbandoning &f$questName &cstarts its full cooldown! &4&l[Click here to confirm abandoning]", true);
        questAbandonConfirmationHover = ConfigurationEngine.setString(
                List.of("Sets the hover message of the quest abandon confirmation."),
                file, fileConfiguration, "questAbandonConfirmationHover", "&cThis cannot be undone!", true);
        questAbandonArmedName = ConfigurationEngine.setString(
                List.of("Sets the name of the quest menu's abandon button after its first click.",
                        "Abandoning from the inventory quest menu takes two clicks on the same slot: the first arms the button, the second abandons."),
                file, fileConfiguration, "questAbandonArmedName", "&4&lClick again to abandon", true);
        questAbandonArmedLore = ConfigurationEngine.setList(
                List.of("Sets the description of the quest menu's abandon button after its first click. $questName is the quest's name."),
                file, fileConfiguration, "questAbandonArmedLore",
                List.of("&cAbandoning &f$questName", "&cstarts its full cooldown!", "&7Click anything else or close", "&7the menu to cancel."), true);

        noQuestDestinationFound = ConfigurationEngine.setString(
                List.of("Sets the message that appears when the destination of the quest could not be found."),
                file, fileConfiguration, "noQuestDestinationFound", "[EM] No quest destination found!", true);
        questDestinationInOtherWorld = ConfigurationEngine.setString(
                List.of("Sets the message that appears when the quest target is in a different world."),
                file, fileConfiguration, "questDestinationInOtherWorld", "[EM] Go to world $world!", true);
        questDestinationInInstance = ConfigurationEngine.setString(
                List.of("Sets the message that appears when the quest target is inside an instanced dungeon",
                        "and no portal to that dungeon was found. $dungeon is the dungeon's name."),
                file, fileConfiguration, "questDestinationInInstance", "[EM] Enter $dungeon!", true);

        questAlreadyCompletedMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to players when trying to accept a quest they have already completed."),
                file, fileConfiguration, "questAlreadyCompletedMessage", "&8[EliteMobs] &cYou already completed this quest!", true);
        questPrerequisitesMissingMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to players when trying to accept a quest they do not have the permission for."),
                file, fileConfiguration, "questPrerequisitesMissingMessage", "&8[EliteMobs] &cThis NPC has some quest(s) you can't accept yet!", true);

        lowRankDynamicQuestWarning = ConfigurationEngine.setString(
                List.of("Sets the message sent to players trying to get a quest for which they do not have the correct guild rank activated."),
                file, fileConfiguration, "lowRankDynamicQuestWarning", "&8[EliteMobs] &cYou can't take these quests with your current guild rank! Increase your guild rank to accept these quests.", true);

        repairStoredLegacyTurnInObjective(fileConfiguration);
        questTurnInObjective = repairLegacyTurnInObjective(ConfigurationEngine.setString(
                List.of("Sets the formatting for the quest turn-in message."),
                file, fileConfiguration, QUEST_TURN_IN_OBJECTIVE_KEY, DEFAULT_QUEST_TURN_IN_OBJECTIVE, true));

        horizontalCharacterLimitBedrockMenu = ConfigurationEngine.setInt(
                List.of("Sets the maximum amount of characters inventory-based menus for quests will have before breaking the line."),
                fileConfiguration, "horizontalCharacterLimitBedrockMenu", 30);
        itemEntryCharacterLimitBedrockMenu = ConfigurationEngine.setInt(
                List.of("Sets the maximum amount of characters per item entry in inventory-based menus for quests before creating another item to continue the entry."),
                fileConfiguration, "itemEntryCharacterLimitBedrockMenu", 300);

        previousInventoryPage = ConfigurationEngine.setString(
                List.of("Previous page button in inventory quest menus"),
                file, fileConfiguration, "previousInventoryPage", "Previous page", true);
        nextInventoryPage = ConfigurationEngine.setString(
                List.of("Next page button in inventory quest menus"),
                file, fileConfiguration, "nextInventoryPage", "Next page", true);
        rewardPreviewUnavailable = ConfigurationEngine.setString(
                List.of("Shown when a quest reward preview cannot be generated"),
                file, fileConfiguration, "rewardPreviewUnavailable", "Reward preview unavailable.", true);

        questLockoutSubtitle = ConfigurationEngine.setString(
                List.of("Sets the subtitle shown when a player tries to accept a quest they are locked out from"),
                file, fileConfiguration, "questLockoutSubtitle", "&cQuest Lockout!", true);
        questLockoutChatMessage = ConfigurationEngine.setString(
                List.of("Sets the chat message shown when a player tries to accept a quest they are locked out from",
                        "$questName is the placeholder for the quest name",
                        "$remainingTime is the placeholder for the remaining lockout time"),
                file, fileConfiguration, "questLockoutChatMessage",
                "&c[EliteMobs] &7You completed &c$questName &7recently and must wait another &e$remainingTime &7before you can accept it again.", true);

        invalidQuestIdMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent when a player tries to start a quest with an invalid ID.",
                        "$questId is the placeholder for the quest ID"),
                file, fileConfiguration, "invalidQuestIdMessage",
                "&8[EliteMobs] &cInvalid quest ID for ID $questId", true);
        invalidQuestNpcMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent when an NPC has an invalid quest configuration."),
                file, fileConfiguration, "invalidQuestNpcMessage",
                "[EliteMobs] This NPC's quest is not valid! This might be a configuration error on the NPC or on the quest.", true);
        invalidQuestMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to admins when a specific quest filename is invalid.",
                        "$quest is the placeholder for the quest filename"),
                file, fileConfiguration, "invalidQuestMessage",
                "Invalid quest: $quest", true);
        questTrackingInvalidMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent when quest tracking fails due to an invalid quest ID."),
                file, fileConfiguration, "questTrackingInvalidMessage",
                "[EliteMobs] Failed to get a valid quest with that quest ID!", true);

        questTurnInStatus = ConfigurationEngine.setString(
                List.of("Sets the status suffix shown when a quest is ready to turn in."),
                file, fileConfiguration, "questTurnInStatus", " \u00A7f| \u00A72Turn in!", true);
        questAcceptedStatus = ConfigurationEngine.setString(
                List.of("Sets the status suffix shown when a quest is accepted."),
                file, fileConfiguration, "questAcceptedStatus", " \u00A7f| \u00A7aAccepted", true);
        questBackToStatusMenu = ConfigurationEngine.setString(
                List.of("Sets the text for the back button to return to the status menu."),
                file, fileConfiguration, "questBackToStatusMenu", "\u2190 Back to Status Menu", true);
        questAbandonText = ConfigurationEngine.setString(
                List.of("Sets the text shown on the abandon quest button."),
                file, fileConfiguration, "questAbandonText", "\u00A7l\u00A7c[Abandon]", true);
        useQuestDialogueBossBars = ConfigurationEngine.setBoolean(
                List.of("Experimental: shows quest NPC text through top-anchored boss bars before opening the quest menu."),
                fileConfiguration, "useQuestDialogueBossBars", true);
        hideQuestScoreboardDuringQuestDialogue = ConfigurationEngine.setBoolean(
                List.of("Experimental: hides the quest tracking scoreboard while quest dialogue is active.",
                        "Boss bars are always hidden because the dialogue layout requires exclusive control of that area."),
                fileConfiguration, "hideQuestScoreboardDuringQuestDialogue", true);
        questDialogueCharactersPerLine = ConfigurationEngine.setInt(
                List.of("Experimental: maximum visible characters per boss-bar dialogue line before wrapping."),
                fileConfiguration, "questDialogueCharactersPerLineV2", 52);
        questDialogueCharactersPerTick = ConfigurationEngine.setInt(
                List.of("Experimental: visible characters added per tick while quest dialogue types in."),
                fileConfiguration, "questDialogueCharactersPerTick", 2);
        questDialogueNamePrefix = ConfigurationEngine.setString(
                List.of("Experimental: prefix placed before the NPC name boss-bar title. Use this for custom font offset glyphs."),
                file, fileConfiguration, "questDialogueNamePrefix", "", false);
        questDialogueNameSuffix = ConfigurationEngine.setString(
                List.of("Experimental: suffix placed after the NPC name boss-bar title. Use this for custom font offset glyphs."),
                file, fileConfiguration, "questDialogueNameSuffix", "", false);
        questDialogueLinePrefix = ConfigurationEngine.setString(
                List.of("Experimental: prefix placed before each dialogue line boss-bar title. Use this for custom font offset glyphs."),
                file, fileConfiguration, "questDialogueLinePrefix", "", false);
        questDialogueLineSuffix = ConfigurationEngine.setString(
                List.of("Experimental: suffix placed after each dialogue line boss-bar title. Use this for custom font offset glyphs."),
                file, fileConfiguration, "questDialogueLineSuffix", "", false);
        questDialogueBoxOffsetX = ConfigurationEngine.setInt(
                List.of("Experimental: horizontal pixel shift of the dialogue box image (positive = right).",
                        "Default 0 keeps the box aligned with the shift-click quest dialogue menu art."),
                fileConfiguration, "questDialogueBoxOffetXV2", 0);
        questDialogueNameOffsetX = ConfigurationEngine.setInt(
                List.of("Experimental: horizontal pixel shift of the NPC name line (negative = left)."),
                fileConfiguration, "questDialogueNameOffsetXV2", -90);
        questDialogueLineOffsetX = ConfigurationEngine.setInt(
                List.of("Experimental: horizontal pixel shift of each dialogue body line (negative = left)."),
                fileConfiguration, "questDialogueLineOffsetX", 0);
        questDialoguePromptOffsetX = ConfigurationEngine.setInt(
                List.of("Experimental: horizontal pixel shift of the 'sneak to continue' prompt line (positive = right)."),
                fileConfiguration, "questDialoguePromptOffsetXV2", 74);
        questDialoguePromptText = ConfigurationEngine.setString(
                List.of("Experimental: text shown on the prompt line of the dialogue box telling players how to advance."),
                file, fileConfiguration, "questDialoguePromptText", "&7&oSneak to continue", true);

    }
}
