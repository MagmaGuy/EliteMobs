package com.magmaguy.elitemobs.quests.objectives;

import com.magmaguy.elitemobs.api.QuestObjectivesCompletedEvent;
import com.magmaguy.elitemobs.config.QuestsConfig;
import com.magmaguy.elitemobs.config.npcs.NPCsConfig;
import com.magmaguy.elitemobs.config.npcs.NPCsConfigFields;
import com.magmaguy.elitemobs.parties.PartyManager;
import com.magmaguy.elitemobs.parties.PartySidebar;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.QuestTracking;
import com.magmaguy.elitemobs.quests.dialogue.QuestDialogueBossBarManager;
import com.magmaguy.elitemobs.quests.rewards.QuestReward;
import com.magmaguy.elitemobs.utils.EventCaller;
import com.magmaguy.elitemobs.utils.SimpleScoreboard;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Bukkit;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class QuestObjectives implements Serializable {
    private static final long serialVersionUID = -6402858811214459738L;

    @Getter
    private final UUID uuid;
    @Getter
    @Setter
    protected QuestReward questReward;
    @Getter
    @Setter
    private List<Objective> objectives;
    //The CustomQuest this objective belongs to
    @Getter
    private Quest quest;
    private boolean over = false;
    @Getter
    @Setter
    private boolean turnedIn = false;
    @Setter
    private boolean forceOver = false;

    /**
     * Used for dynamic quests
     */
    public QuestObjectives(int questLevel) {
        this.uuid = UUID.randomUUID();
        generateRandomObjective(questLevel);
    }

    public QuestObjectives(UUID uuid, List<Objective> objectives) {
        this.uuid = uuid;
        this.objectives = objectives;
    }

    /**
     * Used for custom quests
     *
     * @param customQuestReward Predetermined Quest Reward
     */
    public QuestObjectives(QuestReward customQuestReward) {
        this.uuid = UUID.randomUUID();
        this.questReward = customQuestReward;
    }

    private void generateRandomObjective(int questLevel) {
        int killAmount = ThreadLocalRandom.current().nextInt(1 + questLevel, 1 + questLevel * 10);
        EntityType entityType = QuestsConfig.getQuestEntityTypes().get(ThreadLocalRandom.current().nextInt(QuestsConfig.getQuestEntityTypes().size()));
        KillObjective killObjective = new DynamicKillObjective(killAmount, entityType, questLevel * 10);
        this.objectives = Collections.singletonList(killObjective);
    }

    /**
     * Player-data persistence only: rebuilds saved objectives exactly as stored, including whether the
     * objectives-completed event already fired and whether an admin forced the quest over.
     */
    public static QuestObjectives restore(UUID uuid, List<Objective> objectives, QuestReward questReward,
                                          boolean over, boolean turnedIn, boolean forceOver) {
        QuestObjectives restored = new QuestObjectives(uuid, objectives);
        restored.questReward = questReward;
        restored.over = over;
        restored.turnedIn = turnedIn;
        restored.forceOver = forceOver;
        return restored;
    }

    /** Player-data persistence only: links restored objectives to their quest without regenerating them. */
    public void attachRestoredQuest(Quest quest) {
        this.quest = quest;
    }

    /** Player-data persistence only: whether the objectives-completed event already fired for this quest. */
    public boolean isCompletionRecorded() {
        return over;
    }

    /** Player-data persistence only: whether an admin forced this quest over. */
    public boolean isForceOver() {
        return forceOver;
    }

    public void setQuest(Quest quest) {
        this.quest = quest;
        if (quest instanceof CustomQuest)
            this.objectives = CustomObjectivesParser.processCustomObjectives((CustomQuest) quest);
    }

    /**
     * Returns whether all the objectives have been cleared, meaning that the quest is over
     *
     * @return
     */
    public boolean isOver() {
        //used by the force bypass
        if (forceOver) return true;
        boolean checkOver = true;
        for (Objective objective : objectives) {
            if (objective == null) {
                return false;
            }
            if (!objective.isObjectiveCompleted()) {
                checkOver = false;
                break;
            }
        }
        return checkOver;
    }

    public void updateQuestStatus(UUID playerUUID) {
        //This checks if the player managed to try to progress an already over and turned in quest, which would reward them again.
        //This would in theory only be possible for quests that display the "completed" status, but should still be inaccessible in theory.
        if (turnedIn) return;
        if (over) return;
        if (!isOver()) return;
        over = true;
        QuestObjectivesCompletedEvent questObjectivesCompletedEvent = new QuestObjectivesCompletedEvent(Bukkit.getPlayer(playerUUID), quest);
        new EventCaller(questObjectivesCompletedEvent);
    }


    public void displayTemporaryObjectivesScoreboard(Player player) {
        if (!QuestsConfig.isUseQuestScoreboards()) return;
        if (scoreboardHiddenForDialogue(player)) return;
        if (PartySidebar.isEnabled() && PartyManager.isInParty(player.getUniqueId())) {
            PartySidebar.showTemporaryQuest(
                    player,
                    ChatColorConverter.convert(getQuest().getQuestName()),
                    getScoreboardObjectiveText(),
                    20 * 20);
            return;
        }
        SimpleScoreboard.temporaryScoreboard(player, ChatColorConverter.convert(getQuest().getQuestName()), getScoreboardObjectiveText(), 20 * 20, () -> {
            // A tracked quest owns the sidebar again once this board's time is up.
            QuestTracking tracking = QuestTracking.getPlayerTrackingQuests().get(player.getUniqueId());
            if (tracking != null && player.isOnline()) tracking.refreshScoreboard();
            else SimpleScoreboard.clearScoreboard(player);
        });
    }

    public void displayLazyObjectivesScoreboard(Player player) {
        if (!QuestsConfig.isUseQuestScoreboards()) return;
        if (scoreboardHiddenForDialogue(player)) return;
        if (PartySidebar.isEnabled() && PartyManager.isInParty(player.getUniqueId())) {
            PartySidebar.refresh(player);
            return;
        }
        SimpleScoreboard.updateScoreboard(player, ChatColorConverter.convert(getQuest().getQuestName()), getScoreboardObjectiveText());
    }

    // While quest dialogue is active the scoreboard is suppressed; otherwise progressing an objective by
    // talking to an NPC (which fires the dialogue) would re-show the sidebar on top of the dialogue box.
    private boolean scoreboardHiddenForDialogue(Player player) {
        return QuestsConfig.isHideQuestScoreboardDuringQuestDialogue()
                && QuestDialogueBossBarManager.hasActiveSession(player);
    }

    public List<String> getScoreboardObjectiveText() {
        List<String> strings = new ArrayList<>();
        if (!isOver()) {
            for (Objective objective : objectives)
                if (objective != null) strings.add(QuestsConfig.getQuestScoreboardProgressionLine(objective));
        } else {
            if (quest.getQuestTaker() == null) return strings;
            NPCsConfigFields npCsConfigFields = NPCsConfig.getNpcEntities().get(quest.getQuestTaker());
            if (npCsConfigFields == null) return strings;
            strings.add(QuestsConfig.getQuestTurnInObjective().replace("$npcName", npCsConfigFields.getName() == null ? "" : npCsConfigFields.getName()));
        }
        return strings;
    }

    /**
     * Adapts this quest's objectives to a new mob level.
     * Used when a player enters a dynamic dungeon with a specific level selection.
     *
     * @param newMobLevel The new mob level from the dynamic dungeon
     */
    public void adaptToLevel(int newMobLevel) {
        for (Objective objective : objectives) {
            if (objective instanceof DynamicKillObjective dynamicKillObjective) {
                dynamicKillObjective.adaptToLevel(newMobLevel);
            }
        }
    }

}
