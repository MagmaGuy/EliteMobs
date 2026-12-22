package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig.Difficulty;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig.Rank;
import com.magmaguy.elitemobs.items.customitems.CustomItem;
import com.magmaguy.elitemobs.items.customloottable.EliteCustomLootEntry;
import com.magmaguy.elitemobs.items.itemconstructor.ClassLootItemConstructor;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.function.Predicate;

/** Common eligibility and construction. The caller decides who chooses and how the item is awarded. */
public record ClassLootPool(Difficulty difficulty, Rank rank) {
    public boolean eligible(EliteCustomLootEntry entry, Player player, Predicate<List<String>> difficultyFilter) {
        if (!entry.eligibleForReward(player, difficultyFilter)) return false;
        return !entry.isClassLoot() || ClassLootItemConstructor.available(
                CustomItem.getCustomItem(entry.getFilename()), difficulty, rank);
    }

    /**
     * Handcrafted equipment keeps its original constructor. Its weapon identity still determines affinity.
     * Armor without a classLootFamily and items that are not equipment suit every class.
     */
    public static boolean matches(EliteCustomLootEntry entry, ClassFormDefinition form) {
        var item = CustomItem.getCustomItem(entry.getFilename());
        if (item == null) return false;
        var fields = item.getCustomItemsConfigFields();
        ClassLootFamily family = fields.getClassLootFamily();
        if (family == null)
            family = ClassLootFamily.infer(fields.getMaterial(), fields.getWeaponType());
        return family == null || form == null || ClassLootSettingsConfig.preferences(form.id()).relevant(form, family);
    }

    public ItemStack construct(EliteCustomLootEntry entry, int level, Player owner, EliteEntity source, String sourceName) {
        if (!entry.isClassLoot()) return entry.generateItemStack(level, owner, source);
        return ClassLootItemConstructor.construct(CustomItem.getCustomItem(entry.getFilename()), level, difficulty,
                rank, source, owner, sourceName);
    }
}
