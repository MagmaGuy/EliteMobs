package com.magmaguy.elitemobs.skills.bonuses.skills.tridents;

import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonus;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Poseidon's Favor (PASSIVE) - On hit, grants water breathing, dolphin's grace, and conduit power.
 * Also provides passive damage bonus.
 * Tier 2 unlock.
 */
public class PoseidonsFavorSkill extends SkillBonus {

    public static final String SKILL_ID = "tridents_poseidons_favor";
    private static final int BUFF_DURATION = 200; // 10 seconds
    // Both the Dolphin's Grace amplifier and the damage bonus follow 1.0 + 0.02 per skill level
    private static final double BASE_DAMAGE_BONUS = 0.10;
    private static final double FAVOR_CURVE_BASE = 1.0;
    private static final double FAVOR_CURVE_PER_LEVEL = 0.02;

    // Track which players have this skill active
    private static final Set<UUID> activePlayers = ConcurrentHashMap.newKeySet();

    public PoseidonsFavorSkill() {
        super(SkillType.TRIDENTS, 25, "Poseidon's Favor",
              "On hit, grants water breathing, dolphin's grace, and conduit power. Also provides passive damage bonus.",
              SkillBonusType.PASSIVE, 2, SKILL_ID);
    }

    /**
     * Called when player damages an entity with this skill active.
     * Grants water-based buffs to the player.
     */
    public void onHit(Player player, EliteMobDamagedByPlayerEvent event) {
        if (!isActive(player)) return;

        int skillLevel = getPlayerSkillLevel(player);
        int amplifier = calculateAmplifier(skillLevel);

        // Grant water breathing and dolphin's grace on hit
        player.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, BUFF_DURATION, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, BUFF_DURATION, amplifier));
        player.addPotionEffect(new PotionEffect(PotionEffectType.CONDUIT_POWER, BUFF_DURATION, 0));
    }

    private int calculateAmplifier(int skillLevel) {
        // Curve rounded down: Dolphin's Grace II at level 1, III at level 50, IV at level 100
        return (int) Math.floor(scaled(FAVOR_CURVE_BASE, FAVOR_CURVE_PER_LEVEL, 10.0, skillLevel));
    }

    private double calculateDamageBonus(int skillLevel) {
        // A tenth of the curve: +10.2% at level 1, +20% at level 50, +30% at level 100
        return BASE_DAMAGE_BONUS * scaled(FAVOR_CURVE_BASE, FAVOR_CURVE_PER_LEVEL, 10.0, skillLevel);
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
        int amplifier = calculateAmplifier(skillLevel);
        double damageBonus = calculateDamageBonus(skillLevel) * 100;
        return applyLoreTemplates(Map.of(
                "dolphinLevel", String.valueOf(amplifier + 1),
                "damageBonus", String.format("%.1f", damageBonus)
        ));
    }

    @Override
    public double getBonusValue(int skillLevel) {
        return calculateDamageBonus(skillLevel);
    }

    @Override
    public String getFormattedBonus(int skillLevel) {
        return applyFormattedBonusTemplate(Map.of(
                "damageBonus", String.format("%.1f", calculateDamageBonus(skillLevel) * 100)
        ));
    }

    @Override
    public void shutdown() {
        activePlayers.clear();
    }
}
