package com.magmaguy.elitemobs.quests.rewards;

import com.magmaguy.elitemobs.config.AdvancedCombatSystemConfig;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.ProceduralItemGenerationSettingsConfig;
import com.magmaguy.elitemobs.config.QuestsConfig;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfig;
import com.magmaguy.elitemobs.items.ClassLootFamily;
import com.magmaguy.elitemobs.items.ClassLootSelection;
import com.magmaguy.elitemobs.items.ItemTagger;
import com.magmaguy.elitemobs.items.LootItemPolicy;
import com.magmaguy.elitemobs.items.customitems.CustomItem;
import com.magmaguy.elitemobs.items.itemconstructor.ItemConstructor;
import com.magmaguy.elitemobs.items.itemconstructor.MaterialGenerator;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.WeaponIdentityResolver;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Resolves a single authored reward before preview or delivery. The loot entry owns chance, count and delivery. */
public final class QuestWeaponReward {
    private QuestWeaponReward() {}

    public static ItemStack resolve(CustomItem source, ItemStack original, Player player) {
        if (original == null || player == null || !AdvancedCombatSystemConfig.isEnabled() || protectedItem(source))
            return original;
        SkillType weapon = WeaponIdentityResolver.progressionSkill(original);
        if (weapon == null) return original;
        var form = ClassLootSelection.activeClass(player);
        if (form == null || form.weaponAffinities().contains(weapon)) return original;
        // Use the rolled stack's actual level, including fixed levels, limited-item caps and player scaling.
        int level = ItemTagger.getStoredItemLevel(original);
        if (level < 1) return original;
        boolean soulbound = source.getCustomItemsConfigFields().isSoulbound();

        // Only use explicitly approved alternatives. Scanning every unique could award another quest's key
        // or a boss-exclusive item. An unavailable template cannot take away an earned reward.
        for (String filename : QuestsConfig.getClassWeaponRewardItems()) {
            CustomItem candidate = CustomItem.getCustomItem(filename);
            if (candidate == null || candidate == source || !LootItemPolicy.canReceive(candidate, player) || protectedItem(candidate)
                    || candidate.getCustomItemsConfigFields().isSoulbound() != soulbound
                    || (candidate.getItemType() == CustomItem.ItemType.CLASS_LOOT && !ClassLootSettingsConfig.enabled()))
                continue;
            try {
                ItemStack replacement = candidate.generateItemStackExact(level, player, null);
                if (replacement == null || ItemTagger.getStoredItemLevel(replacement) != level) continue;
                SkillType skill = WeaponIdentityResolver.progressionSkill(replacement);
                if (skill != null && form.weaponAffinities().contains(skill)) return replacement;
            } catch (RuntimeException | LinkageError unavailable) {
                Logger.warn("Could not generate quest weapon " + filename + ": " + unavailable.getMessage());
            }
        }

        if (!ProceduralItemGenerationSettingsConfig.isDoProceduralItemDrops()) return original;
        // Distribute different quests across the class's weapons without rerolling the family on every preview.
        var affinities = form.weaponAffinities();
        int first = Math.floorMod(source.getCustomItemsConfigFields().getFilename().hashCode(), affinities.size());
        for (int i = 0; i < affinities.size(); i++) {
            SkillType skill = affinities.get((first + i) % affinities.size());
            try {
                var type = MaterialGenerator.weaponForTier(skill, level);
                if (type == null) continue;
                String name = ItemSettingsConfig.getClassLootFamilyName(ClassLootFamily.valueOf(skill.name()));
                ItemStack replacement = ItemConstructor.constructProceduralItem(type, level, null, player, false, name, soulbound);
                if (replacement != null && ItemTagger.getStoredItemLevel(replacement) == level
                        && WeaponIdentityResolver.progressionSkill(replacement) == skill) return replacement;
            } catch (RuntimeException | LinkageError unavailable) {
                Logger.warn("Could not generate quest weapon for " + skill + ": " + unavailable.getMessage());
            }
        }
        return original;
    }

    private static boolean protectedItem(CustomItem item) {
        var fields = item.getCustomItemsConfigFields();
        return fields.getConsumable() != null || (fields.getScriptedItem() != null && !fields.getScriptedItem().isBlank())
                || CustomQuestsConfig.isFetchItem(fields.getFilename());
    }
}
