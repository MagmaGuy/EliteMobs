package com.magmaguy.elitemobs.skills.bonuses.skills.tridents;

import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonus;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import com.magmaguy.elitemobs.skills.bonuses.interfaces.ProcSkill;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Impale (PROC) - Trident attacks have a chance to deal massive bonus damage.
 * Tier 1 unlock.
 * <p>
 * The class used to claim the bonus ignored armor. Nothing implemented that, and nothing could:
 * elite armor is purely cosmetic, and every vanilla damage modifier other than BASE is zeroed
 * before the formula runs (see {@code EliteMobDamagedByPlayerEvent.onEliteMobAttacked}), so
 * player-to-elite damage never passes through armor in the first place.
 */
public class ImpaleSkill extends SkillBonus implements ProcSkill {

    public static final String SKILL_ID = "tridents_impale";
    private static final double BASE_PROC_CHANCE = 0.20; // 20% plus 0.2% per skill level
    // Damage multiplier: 1.29 plus (0.50 + 0.01 per skill level), so 2.29x at level 50
    private static final double BASE_DAMAGE_MULTIPLIER = 1.29;
    private static final double MULTIPLIER_CURVE_BASE = 0.50;
    private static final double MULTIPLIER_CURVE_PER_LEVEL = 0.01;

    // Track which players have this skill active
    private static final Set<UUID> activePlayers = ConcurrentHashMap.newKeySet();

    public ImpaleSkill() {
        super(SkillType.TRIDENTS, 10, "Impale",
              "Trident attacks have a chance to deal massive bonus damage.",
              SkillBonusType.PROC, 1, SKILL_ID);
    }

    @Override
    public double getProcChance(int skillLevel) {
        return scaled(BASE_PROC_CHANCE, 0.002, 1.0, skillLevel);
    }

    @Override
    public void onProc(Player player, Object context) {
        // No side effect: the whole skill is the damage multiplier, which processOffensiveSkill
        // applies from getBonusValue on the same hit that rolled this proc.
    }

    private double calculateDamageMultiplier(int skillLevel) {
        return BASE_DAMAGE_MULTIPLIER + scaled(MULTIPLIER_CURVE_BASE, MULTIPLIER_CURVE_PER_LEVEL, 10.0, skillLevel);
    }

    @Override
    public void applyBonus(Player player, int skillLevel) {
        activePlayers.add(player.getUniqueId());
    }

    @Override
    public void removeBonus(Player player) {
        activePlayers.remove(player.getUniqueId());
    }

    @Override
    public void onActivate(Player player) {
        activePlayers.add(player.getUniqueId());
    }

    @Override
    public void onDeactivate(Player player) {
        activePlayers.remove(player.getUniqueId());
    }

    @Override
    public boolean isActive(Player player) {
        return activePlayers.contains(player.getUniqueId());
    }

    @Override
    public List<String> getLoreDescription(int skillLevel) {
        double procChance = getProcChance(skillLevel) * 100;
        double multiplier = calculateDamageMultiplier(skillLevel);
        return applyLoreTemplates(Map.of(
                "procChance", String.format("%.1f", procChance),
                "multiplier", String.format("%.1f", multiplier)
        ));
    }

    @Override
    public double getBonusValue(int skillLevel) {
        // Return the bonus portion only (e.g., 0.5 for a 1.5x multiplier).
        // processOffensiveSkill adds 1.0 + this, so total = the damage multiplier.
        return calculateDamageMultiplier(skillLevel) - 1.0;
    }

    @Override
    public String getFormattedBonus(int skillLevel) {
        return applyFormattedBonusTemplate(Map.of(
                "multiplier", String.format("%.1f", calculateDamageMultiplier(skillLevel)),
                "procChance", String.format("%.1f", getProcChance(skillLevel) * 100)
        ));
    }

    @Override
    public void shutdown() {
        activePlayers.clear();
    }
}
