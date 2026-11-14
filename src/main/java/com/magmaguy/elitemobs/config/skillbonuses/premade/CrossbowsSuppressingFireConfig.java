package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class CrossbowsSuppressingFireConfig extends SkillBonusConfigFields {
    public CrossbowsSuppressingFireConfig() {
        super("crossbows_suppressing_fire.yml", true, "&7Suppressing Fire",
              List.of("&7Chance to weaken and slow", "&7enemies with your bolts."),
              SkillType.CROSSBOWS, SkillBonusType.PROC, 3, Material.COBWEB);
        this.loreTemplates = List.of(
                "&7Proc Chance: &f$procChance%",
                "&7Applies: &8Weakness &7and &bSlowness",
                "&7Duration: &f4 seconds"
        );
        this.formattedBonusTemplate = "$procChance% suppress chance";
    }
}
