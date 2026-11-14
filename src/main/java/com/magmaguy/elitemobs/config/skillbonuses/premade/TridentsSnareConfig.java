package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class TridentsSnareConfig extends SkillBonusConfigFields {
    public TridentsSnareConfig() {
        super("tridents_snare.yml", true, "&bSnare",
              List.of("&7Chance to root enemies", "&7in place temporarily."),
              SkillType.TRIDENTS, SkillBonusType.PROC, 1, Material.COBWEB);
        this.loreTemplates = List.of(
                "&7Chance: &f$procChance%",
                "&7Slowness Level: &f$slownessLevel",
                "&7Duration: &f3 seconds"
        );
        this.formattedBonusTemplate = "Slowness $slownessLevel";
    }
}
