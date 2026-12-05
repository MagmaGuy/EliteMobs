package com.magmaguy.elitemobs.commands;

import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.elitemobs.advancedcombat.menu.ClassSelectionMenu;
import com.magmaguy.magmacore.command.AdvancedCommand;
import com.magmaguy.magmacore.command.CommandData;
import com.magmaguy.magmacore.command.SenderType;

import java.util.List;

public final class AdvancedClassCommand extends AdvancedCommand {
    public AdvancedClassCommand() {
        super(List.of("class"));
        setUsage("/em class");
        setDescription(ClassText.ui(ClassUiText.COMMAND_DESCRIPTION_CLASS));
        setPermission("elitemobs.command");
        setSenderType(SenderType.PLAYER);
    }

    @Override
    public void execute(CommandData commandData) {
        ClassSelectionMenu.open(commandData.getPlayerSender());
    }
}
