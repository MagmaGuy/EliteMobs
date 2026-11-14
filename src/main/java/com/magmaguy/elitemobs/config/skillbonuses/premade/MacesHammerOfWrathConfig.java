package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class MacesHammerOfWrathConfig extends SkillBonusConfigFields {
    public MacesHammerOfWrathConfig() {
        super("maces_hammer_of_wrath.yml", true, "&eHammer of Wrath",
              List.of("&7Deal massive damage to", "&7enemies below 30% health. 15-19s CD."),
              SkillType.MACES, SkillBonusType.COOLDOWN, 4, Material.NETHERITE_BLOCK);
        this.loreTemplates = List.of(
                "&7Damage: &f$damage%",
                "&7Threshold: &f<30% HP",
                "&7Cooldown: &f$cooldown" + "s"
        );
        this.formattedBonusTemplate = "$damage% vs Low HP (CD: $cooldown" + "s)";
    }
}
