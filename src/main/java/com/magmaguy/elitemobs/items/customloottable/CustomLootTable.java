package com.magmaguy.elitemobs.items.customloottable;

import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.customarenas.CustomArenasConfigFields;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.config.customtreasurechests.CustomTreasureChestConfigFields;
import com.magmaguy.elitemobs.items.ItemConsumables;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import lombok.Getter;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.Serializable;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class CustomLootTable implements Serializable {
    private static final long serialVersionUID = -3145961375108085416L;


    @Getter
    private final List<CustomLootEntry> entries = new ArrayList<>();
    // Kept out of the ordinary drop loop even if an old caller invokes questDrop directly.
    @Getter
    private final List<CustomLootEntry> choices = new ArrayList<>();
    @Getter
    private int rewardChoices;
    @Getter
    private double rewardChoiceChance = 1;
    private final Map<Integer, List<CustomLootEntry>> waveRewards = new HashMap<>();
    private enum Source { STANDARD, QUEST, ARENA }

    public CustomLootTable() {
    }

    public CustomLootTable(CustomBossesConfigFields customBossesConfigFields) {
        List<Object> rawStrings = customBossesConfigFields.getUniqueLootList();
        parseConfig(rawStrings, customBossesConfigFields.getFilename(), Source.STANDARD);
    }

    public CustomLootTable(CustomTreasureChestConfigFields treasureChestConfigFields) {
        List<Object> rawStrings = treasureChestConfigFields.getLootList();
        parseConfig(rawStrings, treasureChestConfigFields.getFilename(), Source.STANDARD);
    }

    public CustomLootTable(CustomQuestsConfigFields questsConfigFields) {
        rewardChoices = questsConfigFields.getRewardChoices();
        rewardChoiceChance = questsConfigFields.getRewardChoiceChance();
        parseConfig(questsConfigFields.getCustomRewardsList(), questsConfigFields.getFilename(), Source.QUEST);
        if (choices.isEmpty()) rewardChoices = 0;
    }

    public CustomLootTable(CustomArenasConfigFields customArenasConfigFields) {
        List<Object> rawStrings = customArenasConfigFields.getRawArenaRewards();
        parseConfig(rawStrings, customArenasConfigFields.getFilename(), Source.ARENA);
    }

    private void parseConfig(List<?> lootTable, String filename, Source source) {
        if (lootTable == null) return;
        for (Object raw : lootTable) {
            try {
                if (raw instanceof String value && !value.contains("=")) {
                    String[] legacy = value.split(":", -1);
                    int scrapTier = legacy.length <= 3 ? ItemConsumables.retiredScrapTier(legacy[0]) : 0;
                    if (scrapTier > 0) {
                        Map<String, Object> definition = new LinkedHashMap<>();
                        if (legacy.length > 1) definition.put("chance", legacy[1]);
                        if (legacy.length > 2) definition.put("permission", legacy[2]);
                        new CurrencyCustomLootEntry(entries, retiredScrapReward(definition, scrapTier), filename);
                    } else new EliteCustomLootEntry(entries, value, filename);
                } else {
                    Map<String, Object> definition = CustomLootEntry.fields(raw);
                    if (source == Source.QUEST && definition.containsKey("choice")) {
                        String choice = String.valueOf(definition.remove("choice"));
                        if ("true".equalsIgnoreCase(choice)) {
                            if (rewardChoices == 0) rewardChoices = 1;
                            new EliteCustomLootEntry(choices, definition, filename);
                            continue;
                        }
                        if (!"false".equalsIgnoreCase(choice))
                            throw new IllegalArgumentException("choice must be true or false");
                    }
                    int scrapTier = ItemConsumables.retiredScrapTier(
                            definition.get("filename") instanceof String file ? file : null);
                    if (definition.containsKey("currencyamount"))
                        new CurrencyCustomLootEntry(entries, definition, filename);
                    else if (definition.containsKey("material") || definition.containsKey("type"))
                        new VanillaCustomLootEntry(entries, definition, filename);
                    else if (definition.containsKey("command"))
                        new CommandLootTable(entries, definition, filename);
                    else if (scrapTier > 0)
                        new CurrencyCustomLootEntry(entries, retiredScrapReward(definition, scrapTier), filename);
                    else new EliteCustomLootEntry(entries, definition, filename, source == Source.ARENA);
                }
            } catch (RuntimeException failure) {
                CustomLootEntry.errorMessage(String.valueOf(raw), filename, failure.getMessage());
            }
        }
        for (CustomLootEntry customLootEntry : entries) {
            if (customLootEntry.getWave() > 0) {
                if (this.waveRewards.get(customLootEntry.getWave()) != null) {
                    List<CustomLootEntry> rewards = this.waveRewards.get(customLootEntry.getWave());
                    rewards.add(customLootEntry);
                    this.waveRewards.put(customLootEntry.getWave(), rewards);
                } else waveRewards.put(customLootEntry.getWave(), new ArrayList<>(List.of(customLootEntry)));
            }
        }
    }

    /**
     * Elite scrap is retired, but content still lists it as a reward. Those entries pay the scrap's coin value,
     * multiplied by the amount they would have given, with their chance, wave and permission unchanged.
     */
    private static Map<String, Object> retiredScrapReward(Map<String, Object> definition, int scrapTier) {
        Map<String, Object> reward = new LinkedHashMap<>(definition);
        reward.remove("filename");
        reward.remove("difficultyid");
        long amount = reward.containsKey("amount") ? Long.parseLong(String.valueOf(reward.remove("amount"))) : 1L;
        long coins = Math.max(0L, amount) * ItemSettingsConfig.getRetiredScrapCoinValue(scrapTier);
        reward.put("currencyamount", (int) Math.min(Integer.MAX_VALUE, coins));
        return reward;
    }

    public void generateCurrencyEntry(int currencyAmount) {
        new CurrencyCustomLootEntry(entries, currencyAmount);
    }

    public void generateEliteEntry(ItemStack itemStack) {
        new ItemStackCustomLootEntry(entries, itemStack);
    }

    public void bossDrop(Player player, int level, Location dropLocation, EliteEntity eliteEntity) {
        bossDrop(player, level, dropLocation, eliteEntity, false);
    }

    public void bossDrop(Player player, int level, Location dropLocation, EliteEntity eliteEntity, boolean materialsOnly) {
        for (CustomLootEntry customLootEntry : entries) {
            // These entries belong to the one-per-contributor class roll, not independent death rolls.
            if (customLootEntry instanceof EliteCustomLootEntry custom && custom.isClassLoot()) continue;
            if (materialsOnly && (!(customLootEntry instanceof EliteCustomLootEntry custom) || custom.isEquipment()))
                continue;
            if (customLootEntry instanceof EliteCustomLootEntry custom
                    ? custom.willDrop(player, eliteEntity) : customLootEntry.willDrop(player)) {
                if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory()
                        && !(eliteEntity instanceof com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity instance
                        && instance.getDungeonInstance() == null))
                    customLootEntry.directDrop(level, player, eliteEntity);
                else {
                    customLootEntry.locationDrop(level, player, dropLocation, eliteEntity);
                }
            }
        }
    }

    public void treasureChestDrop(Player player, int chestLevel, Location dropLocation) {
        boolean anythingDropped = false;
        for (CustomLootEntry customLootEntry : entries)
            if (customLootEntry.willDrop(player)) {
                if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory()) {
                    anythingDropped |= customLootEntry.directDrop(chestLevel * 10, player);
                } else {
                    anythingDropped |= customLootEntry.locationDrop(chestLevel * 10, player, dropLocation);
                }
            }
        if (!anythingDropped)
            player.sendMessage(DefaultConfig.getTreasureChestNoDropMessage());
    }

    public void treasureChestDropAtLevel(Player player, int level, Location dropLocation) {
        boolean anythingDropped = false;
        for (CustomLootEntry customLootEntry : entries)
            if (customLootEntry.willDrop(player)) {
                if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory()) {
                    if (customLootEntry instanceof EliteCustomLootEntry eliteCustomLootEntry) {
                        int exactLevel = level;
                        if (eliteCustomLootEntry.isScalableItem())
                            exactLevel = Math.max(1, level + ThreadLocalRandom.current().nextInt(-1, 2));
                        anythingDropped |= eliteCustomLootEntry.directDropExactLevel(exactLevel, player);
                    }
                    else
                        anythingDropped |= customLootEntry.directDrop(level, player);
                } else {
                    if (customLootEntry instanceof EliteCustomLootEntry eliteCustomLootEntry) {
                        int exactLevel = level;
                        if (eliteCustomLootEntry.isScalableItem())
                            exactLevel = Math.max(1, level + ThreadLocalRandom.current().nextInt(-1, 2));
                        anythingDropped |= eliteCustomLootEntry.locationDropExactLevel(exactLevel, player, dropLocation);
                    }
                    else
                        anythingDropped |= customLootEntry.locationDrop(level, player, dropLocation);
                }
            }
        if (!anythingDropped)
            player.sendMessage(DefaultConfig.getTreasureChestNoDropMessage());
    }

    public void treasureChestDropScalableToPlayerLevel(Player player, int chestLevel, int playerLevel, Location dropLocation) {
        boolean anythingDropped = false;
        int defaultLevel = chestLevel * 10;
        for (CustomLootEntry customLootEntry : entries)
            if (customLootEntry.willDrop(player)) {
                if (customLootEntry instanceof EliteCustomLootEntry eliteCustomLootEntry &&
                        eliteCustomLootEntry.isScalableItem()) {
                    int scalableLevel = Math.max(1, playerLevel + ThreadLocalRandom.current().nextInt(-1, 2));
                    if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory())
                        anythingDropped |= eliteCustomLootEntry.directDropExactLevel(scalableLevel, player);
                    else
                        anythingDropped |= eliteCustomLootEntry.locationDropExactLevel(scalableLevel, player, dropLocation);
                    continue;
                }
                if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory())
                    anythingDropped |= customLootEntry.directDrop(defaultLevel, player);
                else
                    anythingDropped |= customLootEntry.locationDrop(defaultLevel, player, dropLocation);
            }
        if (!anythingDropped)
            player.sendMessage(DefaultConfig.getTreasureChestNoDropMessage());
    }

    public void questDrop(Player player, int questRewardLevel) {
        for (CustomLootEntry customLootEntry : entries)
            if (customLootEntry.willDrop(player)) customLootEntry.directDrop(questRewardLevel, player);
    }

    public List<ItemStack> previewQuestDrop(Player player, int questRewardLevel) {
        List<ItemStack> items = new ArrayList<>();
        for (CustomLootEntry customLootEntry : entries)
            if (customLootEntry.willDrop(player)) items.add(customLootEntry.previewDrop(questRewardLevel, player));
        return items;
    }

    public void arenaReward(Player player, int wave) {
        arenaReward(player, wave, 1);
    }

    /** Resolve at payout, keeping the shared loot definition reusable across runs and players. */
    public void arenaReward(Player player, int wave, int highestArenaMobLevel) {
        for (CustomLootEntry reward : waveRewards.getOrDefault(wave, List.of())) {
            if (!reward.willDrop(player)) continue;
            // Waves with no EliteMobs boss have no tracked level, so use the usual level 1 default.
            int level = reward instanceof EliteCustomLootEntry item && item.isDynamicArenaLevel()
                    ? Math.max(1, highestArenaMobLevel) : reward.getItemLevel();
            reward.directDrop(level, player);
        }
    }
}
