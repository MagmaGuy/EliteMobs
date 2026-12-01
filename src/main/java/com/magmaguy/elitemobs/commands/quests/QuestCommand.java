package com.magmaguy.elitemobs.commands.quests;

import com.magmaguy.elitemobs.api.QuestLeaveEvent;
import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.config.QuestsConfig;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfig;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.QuestTracking;
import com.magmaguy.elitemobs.quests.playercooldowns.PlayerQuestCooldowns;
import com.magmaguy.elitemobs.quests.menus.QuestInventoryMenu;
import com.magmaguy.easyminecraftgoals.thirdparty.BedrockChecker;
import com.magmaguy.elitemobs.utils.EventCaller;
import com.magmaguy.magmacore.util.SpigotMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class QuestCommand {

    private QuestCommand() {
    }

    public static void completeQuest(String questID, Player player) {
        try {
            Quest.completeQuest(UUID.fromString(questID), player);
        } catch (Exception ex) {
            player.sendMessage(CommandMessagesConfig.getQuestInvalidIdMessage());
        }
    }

    // /em quest join questFilename
    public static void joinQuest(String questID, Player player) {
        CustomQuest.startQuest(questID, player);
    }

    public static void trackQuest(String questID, Player player) {
        QuestTracking.toggleTracking(player, questID);
    }

    // /em quest leave questFilename
    public static void leaveQuest(Player player, String questID) {
        Quest quest = PlayerData.getQuest(player.getUniqueId(), questID);
        if (quest == null) {
            //Falls through to the standard "no active quest" feedback.
            Quest.stopPlayerQuest(player, questID);
            return;
        }
        //Abandoning starts the quest's full cooldown (which can run to days), so a
        //misclick on [Abandon] is expensive — every abandon now requires an explicit
        //confirmation click before anything happens.
        //Bedrock players (Geyser) cannot click the chat prompt below, so they confirm
        //on the quest's inventory card instead, opened with its abandon button armed.
        if (BedrockChecker.isBedrock(player)) {
            QuestInventoryMenu.openArmedAbandon(quest, player);
            return;
        }
        player.spigot().sendMessage(SpigotMessage.commandHoverMessage(
                QuestsConfig.getQuestAbandonConfirmationText()
                        .replace("$questName", quest.getQuestName() == null ? "" : quest.getQuestName()),
                QuestsConfig.getQuestAbandonConfirmationHover(),
                "/elitemobs quest leaveconfirmed " + questID));
    }

    // /em quest leaveconfirmed questFilename — reached through the chat confirmation click
    // or the second click on the quest inventory's armed abandon button
    public static void leaveQuestConfirmed(Player player, String questID) {
        Quest.stopPlayerQuest(player, questID);
    }

    public static void resetQuests(CommandSender commandSender, String playerString) {
        Player player = Bukkit.getPlayer(playerString);
        if (player == null) {
            commandSender.sendMessage(CommandMessagesConfig.getQuestPlayerNotValidMessage());
            return;
        }
        PlayerQuestCooldowns.resetPlayerQuests(player);
        commandSender.sendMessage(CommandMessagesConfig.getQuestResetSuccessMessage().replace("$player", playerString));
    }

    public static void resetQuest(CommandSender commandSender, String playerString, String questName) {
        Player player = Bukkit.getPlayer(playerString);
        if (player == null) {
            commandSender.sendMessage(CommandMessagesConfig.getQuestPlayerNotValidMessage());
            return;
        }
        CustomQuestsConfigFields customQuestsConfigFields = CustomQuestsConfig.getCustomQuests().get(questName);
        if (customQuestsConfigFields == null) {
            commandSender.sendMessage(CommandMessagesConfig.getQuestNameNotValidMessage().replace("$quest", questName));
            return;
        }
        PlayerQuestCooldowns.resetPlayerQuestCooldown(player, customQuestsConfigFields);
        commandSender.sendMessage(CommandMessagesConfig.getQuestCompletedSuccessMessage().replace("$quest", questName).replace("$player", playerString));
    }

    // /em quest fail <player> <quest filename> — for the console and scripts (world.run_console_command)
    public static void failQuest(CommandSender commandSender, String playerString, String questName) {
        Player player = Bukkit.getPlayer(playerString);
        if (player == null) {
            commandSender.sendMessage(CommandMessagesConfig.getQuestPlayerNotValidMessage());
            return;
        }
        if (CustomQuestsConfig.getCustomQuests().get(questName) == null) {
            commandSender.sendMessage(CommandMessagesConfig.getQuestNameNotValidMessage().replace("$quest", questName));
            return;
        }
        List<Quest> quests = PlayerData.getQuests(player.getUniqueId());
        if (quests == null) return;
        // A player who does not have the quest active is left alone, without a message: a script may run this
        // for anyone it meets.
        for (Quest quest : new ArrayList<>(quests))
            if (quest instanceof CustomQuest customQuest && customQuest.getConfigurationFilename().equals(questName)) {
                new EventCaller(new QuestLeaveEvent(player, quest, true));
                return;
            }
    }

    public static void completeQuest(Player player) {
        for (Quest quest : new ArrayList<Quest>(PlayerData.getQuests(player.getUniqueId()))) {
            quest.getQuestObjectives().setForceOver(true);
            Quest.completeQuest(quest.getQuestID(), player);
        }
    }

    public static void bypassQuestRequirements(Player player) {
        PlayerQuestCooldowns.toggleBypass(player);
    }

}
