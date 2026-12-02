package com.magmaguy.elitemobs.commands;

import com.magmaguy.elitemobs.commands.quests.QuestCommand;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfig;
import com.magmaguy.magmacore.command.AdvancedCommand;
import com.magmaguy.magmacore.command.CommandData;
import com.magmaguy.magmacore.command.arguments.DynamicListStringCommandArgument;
import com.magmaguy.magmacore.command.arguments.PlayerCommandArgument;

import java.util.List;

/**
 * Fails a player's active quest by its filename (Frost, 2026-12-01): the quest ends with the "quest failed"
 * messages and its timed lockout (questLockoutMinutes) starts. It does not count as completed: the quests that
 * follow it stay locked. The console may run it, so a boss or NPC script can
 * through {@code world.run_console_command}. A player who does not have that quest active is left alone.
 */
public class QuestFailCommand extends AdvancedCommand {
    public QuestFailCommand() {
        super(List.of("quest"));
        addLiteral("fail");
        addArgument("player", new PlayerCommandArgument());
        addArgument("questName", new DynamicListStringCommandArgument(() -> CustomQuestsConfig.getCustomQuests().keySet().stream().toList(), "<questName>"));
        setUsage("/em quest fail <player> <quest filename>");
        setPermission("elitemobs.quest.fail");
        setDescription("Fails a player's active quest: it ends and its lockout starts.");
    }

    @Override
    public void execute(CommandData commandData) {
        QuestCommand.failQuest(commandData.getCommandSender(), commandData.getStringArgument("player"), commandData.getStringArgument("questName"));
    }
}
