package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class HoesSpectralScytheConfig extends SkillBonusConfigFields {
    public HoesSpectralScytheConfig() {
        super("hoes_spectral_scythe.yml", true, "&bSpectral Scythe",
              List.of("&7Launch a spectral scythe", "&7projectile. 13-16s CD."),
              SkillType.HOES, SkillBonusType.COOLDOWN, 4, Material.PHANTOM_MEMBRANE);
        this.loreTemplates = List.of(
                "&7Damage: &f$damagePercent% weapon damage",
                "&7Range: &f$range blocks",
                "&7Cooldown: &f$cooldown seconds",
                "&7Pierces through enemies"
        );
        this.formattedBonusTemplate = "$damagePercent% Projectile Damage";
    }
}
