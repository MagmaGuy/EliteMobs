package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class ArmorLastStandConfig extends SkillBonusConfigFields {
    public ArmorLastStandConfig() {
        super("armor_last_stand.yml", true, "&4Last Stand",
              List.of("&7Survive fatal damage with", "&71 heart. 60-75s cooldown."),
              SkillType.ARMOR, SkillBonusType.COOLDOWN, 4, Material.TOTEM_OF_UNDYING);
        this.loreTemplates = List.of(
                "&7Survive a fatal blow once per cooldown",
                "&7Prevents death and restores you to 1 heart",
                "&7Cooldown: $cooldown"
        );
        this.formattedBonusTemplate = "Prevent death (CD: $cooldown)";
    }
}
