package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class StavesConcussiveBlastConfig extends SkillBonusConfigFields {
    public StavesConcussiveBlastConfig() {
        super("staves_concussive_blast.yml", true, "&eConcussive Blast",
              List.of("&7Fireball hits can fling", "&7enemies away and slow them."),
              SkillType.STAVES, SkillBonusType.PROC, 1, Material.FIRE_CHARGE);
        this.loreTemplates = List.of(
                "&7Chance: &f$procChance%",
                "&7Knockback and Slowness II for 2s",
                "&8Fireball hits only"
        );
        this.formattedBonusTemplate = "$procChance% knockback and slow";
    }
}
