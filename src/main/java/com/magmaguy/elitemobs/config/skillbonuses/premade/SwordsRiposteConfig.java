package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class SwordsRiposteConfig extends SkillBonusConfigFields {
    public SwordsRiposteConfig() {
        super("swords_riposte.yml", true, "&6Riposte",
              List.of("&7After blocking an attack, your next", "&7attack deals bonus damage."),
              SkillType.SWORDS, SkillBonusType.COOLDOWN, 2, Material.SHIELD);
        this.loreTemplates = List.of(
                "&7Bonus Damage: &f+$damage%",
                "&7Cooldown: &f$cooldown" + "s",
                "&7Block to activate, then attack within 3s"
        );
        this.formattedBonusTemplate = "+$damage% Riposte Damage";
    }
}
