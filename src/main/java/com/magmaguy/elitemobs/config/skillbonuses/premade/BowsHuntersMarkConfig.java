package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class BowsHuntersMarkConfig extends SkillBonusConfigFields {
    public BowsHuntersMarkConfig() {
        super("bows_hunters_mark.yml", true, "&eHunter's Mark",
              List.of("&7Mark enemies with your arrows.", "&7Marked targets take bonus damage."),
              SkillType.BOWS, SkillBonusType.PROC, 2, Material.GLOW_INK_SAC);
        this.loreTemplates = List.of(
                "&7Proc Chance: &f$procChance%",
                "&7Mark Bonus: &f$markBonus% damage",
                "&7Duration: &f10 seconds"
        );
        this.formattedBonusTemplate = "+$markBonus% to marked targets";
    }
}
