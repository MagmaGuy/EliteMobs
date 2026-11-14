package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class AxesStaggerConfig extends SkillBonusConfigFields {
    public AxesStaggerConfig() {
        super("axes_stagger.yml", true, "&eStagger",
              List.of("&7Chance to stagger enemies,", "&7slowing and weakening them."),
              SkillType.AXES, SkillBonusType.PROC, 2, Material.SHIELD);
        this.loreTemplates = List.of(
                "&7Proc Chance: &f$procChance%",
                "&7Effect: &fSlowness + Weakness",
                "&7Duration: &f2 seconds"
        );
        this.formattedBonusTemplate = "$procChance% Stagger Chance";
    }
}
