package com.magmaguy.elitemobs.quests.rewards;

import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.instanced.MatchInstance;
import com.magmaguy.elitemobs.instanced.dungeons.DynamicDungeonInstance;
import com.magmaguy.elitemobs.items.LootTables;
import com.magmaguy.elitemobs.items.customloottable.CustomLootTable;
import com.magmaguy.elitemobs.items.customloottable.CustomLootEntry;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.quests.DynamicQuestLevel;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.objectives.Objective;
import com.magmaguy.elitemobs.quests.objectives.QuestObjectives;
import com.magmaguy.elitemobs.skills.CombatLevelCalculator;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.Serializable;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class QuestReward implements Serializable {
    private static final long serialVersionUID = -2611659941991762555L;

    @Getter
    private final int rewardLevel;
    @Getter
    private final UUID playerUUID;
    @Getter
    private CustomLootTable customLootTable = null;
    private boolean generateProceduralReward = false;
    @Getter
    private transient QuestRewardOffer offer;

    public boolean hasChoices() {
        return customLootTable != null && customLootTable.getRewardChoices() > 0;
    }

    public QuestRewardOffer prepareOffer(CustomQuest quest, Player player) {
        if (offer == null) {
            offer = QuestRewardOffer.roll(quest, player, getEffectiveRewardLevel(player), customLootTable);
            PlayerData.updateQuestStatus(playerUUID);
        }
        return offer;
    }

    public void restoreOffer(CustomQuestsConfigFields fields, QuestRewardOffer.Snapshot snapshot) {
        if (hasChoices()) offer = QuestRewardOffer.restore(customLootTable, fields, snapshot);
    }

    public QuestReward(int rewardLevel, QuestObjectives questObjectives, Player player) {
        this.rewardLevel = DynamicQuestLevel.clamp(rewardLevel);
        this.playerUUID = player.getUniqueId();
        int killAmount = questObjectives.getObjectives().stream().mapToInt(Objective::getTargetAmount).sum();
        int baselineReward = (int) (this.rewardLevel / 2D * killAmount);
        customLootTable = new CustomLootTable();
        customLootTable.generateCurrencyEntry(baselineReward);
        // Item reward is generated at reward time using the player's current level, not the quest level
        this.generateProceduralReward = true;
    }

    /**
     * This generates a list of custom quest rewards based on configuration file entries. It uses the following formats:
     * Custom Items: filename=X.yml:amount=Y:chance=Z
     * Vanilla Items: material=X:amount=Y:chance=Z
     */
    public QuestReward(CustomQuestsConfigFields customQuestsConfigFields, Player player) {
        this.rewardLevel = customQuestsConfigFields.getQuestLevel() * 10;
        this.playerUUID = player.getUniqueId();
        this.customLootTable = new CustomLootTable(customQuestsConfigFields);
    }

    private QuestReward(int rewardLevel, UUID playerUUID, CustomLootTable customLootTable, boolean generateProceduralReward) {
        this.rewardLevel = rewardLevel;
        this.playerUUID = playerUUID;
        this.customLootTable = customLootTable;
        this.generateProceduralReward = generateProceduralReward;
    }

    /**
     * Player-data persistence only: rebuilds a saved reward with its saved level and a loot table the caller rebuilt
     * from the reward's stored reference.
     */
    public static QuestReward restore(int rewardLevel, UUID playerUUID, CustomLootTable customLootTable,
                                      boolean generateProceduralReward) {
        return new QuestReward(rewardLevel, playerUUID, customLootTable, generateProceduralReward);
    }

    /** Player-data persistence only: whether turning in also generates a procedural item at the player's level. */
    public boolean isProceduralReward() {
        return generateProceduralReward;
    }

    /**
     * Gets the effective reward level. Uses the dynamic dungeon's selected level if the player is
     * in one, otherwise falls back to the player's combat level. Has a small chance of +1 bonus.
     */
    private int getEffectiveRewardLevel(Player player) {
        int level;
        // If in a dynamic dungeon, use the dungeon's selected level
        if (player != null) {
            MatchInstance matchInstance = PlayerData.getMatchInstance(player);
            if (matchInstance instanceof DynamicDungeonInstance dynamicDungeonInstance) {
                level = dynamicDungeonInstance.getSelectedLevel();
                if (ThreadLocalRandom.current().nextDouble() < 0.1) level++;
                return generateProceduralReward ? DynamicQuestLevel.clamp(level) : Math.max(1, level);
            }
        }
        // Fallback: use the player's combat level
        level = CombatLevelCalculator.calculateCombatLevel(playerUUID);
        if (ThreadLocalRandom.current().nextDouble() < 0.1) level++;
        return generateProceduralReward ? DynamicQuestLevel.clamp(level) : Math.max(1, level);
    }

    public void doRewards() {
        Player player = Bukkit.getPlayer(playerUUID);
        doRewards(player);
    }

    public void doRewards(Player player) {
        if (hasChoices()) return; // Choice quests must settle a validated offer through QuestCompleteEvent.
        if (player == null) {
            Logger.warn("Tried to give quest rewards to an offline or missing player with UUID " + playerUUID + ". Rewards were skipped to prevent an error.");
            return;
        }
        int effectiveLevel = getEffectiveRewardLevel(player);
        // Drop custom loot table entries (currency, custom items) at the player's level
        customLootTable.questDrop(player, effectiveLevel);
        // For dynamic quests, generate a procedural item reward at the player's level
        if (generateProceduralReward) {
            ItemStack itemReward = LootTables.generateItemStack(effectiveLevel, player, null);
            if (itemReward != null) {
                HashMap<Integer, ItemStack> leftOvers = player.getInventory().addItem(itemReward);
                leftOvers.values().forEach(leftOver -> player.getWorld().dropItem(player.getLocation(), leftOver));
            }
        }
    }

    public List<ItemStack> previewRewards() {
        return previewRewardEntries().stream().map(PreviewEntry::item).filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    /** One sampled preview, retaining entry identity after permission, difficulty and chance filtering. */
    public List<PreviewEntry> previewRewardEntries() {
        Player player = Bukkit.getPlayer(playerUUID);
        int effectiveLevel = getEffectiveRewardLevel(player);
        List<PreviewEntry> items = new ArrayList<>();
        if (customLootTable != null)
            for (CustomLootEntry entry : customLootTable.getEntries())
                if (entry.willDrop(player)) items.add(new PreviewEntry(entry, entry.previewDrop(effectiveLevel, player)));
        if (generateProceduralReward) {
            ItemStack itemReward = LootTables.generateItemStack(effectiveLevel, player, null);
            if (itemReward != null) items.add(new PreviewEntry(null, itemReward));
        }
        return items;
    }

    public record PreviewEntry(CustomLootEntry source, ItemStack item) {}

}
