package com.magmaguy.elitemobs.advancedcombat.menu;

import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.magmacore.command.AdvancedCommand;
import com.magmaguy.magmacore.command.CommandData;
import com.magmaguy.magmacore.command.SenderType;
import com.magmaguy.magmacore.command.arguments.ListStringCommandArgument;

import java.util.List;

/** Internal transport for opaque actions emitted into modern dialog JSON. */
final class ClassMenuActionCommand extends AdvancedCommand {
    private final ClassMenuCoordinator coordinator;

    ClassMenuActionCommand(ClassMenuCoordinator coordinator) {
        super(List.of("_classmenu"));
        this.coordinator = coordinator;
        addArgument("token", new ListStringCommandArgument("<menu-action>"));
        setUsage("/em _classmenu <menu-action>");
        setDescription(ClassText.ui(ClassUiText.COMMAND_DESCRIPTION_MENU_ACTION));
        setPermission("elitemobs.command");
        setSenderType(SenderType.PLAYER);
    }

    @Override
    public void execute(CommandData commandData) {
        coordinator.dispatch(commandData.getPlayerSender(), commandData.getStringArgument("token"));
    }
}
