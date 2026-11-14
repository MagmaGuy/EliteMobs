package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class TridentsTidalSurgeConfig extends SkillBonusConfigFields {
    public TridentsTidalSurgeConfig() {
        super("tridents_tidal_surge.yml", true, "&9Tidal Surge",
              List.of("&7Create a wave that knocks", "&7back nearby enemies. 10-18s CD."),
              SkillType.TRIDENTS, SkillBonusType.COOLDOWN, 2, Material.WATER_BUCKET);
        this.loreTemplates = List.of(
                "&7Cooldown: &f$cooldowns",
                "&7Knockback: &f$knockback",
                "&7Radius: &f$radius blocks"
        );
        this.formattedBonusTemplate = "$knockback Knockback";
    }
}
