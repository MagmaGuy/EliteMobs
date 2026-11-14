package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class AxesTimberConfig extends SkillBonusConfigFields {
    public AxesTimberConfig() {
        super("axes_timber.yml", true, "&2Timber!",
              List.of("&7Passive bonus damage", "&7on every axe hit."),
              SkillType.AXES, SkillBonusType.PASSIVE, 4, Material.OAK_LOG);
        this.loreTemplates = List.of(
                "&7Damage Bonus: &f+$damageBonus%"
        );
        this.formattedBonusTemplate = "+$damageBonus% Damage";
    }
}
