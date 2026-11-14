package com.magmaguy.elitemobs.config.skillbonuses.premade;

import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.Material;

import java.util.List;

public class WandsEchoBoltConfig extends SkillBonusConfigFields {
    public WandsEchoBoltConfig() {
        super("wands_echo_bolt.yml", true, "&bEcho Bolt",
              List.of("&7Missiles can echo and", "&7strike again."),
              SkillType.WANDS, SkillBonusType.PROC, 3, Material.ECHO_SHARD);
        this.loreTemplates = List.of(
                "&7Chance: &f$procChance%",
                "&7Repeats the hit 0.5s later"
        );
        this.formattedBonusTemplate = "$procChance% echo";
    }
}
