package com.magmaguy.elitemobs.skills.bonuses.skills.tridents;

import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonus;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import com.magmaguy.elitemobs.skills.bonuses.interfaces.ProcSkill;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Undertow (PROC) - Trident attacks have a chance to pull targets toward the player.
 * Tier 3 unlock.
 */
public class UndertowSkill extends SkillBonus implements ProcSkill {

    public static final String SKILL_ID = "tridents_undertow";
    private static final double BASE_PROC_CHANCE = 0.20; // 20% plus 0.2% per skill level
    // Pull strength: 1.0 plus (1.0 + 0.02 per skill level), so 3.0 at level 50
    private static final double BASE_PULL_STRENGTH = 1.0;
    private static final double PULL_CURVE_BASE = 1.0;
    private static final double PULL_CURVE_PER_LEVEL = 0.02;

    // Track which players have this skill active
    private static final Set<UUID> activePlayers = ConcurrentHashMap.newKeySet();

    public UndertowSkill() {
        super(SkillType.TRIDENTS, 50, "Undertow",
              "Trident attacks have a chance to pull targets toward the player.",
              SkillBonusType.PROC, 3, SKILL_ID);
    }

    @Override
    public double getProcChance(int skillLevel) {
        return scaled(BASE_PROC_CHANCE, 0.002, 1.0, skillLevel);
    }

    @Override
    public void onProc(Player player, Object context) {
        if (!(context instanceof EliteMobDamagedByPlayerEvent event)) return;

        EliteEntity eliteEntity = event.getEliteMobEntity();
        if (eliteEntity == null || eliteEntity.getLivingEntity() == null) return;

        LivingEntity target = eliteEntity.getLivingEntity();
        int skillLevel = getPlayerSkillLevel(player);

        // Pull target toward player
        double pullStrength = calculatePullStrength(skillLevel);
        Vector direction = player.getLocation().toVector()
                .subtract(target.getLocation().toVector());
        // Check for zero/near-zero vector to avoid NaN from normalize()
        if (direction.lengthSquared() < 0.001) {
            // Player and target at same location - skip pull
            return;
        }
        direction.normalize().multiply(pullStrength);
        direction.setY(0.2);
        target.setVelocity(direction);
    }

    private double calculatePullStrength(int skillLevel) {
        return BASE_PULL_STRENGTH + scaled(PULL_CURVE_BASE, PULL_CURVE_PER_LEVEL, 10.0, skillLevel);
    }

    private int getPlayerSkillLevel(Player player) {
        return com.magmaguy.elitemobs.skills.bonuses.SkillBonusRegistry.getPlayerSkillLevel(player, SkillType.TRIDENTS);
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
        double pullStrength = calculatePullStrength(skillLevel);
        return applyLoreTemplates(Map.of(
                "procChance", String.format("%.1f", procChance),
                "pullStrength", String.format("%.1f", pullStrength)
        ));
    }

    @Override
    public double getBonusValue(int skillLevel) {
        // This is the pull strength (a velocity), not a damage fraction - see affectsDamage().
        return calculatePullStrength(skillLevel);
    }

    @Override
    public boolean affectsDamage() {
        return false; // Pulls the target via onProc, doesn't modify main hit damage
    }

    @Override
    public String getFormattedBonus(int skillLevel) {
        return applyFormattedBonusTemplate(Map.of(
                "pullStrength", String.format("%.1f", calculatePullStrength(skillLevel)),
                "procChance", String.format("%.1f", getProcChance(skillLevel) * 100)
        ));
    }

    @Override
    public void shutdown() {
        activePlayers.clear();
    }
}
