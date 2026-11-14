package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class MacesAvatarOfJudgmentConfig extends SkillBonusConfigFields {
    public MacesAvatarOfJudgmentConfig() {
        super("maces_avatar_of_judgment.yml", true, "&e&lAvatar of Judgment",
              List.of("&7Become an avatar of divine wrath.", "&7Massive damage boost for 10s. 45-56s CD."),
              SkillType.MACES, SkillBonusType.COOLDOWN, 4, Material.NETHER_STAR);
        this.loreTemplates = List.of(
                "&7Damage Boost: &f+$damageBoost%",
                "&7Duration: &f10 seconds",
                "&7Cooldown: &f$cooldown" + "s"
        );
        this.formattedBonusTemplate = "+$damageBoost% for 10s (CD: $cooldown" + "s)";
    }
}
