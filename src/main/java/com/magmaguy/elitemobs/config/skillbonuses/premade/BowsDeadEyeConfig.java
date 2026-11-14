package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class BowsDeadEyeConfig extends SkillBonusConfigFields {
    public BowsDeadEyeConfig() {
        super("bows_dead_eye.yml", true, "&4Dead Eye",
              List.of("&7Critical hits deal massive", "&7bonus damage. 23-28s cooldown."),
              SkillType.BOWS, SkillBonusType.COOLDOWN, 4, Material.ENDER_EYE);
        this.loreTemplates = List.of(
                "&7Damage Multiplier: &f$damageMultiplierx",
                "&7Cooldown: &f$cooldowns",
                "&7Triggers on critical hits"
        );
        this.formattedBonusTemplate = "$damageMultiplierx critical damage";
    }
}
