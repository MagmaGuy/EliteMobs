package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class MacesShatterConfig extends SkillBonusConfigFields {
    public MacesShatterConfig() {
        super("maces_shatter.yml", true, "&eShatter",
              List.of("&7Slam the ground, damaging", "&7and slowing nearby enemies. 8-13s CD."),
              SkillType.MACES, SkillBonusType.COOLDOWN, 2, Material.CRACKED_STONE_BRICKS);
        this.loreTemplates = List.of(
                "&7Damage: &f$damage% weapon damage",
                "&7Radius: &f$radius blocks",
                "&7Slow Duration: &f3 seconds",
                "&7Cooldown: &f$cooldown" + "s"
        );
        this.formattedBonusTemplate = "AoE $damage% (CD: $cooldown" + "s)";
    }
}
