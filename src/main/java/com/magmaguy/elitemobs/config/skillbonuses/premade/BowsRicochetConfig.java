package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class BowsRicochetConfig extends SkillBonusConfigFields {
    public BowsRicochetConfig() {
        super("bows_ricochet.yml", true, "&aRicochet",
              List.of("&7Arrows can bounce to", "&7hit nearby enemies."),
              SkillType.BOWS, SkillBonusType.PROC, 3, Material.SLIME_BALL);
        this.loreTemplates = List.of(
                "&7Proc Chance: &f$procChance%",
                "&7Ricochet Damage: &f$ricochetDamage%",
                "&7Range: &f$range blocks"
        );
        this.formattedBonusTemplate = "$ricochetDamage% ricochet damage";
    }
}
