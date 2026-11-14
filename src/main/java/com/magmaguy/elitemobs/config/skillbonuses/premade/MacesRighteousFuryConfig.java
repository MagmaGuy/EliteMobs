package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class MacesRighteousFuryConfig extends SkillBonusConfigFields {
    public MacesRighteousFuryConfig() {
        super("maces_righteous_fury.yml", true, "&eRighteous Fury",
              List.of("&7Build fury stacks on hit,", "&7increasing your damage."),
              SkillType.MACES, SkillBonusType.STACKING, 1, Material.BLAZE_POWDER);
        this.loreTemplates = List.of(
                "&7Max Stacks: &f$maxStacks",
                "&7Damage/Stack: &f+$damagePerStack%",
                "&7Decay: &f2.5 seconds"
        );
        this.formattedBonusTemplate = "+$maxDamage% Max Damage";
    }
}
