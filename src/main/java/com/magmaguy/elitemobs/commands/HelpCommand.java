package com.magmaguy.elitemobs.commands;

import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.magmacore.command.AdvancedCommand;
import com.magmaguy.magmacore.command.CommandData;
import com.magmaguy.magmacore.command.CommandManager;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class HelpCommand extends AdvancedCommand {
    public HelpCommand() {
        super(List.of("help"));
        setUsage("/em help");
        setPermission("elitemobs.help");
        setDescription("Lists all commands.");
    }

    @Override
    public void execute(CommandData commandData) {
        if (com.magmaguy.magmacore.nightbreak.NightbreakSetup.openGuide(commandData.getCommandSender(), true)) return;
        Logger.sendMessage(commandData.getCommandSender(), CommandMessagesConfig.getHelpHeaderMessage());
        for (CommandManager commandManager : CommandManager.getCommandManagers()) {
            commandManager.commands.forEach(command -> {
                if (!canRun(commandData.getCommandSender(), command)) return;
                if (commandData.getCommandSender() instanceof Player player) {
                    player.spigot().sendMessage(Logger.hoverMessage(command.getUsage(), command.getDescription()));
                } else {
                    Logger.sendSimpleMessage(commandData.getCommandSender(), command.getUsage());
                    Logger.sendSimpleMessage(commandData.getCommandSender(), command.getDescription());
                }
            });
        }
    }

    /**
     * The permission test MagmaCore's dispatch applies (a blank node is open to everyone). Players only see what they
     * can run; the console sees every command. Old node names still pass through their plugin.yml children.
     */
    private static boolean canRun(CommandSender sender, AdvancedCommand command) {
        if (!(sender instanceof Player)) return true;
        String permission = command.getPermission();
        return permission == null || permission.isBlank() || sender.hasPermission(permission);
    }
}
