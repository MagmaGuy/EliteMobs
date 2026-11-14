package com.magmaguy.elitemobs.advancedcombat.menu;

import org.bukkit.entity.Player;

interface ClassMenuRenderer {
    void showOverview(Player player, ClassMenuView view);


    void showForm(Player player, ClassMenuView view, ClassMenuView.FormView form, boolean showAllClasses);

    void showControls(Player player, ClassMenuView view);
}
