package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class ArmorRetaliationConfig extends SkillBonusConfigFields {
    public ArmorRetaliationConfig() {
        super("armor_retaliation.yml", true, "&cRetaliation",
              List.of("&7Chance to reflect damage", "&7back to attackers."),
              SkillType.ARMOR, SkillBonusType.PROC, 2, Material.CACTUS);
        this.loreTemplates = List.of(
                "&7Chance to reflect damage back to attackers",
                "&7Proc Chance: $procChance%",
                "&7Reflect Damage: $reflectDamage%"
        );
        this.formattedBonusTemplate = "$procChance% chance to reflect $reflectDamage% damage";
    }
}
