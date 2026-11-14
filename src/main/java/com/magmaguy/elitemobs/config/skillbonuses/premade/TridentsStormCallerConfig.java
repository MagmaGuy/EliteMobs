package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class TridentsStormCallerConfig extends SkillBonusConfigFields {
    public TridentsStormCallerConfig() {
        super("tridents_storm_caller.yml", true, "&eStorm Caller",
              List.of("&7Chance to strike enemies", "&7with lightning."),
              SkillType.TRIDENTS, SkillBonusType.PROC, 2, Material.LIGHTNING_ROD);
        this.loreTemplates = List.of(
                "&7Chance: &f$procChance%",
                "&7Lightning Damage: &f$lightningDamage%",
                "&7Strikes lightning effect"
        );
        this.formattedBonusTemplate = "+$lightningDamage% Lightning Damage";
    }
}
