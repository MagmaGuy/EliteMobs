package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class StavesSunfallConfig extends SkillBonusConfigFields {
    public StavesSunfallConfig() {
        super("staves_sunfall.yml", true, "&6Sunfall",
              List.of("&7Your next fireball every 20", "&7seconds lands with triple force."),
              SkillType.STAVES, SkillBonusType.COOLDOWN, 4, Material.SUNFLOWER);
        this.loreTemplates = List.of(
                "&7Bonus: &f+$bonus% fireball damage",
                "&7Cooldown: &f$cooldown seconds",
                "&8Every target in the blast"
        );
        this.formattedBonusTemplate = "+$bonus% fireball every $cooldowns";
    }
}
