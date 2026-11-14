package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class MacesConsecrationConfig extends SkillBonusConfigFields {
    public MacesConsecrationConfig() {
        super("maces_consecration.yml", true, "&eConsecration",
              List.of("&7Create holy ground that", "&7damages enemies within. 13-19s CD."),
              SkillType.MACES, SkillBonusType.COOLDOWN, 3, Material.GLOWSTONE);
        this.loreTemplates = List.of(
                "&7Damage/Second: &f$damagePerSecond",
                "&7Radius: &f$radius blocks",
                "&7Duration: &f5 seconds",
                "&7Cooldown: &f$cooldown" + "s"
        );
        this.formattedBonusTemplate = "$damagePerSecond DPS Zone (CD: $cooldown" + "s)";
    }
}
