package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class ArmorSecondWindConfig extends SkillBonusConfigFields {
    public ArmorSecondWindConfig() {
        super("armor_second_wind.yml", true, "&aSecond Wind",
              List.of("&7Heal when health drops", "&7below 25%. 30-45s cooldown."),
              SkillType.ARMOR, SkillBonusType.COOLDOWN, 3, Material.GOLDEN_APPLE);
        this.loreTemplates = List.of(
                "&7Automatically heal when health drops below 25%",
                "&7Heal Amount: $healAmount%",
                "&7Cooldown: $cooldown"
        );
        this.formattedBonusTemplate = "$healAmount% heal on low health (CD: $cooldown)";
    }
}
