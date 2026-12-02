package com.magmaguy.elitemobs.api;

import com.magmaguy.elitemobs.config.QuestsConfig;
import com.magmaguy.elitemobs.config.SoundsConfig;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.QuestLockoutHandler;
import com.magmaguy.elitemobs.quests.QuestTracking;
import lombok.Getter;
import org.bukkit.entity.Player;
import org.bukkit.event.*;

public class QuestLeaveEvent extends Event {
    private static final HandlerList handlers = new HandlerList();
    @Getter
    private final Player player;
    @Getter
    private final Quest quest;
    /** True when the quest ended because it was failed (/em quest fail), not abandoned by the player. */
    @Getter
    private final boolean failed;

    public QuestLeaveEvent(Player player, Quest quest) {
        this(player, quest, false);
    }

    public QuestLeaveEvent(Player player, Quest quest, boolean failed) {
        this.player = player;
        this.quest = quest;
        this.failed = failed;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

    public static class QuestLeaveEventHandler implements Listener {
        @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
        public void onQuestLeave(QuestLeaveEvent event) {
            PlayerData.removeQuest(event.getPlayer().getUniqueId(), event.getQuest());
            boolean failed = event.isFailed();
            String questName = event.getQuest().getQuestName() == null ? "" : event.getQuest().getQuestName();
            event.getPlayer().sendMessage((failed ? QuestsConfig.getQuestFailMessage() : QuestsConfig.getQuestLeaveMessage()).replace("$questName", questName));
            if (QuestsConfig.isUseQuestLeaveTitles())
                event.getPlayer().sendTitle(
                        (failed ? QuestsConfig.getQuestFailTitle() : QuestsConfig.getQuestLeaveTitle()).replace("$questName", questName),
                        (failed ? QuestsConfig.getQuestFailSubtitle() : QuestsConfig.getQuestLeaveSubtitle()).replace("$questName", questName),
                        20, 60, 20);
            // A failed quest starts its timed lockout (questLockoutMinutes), so the player cannot take it again at
            // once and try every answer. It never gets the questLockoutPermission marker a completion sets: quests
            // that follow name that marker as their questAcceptPermission, and a failure must not unlock them
            // (Frost, 2026-12-02; 10.9.18 set it). Abandoning starts no lockout.
            if (failed && event.getQuest() instanceof CustomQuest customQuest)
                QuestLockoutHandler.startLockout(event.getPlayer(), customQuest);

            QuestTracking questTracking = QuestTracking.getPlayerTrackingQuests().get(event.getPlayer().getUniqueId());
            if (questTracking != null && questTracking.getQuest().getQuestID().equals(event.getQuest().getQuestID()))
                questTracking.stop();

            event.getPlayer().playSound(event.getPlayer().getLocation(), SoundsConfig.questAbandonSound, 1, 1);
        }
    }
}
