package com.magmaguy.elitemobs.quests.rewards;

import com.magmaguy.elitemobs.config.ClassLootSettingsConfig;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig.Difficulty;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.items.ClassLootPool;
import com.magmaguy.elitemobs.items.ClassLootSelection;
import com.magmaguy.elitemobs.items.customloottable.*;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.quests.CustomQuest;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** One roll per accepted quest. The screen only ever receives copies of the awarded items. */
public final class QuestRewardOffer {
    private final ClassLootPool pool;
    private final int level;
    private final int required;
    private final List<Reward> included = new ArrayList<>();
    private final List<Reward> options = new ArrayList<>();
    private final Set<Reward> selections = new LinkedHashSet<>();

    public record Reward(CustomLootEntry entry, ItemStack item) {
        public ItemStack item() { return item.clone(); }
    }

    private QuestRewardOffer(int required, int level, ClassLootPool pool) {
        this.level = level;
        this.pool = pool;
        this.required = required;
    }

    // Each original drop gets one roll, regardless of how many weapon families the player can use.
    private static int rollPicks(CustomLootTable table) {
        double chance = table.getRewardChoiceChance();
        if (chance == 1) return table.getRewardChoices();
        if (chance == 0) return 0;
        int won = 0;
        for (int i = 0; i < table.getRewardChoices(); i++)
            if (ThreadLocalRandom.current().nextDouble() < chance) won++;
        return won;
    }

    private static Difficulty difficulty(CustomQuestsConfigFields fields, Player player) {
        if (!"AUTO".equals(fields.getClassLootDifficulty())) return Difficulty.valueOf(fields.getClassLootDifficulty());
        if (PlayerData.getMatchInstance(player) instanceof DungeonInstance dungeon)
            return ClassLootSettingsConfig.forDifficultyId(dungeon.getDifficultyID(), dungeon.getResolvedDifficultyID());
        return ClassLootSettingsConfig.defaultDifficulty();
    }

    static QuestRewardOffer roll(CustomQuest quest, Player player, int level, CustomLootTable table) {
        var fields = quest.getCustomQuestsConfigFields();
        var offer = new QuestRewardOffer(rollPicks(table), level, new ClassLootPool(difficulty(fields, player), fields.getClassLootRank()));
        offer.rollEntries(table.getEntries(), offer.included, player, quest.getQuestName());
        if (offer.required > 0) offer.rollEntries(table.getChoices(), offer.options, player, quest.getQuestName());
        return offer;
    }

    private boolean eligible(CustomLootEntry entry, Player player) {
        if (entry instanceof EliteCustomLootEntry custom)
            return pool.eligible(custom, player, ids -> custom.matchesDifficulty(player, null));
        return entry.getPermission().isEmpty() || player.hasPermission(entry.getPermission());
    }

    private void rollEntries(List<CustomLootEntry> entries, List<Reward> result, Player player, String source) {
        for (var entry : entries) {
            if (!eligible(entry, player) || !entry.willDrop(player)) continue;
            ItemStack item;
            if (entry instanceof EliteCustomLootEntry custom)
                item = pool.construct(custom, level, player, null, source);
            else if (entry instanceof CommandLootTable)
                item = new ItemStack(Material.PAPER); // Presence records the successful roll without storing command text.
            else item = entry.previewDrop(level, player);
            if (item != null && !item.getType().isAir()) result.add(new Reward(entry, item));
        }
    }

    public int required() { return required; }

    public List<Reward> included(Player player) {
        return included.stream().filter(r -> eligible(r.entry, player)).toList();
    }

    public List<Reward> options(Player player) {
        var form = ClassLootSelection.activeClass(player);
        return options.stream().filter(r -> eligible(r.entry, player))
                .filter(r -> ClassLootPool.matches((EliteCustomLootEntry) r.entry, form)).toList();
    }

    public void reconcile(List<Reward> available) {
        selections.retainAll(available);
        if (available.size() <= required) selections.addAll(available);
    }

    public boolean selected(Reward reward) { return selections.contains(reward); }
    public int selectedCount() { return selections.size(); }

    public void toggle(Reward reward) {
        if (selections.remove(reward)) return;
        if (required == 1) selections.clear();
        if (selections.size() < required) selections.add(reward);
    }

    public Claim claim() { return new Claim(this, Set.copyOf(selections)); }

    /** Recheck permissions, class, count and the identity of the prepared quest before consuming fetch items. */
    public record Claim(QuestRewardOffer offer, Set<Reward> selected) {
        public boolean valid(QuestReward reward, Player player) {
            if (reward.getOffer() != offer || !player.getUniqueId().equals(reward.getPlayerUUID())) return false;
            var available = offer.options(player);
            return selected.size() == Math.min(offer.required, available.size()) && available.containsAll(selected);
        }

        public void give(Player player) {
            for (var reward : offer.included(player)) offer.give(player, reward);
            for (var reward : selected) offer.give(player, reward);
        }
    }

    private void give(Player player, Reward reward) {
        if (reward.entry instanceof EliteCustomLootEntry custom)
            custom.deliverPrepared(player, reward.item);
        else reward.entry.directDrop(level, player);
    }

    /** The config still owns each entry. Save only its sampled stack, never a command to execute. */
    public record Snapshot(int level, Difficulty difficulty, int picks, List<ItemStack> items) {}

    public Snapshot snapshot(CustomLootTable table) {
        var items = new ArrayList<ItemStack>();
        var byEntry = new IdentityHashMap<CustomLootEntry, ItemStack>();
        for (var r : included) byEntry.put(r.entry, r.item());
        for (var r : options) byEntry.put(r.entry, r.item());
        for (var entry : table.getEntries()) items.add(byEntry.get(entry));
        for (var entry : table.getChoices()) items.add(byEntry.get(entry));
        return new Snapshot(level, pool.difficulty(), required, items);
    }

    static QuestRewardOffer restore(CustomLootTable table, CustomQuestsConfigFields fields, Snapshot snapshot) {
        if (snapshot.items.size() != table.getEntries().size() + table.getChoices().size()) return null;
        if (snapshot.picks < 0 || snapshot.picks > table.getRewardChoices()) return null;
        var offer = new QuestRewardOffer(snapshot.picks, snapshot.level, new ClassLootPool(snapshot.difficulty, fields.getClassLootRank()));
        var iterator = snapshot.items.iterator();
        restoreEntries(table.getEntries(), iterator, offer.included);
        restoreEntries(table.getChoices(), iterator, offer.options);
        return offer;
    }

    private static void restoreEntries(List<CustomLootEntry> entries, Iterator<ItemStack> saved, List<Reward> result) {
        for (var entry : entries) {
            ItemStack item = saved.next();
            if (item != null) result.add(new Reward(entry, item));
        }
    }
}
