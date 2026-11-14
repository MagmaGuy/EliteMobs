package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class CrossbowsExplosiveTipConfig extends SkillBonusConfigFields {
    public CrossbowsExplosiveTipConfig() {
        super("crossbows_explosive_tip.yml", true, "&cExplosive Tip",
              List.of("&7Chance for bolts to explode", "&7on impact, damaging nearby enemies."),
              SkillType.CROSSBOWS, SkillBonusType.PROC, 2, Material.TNT);
        this.loreTemplates = List.of(
                "&7Proc Chance: &f$procChance%",
                "&7AoE Damage: &f$aoeDamage%",
                "&7Radius: &f$radius blocks"
        );
        this.formattedBonusTemplate = "$aoeDamage% AoE damage";
    }
}
