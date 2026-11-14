package com.magmaguy.elitemobs.testing;

import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.elitemobs.combatsystem.DamageBreakdown;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Owns the optional detailed damage-breakdown diagnostic workflow. */
final class CombatBreakdownDiagnostics {

    private final CombatSimulator simulator;
    private final Player player;

    CombatBreakdownDiagnostics(CombatSimulator simulator, Player player) {
        this.simulator = simulator;
        this.player = player;
    }

    DamageBreakdown simulateMeleeAttack(String skillId) {
        LivingEntity target = simulator.getDummyEntity(skillId);
        if (target == null || !target.isValid()) return null;
        DamageBreakdown.startTracking(player);
        NMSManager.getAdapter().setDamageCooldownTicks(target, 0);
        player.attack(target);
        DamageBreakdown result = DamageBreakdown.stopTracking(player);
        if (result != null) result.compute();
        return result;
    }
}
