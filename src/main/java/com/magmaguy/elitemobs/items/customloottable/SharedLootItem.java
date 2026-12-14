package com.magmaguy.elitemobs.items.customloottable;

import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.skills.CombatLevelCalculator;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;

/** One vote, with the original roll for fallback and a stable preview at each recipient level. */
public final class SharedLootItem {
    private final ItemStack original;
    private final IntFunction<ItemStack> atTier;
    private final int tierOffset;
    private final Map<Integer, ItemStack> previews;

    private SharedLootItem(ItemStack original, IntFunction<ItemStack> atTier, int rewardLevel, int tier) {
        this.original = original;
        this.atTier = atTier;
        this.tierOffset = tier - rewardLevel;
        previews = atTier == null ? Map.of() : new HashMap<>();
        if (atTier != null) previews.put(tier, original);
    }

    public static SharedLootItem fixed(ItemStack item) {
        return new SharedLootItem(item, null, 0, 0);
    }

    /** Choose the item once. Only its level-dependent construction varies between voters. */
    public static SharedLootItem roll(EliteEntity source, int rewardLevel, int tier, IntFunction<ItemStack> atTier) {
        ItemStack original = atTier.apply(tier);
        return source.isScaledCombat() && original != null
                ? new SharedLootItem(original, atTier, rewardLevel, tier) : fixed(original);
    }

    public ItemStack original() {
        return original;
    }

    ItemStack forPlayer(Player player) {
        if (atTier == null) return original;
        int tier = Math.max(1, CombatLevelCalculator.calculateCombatLevel(player.getUniqueId()) + tierOffset);
        return previews.computeIfAbsent(tier, atTier::apply);
    }
}
