package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class AxesDevastatingBlowConfig extends SkillBonusConfigFields {
    public AxesDevastatingBlowConfig() {
        super("axes_devastating_blow.yml", true, "&4Devastating Blow",
              List.of("&7Chance to deal massive", "&7bonus damage on hit."),
              SkillType.AXES, SkillBonusType.PROC, 1, Material.NETHERITE_AXE);
        this.loreTemplates = List.of(
                "&7Proc Chance: &f$procChance%",
                "&7Damage: &f$damageMultiplier" + "x"
        );
        this.formattedBonusTemplate = "$damageMultiplier" + "x Damage (proc)";
    }
}
