package com.magmaguy.elitemobs.skills.bonuses.skills.spears;

import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonus;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import com.magmaguy.elitemobs.skills.bonuses.interfaces.ConditionalSkill;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * First Strike (CONDITIONAL) - Bonus damage against full-health enemies.
 * Tier 1 unlock.
 */
public class FirstStrikeSkill extends SkillBonus implements ConditionalSkill {

    public static final String SKILL_ID = "spears_first_strike";
    private static final double BASE_DAMAGE_BONUS = 0.30; // 30% bonus damage plus 0.5% per skill level
    private static final double DAMAGE_BONUS_PER_LEVEL = 0.005;

    private static final Set<UUID> activePlayers = ConcurrentHashMap.newKeySet();

    public FirstStrikeSkill() {
        super(SkillType.SPEARS, 10, "First Strike",
              "Deal bonus damage to full-health enemies.",
              SkillBonusType.CONDITIONAL, 1, SKILL_ID);
    }

    @Override
    public boolean conditionMet(Player player, Object context) {
        if (!(context instanceof EliteMobDamagedByPlayerEvent event)) return false;
        EliteEntity eliteEntity = event.getEliteMobEntity();
        if (eliteEntity == null || eliteEntity.getLivingEntity() == null) return false;
        LivingEntity target = eliteEntity.getLivingEntity();
        // Only trigger when target is at full health
        return target.getHealth() >= target.getMaxHealth();
    }

    @Override
    public double getConditionalBonus(int skillLevel) {
        return getDamageBonus(skillLevel);
    }

    public double getDamageBonus(int skillLevel) {
        // Only full-health targets qualify: +55% at level 50, +80% at level 100
        return scaled(BASE_DAMAGE_BONUS, DAMAGE_BONUS_PER_LEVEL, 10.0, skillLevel);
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
        return applyLoreTemplates(Map.of("value", String.format("%.0f", getDamageBonus(skillLevel) * 100)));
    }

    @Override
    public double getBonusValue(int skillLevel) {
        return getDamageBonus(skillLevel);
    }

    @Override
    public String getFormattedBonus(int skillLevel) {
        return applyFormattedBonusTemplate(Map.of("value", String.format("%.0f", getDamageBonus(skillLevel) * 100)));
    }

    @Override
    public void shutdown() {
        activePlayers.clear();
    }
}
