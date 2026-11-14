package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class HoesSoulDrainConfig extends SkillBonusConfigFields {
    public HoesSoulDrainConfig() {
        super("hoes_soul_drain.yml", true, "&5Soul Drain",
              List.of("&7Chance to drain health", "&7from enemies on hit."),
              SkillType.HOES, SkillBonusType.PROC, 1, Material.SOUL_SAND);
        this.loreTemplates = List.of(
                "&7Chance: &f$procChance%",
                "&7Drain: &f$drainPercent% of damage",
                "&7Heals you for damage dealt"
        );
        this.formattedBonusTemplate = "$drainPercent% Life Drain";
    }
}
