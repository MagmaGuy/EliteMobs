package com.magmaguy.elitemobs.skills.bonuses.skills.bows;

import com.magmaguy.elitemobs.utils.GameClock;
import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonus;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import com.magmaguy.elitemobs.skills.bonuses.interfaces.CooldownSkill;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dead Eye (COOLDOWN) - Massive damage on critical shots.
 * Tier 4 unlock.
 */
public class DeadEyeSkill extends SkillBonus implements CooldownSkill {

    public static final String SKILL_ID = "bows_dead_eye";
    private static final double BASE_COOLDOWN = 45; // seconds, 0.5% shorter per skill level, never below half
    private static final double BASE_DAMAGE_MULTIPLIER = 3.3; // 330% damage

    private static final Set<UUID> activePlayers = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> cooldownEndTimes = new ConcurrentHashMap<>();

    public DeadEyeSkill() {
        super(SkillType.BOWS, 75, "Dead Eye",
              "Critical shots deal massive bonus damage.",
              SkillBonusType.COOLDOWN, 4, SKILL_ID);
    }

    @Override
    public long getCooldownSeconds(int skillLevel) {
        return scaledCooldown(BASE_COOLDOWN, skillLevel);
    }

    @Override
    public boolean isOnCooldown(Player player) {
        return getRemainingCooldown(player) > 0L;
    }

    @Override
    public void startCooldown(Player player, int skillLevel) {
        UUID uuid = player.getUniqueId();
        cooldownEndTimes.put(uuid, GameClock.getCurrentTick() + getCooldownSeconds(skillLevel) * 20L);
    }

    @Override
    public long getRemainingCooldown(Player player) {
        Long endTime = cooldownEndTimes.get(player.getUniqueId());
        if (endTime == null) return 0;
        long remaining = endTime - GameClock.getCurrentTick();
        if (remaining <= 0L) cooldownEndTimes.remove(player.getUniqueId(), endTime);
        return Math.max(0L, (remaining + 19L) / 20L);
    }

    @Override
    public void endCooldown(Player player) {
        cooldownEndTimes.remove(player.getUniqueId());
    }

    @Override
    public void onActivate(Player player, Object event) {
        if (!(event instanceof EliteMobDamagedByPlayerEvent damageEvent)) return;

        // Visual effect only - damage is applied via getBonusValue in processOffensiveSkill
        if (damageEvent.getEliteMobEntity().getLivingEntity() != null) {
            damageEvent.getEliteMobEntity().getLivingEntity().getWorld().spawnParticle(
                    Particle.ENCHANTED_HIT, damageEvent.getEliteMobEntity().getLivingEntity().getLocation().add(0, 1, 0), 30, 0.5, 0.5, 0.5, 0.2);
        }
    }

    /**
     * Dead Eye is advertised - in its name, its description and its lore - as a critical-shot
     * payoff, but it never implemented the gate. Relying on the default {@code tryActivate} meant
     * the first arrow off cooldown always fired it, crit or not.
     *
     * @return true only on a critical strike, so a non-crit hit consumes neither the cooldown nor
     * the damage bonus.
     */
    @Override
    public boolean tryActivate(Player player, Object event) {
        if (!(event instanceof EliteMobDamagedByPlayerEvent damageEvent)) return false;
        if (!damageEvent.isCriticalStrike()) return false;
        onActivate(player, event);
        return true;
    }

    /**
     * 3.3x plus 0.05x per skill level (5.8x at level 50). The skill fires on a critical hit once
     * its cooldown is over: 45 seconds, 0.5% shorter per level (34 seconds at level 50).
     */
    private double getDamageMultiplier(int skillLevel) {
        return scaled(BASE_DAMAGE_MULTIPLIER, 0.05, skillLevel); // 330% base + 5% per level
    }

    @Override
    public void applyBonus(Player player, int skillLevel) { activePlayers.add(player.getUniqueId()); }
    @Override
    public void removeBonus(Player player) {
        activePlayers.remove(player.getUniqueId());
        endCooldown(player);
    }
    @Override
    public void onActivate(Player player) { activePlayers.add(player.getUniqueId()); }
    @Override
    public void onDeactivate(Player player) {
        activePlayers.remove(player.getUniqueId());
        endCooldown(player);
    }
    @Override
    public boolean isActive(Player player) { return activePlayers.contains(player.getUniqueId()); }

    @Override
    public List<String> getLoreDescription(int skillLevel) {
        return applyLoreTemplates(Map.of(
                "damageMultiplier", String.format("%.1f", getDamageMultiplier(skillLevel)),
                "cooldown", String.valueOf(getCooldownSeconds(skillLevel))
        ));
    }

    @Override
    public double getBonusValue(int skillLevel) { return getDamageMultiplier(skillLevel) - 1.0; }
    @Override
    public String getFormattedBonus(int skillLevel) {
        return applyFormattedBonusTemplate(Map.of(
                "damageMultiplier", String.format("%.1f", getDamageMultiplier(skillLevel))
        ));
    }
    @Override
    public void shutdown() {
        activePlayers.clear();
        cooldownEndTimes.clear();
    }
}
