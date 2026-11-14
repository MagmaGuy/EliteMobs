package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class SpearsVanguardConfig extends SkillBonusConfigFields {
    public SpearsVanguardConfig() {
        super("spears_vanguard.yml", true, "&bVanguard",
              List.of("&7Charge forward, damaging", "&7enemies in your path. 10-15s CD."),
              SkillType.SPEARS, SkillBonusType.COOLDOWN, 3, Material.FEATHER);
        this.loreTemplates = List.of(
                "&7Damage: &f$damage%",
                "&7Distance: &f$distance blocks",
                "&7Cooldown: &f$cooldowns"
        );
        this.formattedBonusTemplate = "Charge $damage% (CD: $cooldowns)";
    }
}
