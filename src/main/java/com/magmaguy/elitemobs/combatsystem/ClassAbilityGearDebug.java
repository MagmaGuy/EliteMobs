package com.magmaguy.elitemobs.combatsystem;

import com.magmaguy.elitemobs.advancedcombat.damage.AdvancedDamageScaling;
import com.magmaguy.elitemobs.advancedcombat.damage.ClassAbilityGear;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.utils.DebugMessage;
import org.bukkit.entity.Player;

/** The {@code /em debug} line, admin-only like the weapon formula lines, that explains a class ability hit's gear factor. */
public final class ClassAbilityGearDebug {
    private ClassAbilityGearDebug() {
    }

    public static void report(Player caster, String abilityId, EliteEntity target, int effectiveLevel, ClassAbilityGear gear) {
        if (caster == null || gear == null || target == null || !DebugMessage.isDebugEnabled(caster)) return;
        DebugMessage.send(caster, "§e[Ability gear] §7" + abilityId
                + " weaponLv=§f" + String.format("%.0f", gear.weaponLevel())
                + "§7 sharpness+power=§f" + gear.damageEnchantmentLevels()
                + "§7 (x" + String.format("%.3f", gear.enchantmentMultiplier()) + ")"
                + " affinity=§fx" + String.format("%.2f", gear.affinityMultiplier())
                + "§7 → gear factor §fx" + String.format("%.3f",
                AdvancedDamageScaling.classAbilityGearMultiplier(target, effectiveLevel, gear)));
    }
}
