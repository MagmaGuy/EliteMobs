package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class ArmorEvasionConfig extends SkillBonusConfigFields {
    public ArmorEvasionConfig() {
        super("armor_evasion.yml", true, "&fEvasion",
              List.of("&7Chance to completely", "&7dodge incoming attacks."),
              SkillType.ARMOR, SkillBonusType.PROC, 1, Material.FEATHER);
        this.loreTemplates = List.of(
                "&7Chance to completely dodge incoming attacks",
                "&7Evasion Chance: $procChance%"
        );
        this.formattedBonusTemplate = "$procChance% Evasion Chance";
    }
}
