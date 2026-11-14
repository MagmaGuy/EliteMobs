package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class AxesWoundConfig extends SkillBonusConfigFields {
    public AxesWoundConfig() {
        super("axes_wound.yml", true, "&cDeep Wound",
              List.of("&7Attacks cause heavy bleeding", "&7that deals damage over time."),
              SkillType.AXES, SkillBonusType.PROC, 1, Material.IRON_AXE);
        this.loreTemplates = List.of(
                "&7Proc Chance: &f$procChance%",
                "&7Bleed: &f$bleedPercent% of hit/tick",
                "&7Total DoT: &f$totalPercent% over 4s"
        );
        this.formattedBonusTemplate = "$totalPercent% bleed over 4s";
    }
}
