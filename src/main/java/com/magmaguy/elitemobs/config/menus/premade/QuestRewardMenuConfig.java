package com.magmaguy.elitemobs.config.menus.premade;

import com.magmaguy.elitemobs.config.ConfigurationEngine;
import com.magmaguy.elitemobs.config.menus.MenusConfigFields;

/** The pack supplies only the board. All player-facing text remains translatable. */
public class QuestRewardMenuConfig extends MenusConfigFields {
    public static String title, shortTitle, summary, included, choose, selected, swap, claim, remaining, next, previous, changed, quantity;
    public static String chanceSummary;

    public QuestRewardMenuConfig() {
        super("quest_reward_menu", true);
    }

    private String text(String key, String value) {
        return ConfigurationEngine.setString(file, fileConfiguration, key, value, true);
    }

    @Override public void processAdditionalFields() {
        title = text("title", "&6Choose $count &8- &r$quest");
        shortTitle = text("shortTitle", "&6Choose $count");
        summary = text("summary", "&6Choose up to $count at turn-in.");
        chanceSummary = text("chanceSummary", "&6Choose up to $count at turn-in &7($chance% chance per pick).");
        included = text("included", "&6Included with your reward");
        choose = text("choose", "&eClick to select &7($selected/$count)");
        selected = text("selected", "&aSelected");
        swap = text("swap", "&eClick to deselect");
        claim = text("claim", "&aClaim rewards");
        remaining = text("remaining", "&eChoose your rewards &7($selected/$count)");
        next = text("next", "&eNext page &7($page/$pages)");
        previous = text("previous", "&ePrevious page &7($page/$pages)");
        changed = text("changed", "&eYour available rewards changed. Please review them again.");
        quantity = text("quantity", "&7Amount: $amount");
    }
}
