package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class HoesDeathMarkConfig extends SkillBonusConfigFields {
    public HoesDeathMarkConfig() {
        super("hoes_death_mark.yml", true, "&8Death Mark",
              List.of("&7Mark enemies for death.", "&7Marked targets take bonus damage."),
              SkillType.HOES, SkillBonusType.PROC, 2, Material.WITHER_ROSE);
        this.loreTemplates = List.of(
                "&7Chance: &f$procChance%",
                "&7Mark Damage: &f+$damageBonus%",
                "&7Duration: &f15 seconds",
                "&7Marked enemies glow"
        );
        this.formattedBonusTemplate = "+$damageBonus% vs Marked";
    }
}
