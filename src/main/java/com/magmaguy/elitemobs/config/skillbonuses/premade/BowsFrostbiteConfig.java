package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class BowsFrostbiteConfig extends SkillBonusConfigFields {
    public BowsFrostbiteConfig() {
        super("bows_frostbite.yml", true, "&bFrostbite",
              List.of("&7Arrows can freeze enemies,", "&7slowing their movement."),
              SkillType.BOWS, SkillBonusType.PROC, 1, Material.PACKED_ICE);
        this.loreTemplates = List.of(
                "&7Proc Chance: &f$procChance%",
                "&7Applies: &bSlowness &7and &8Mining Fatigue"
        );
        this.formattedBonusTemplate = "$procChance% proc chance";
    }
}
