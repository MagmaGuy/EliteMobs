package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class TridentsLeviathanWrathConfig extends SkillBonusConfigFields {
    public TridentsLeviathanWrathConfig() {
        super("tridents_leviathan_wrath.yml", true, "&5Leviathan's Wrath",
              List.of("&7Unleash devastating AOE attack", "&7with lightning. 30-38s CD."),
              SkillType.TRIDENTS, SkillBonusType.COOLDOWN, 4, Material.NAUTILUS_SHELL);
        this.loreTemplates = List.of(
                "&7Cooldown: &f$cooldowns",
                "&7Damage Multiplier: &f$multiplierx",
                "&7Radius: &f$radius blocks",
                "&7Lightning strikes + AOE damage"
        );
        this.formattedBonusTemplate = "$multiplierx AOE Damage";
    }
}
