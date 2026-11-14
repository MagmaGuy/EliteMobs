package com.magmaguy.elitemobs.skills.bonuses.skills.maces;

import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonus;
import com.magmaguy.elitemobs.skills.bonuses.SkillTargetMarks;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import com.magmaguy.elitemobs.skills.bonuses.interfaces.ProcSkill;
import com.magmaguy.elitemobs.skills.bonuses.interfaces.TargetDebuffBonus;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Judgment (PROC) - Mark enemies for judgment, causing them to take bonus damage.
 * Tier 2 unlock.
 */
public class JudgmentSkill extends SkillBonus implements ProcSkill, TargetDebuffBonus {

    public static final String SKILL_ID = "maces_judgment";
    private static final double BASE_PROC_CHANCE = 0.20; // 20% plus 0.2% per skill level
    private static final long MARK_DURATION = 10000; // 10 seconds
    private static final double BASE_DAMAGE_BONUS = 0.40; // 40% extra damage plus 0.5% per skill level
    private static final double DAMAGE_BONUS_PER_LEVEL = 0.005;

    private static final SkillTargetMarks marks = new SkillTargetMarks();
    private static final Set<UUID> activePlayers = ConcurrentHashMap.newKeySet();

    public JudgmentSkill() {
        super(SkillType.MACES, 25, "Judgment",
              "Mark enemies for judgment, causing them to take bonus damage.",
              SkillBonusType.PROC, 2, SKILL_ID);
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
        UUID entityUUID = target.getUniqueId();

        // Apply judgment mark
        marks.mark(player.getUniqueId(), target.getUniqueId(), MARK_DURATION);

        // Visual effects - golden glow
        target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, (int)(MARK_DURATION / 50), 0));
        target.getWorld().spawnParticle(Particle.END_ROD,
            target.getLocation().add(0, 1.5, 0), 20, 0.5, 0.5, 0.5, 0.05);
    }

    /**
     * Checks if a target is judged by this player.
     */
    public static boolean isJudged(LivingEntity target, Player player) {
        return marks.isMarkedBy(target.getUniqueId(), player.getUniqueId());
    }

    /**
     * Extra damage against a target this player judged: 40% plus 0.5% per skill level (+65% at
     * level 50, +90% at level 100). The 10 second mark is applied by a 20% + 0.2%/level proc.
     */
    public double getJudgmentDamageBonus(int skillLevel) {
        return scaled(BASE_DAMAGE_BONUS, DAMAGE_BONUS_PER_LEVEL, 10.0, skillLevel);
    }

    @Override
    public boolean appliesTo(LivingEntity target, Player attacker) {
        return isJudged(target, attacker);
    }

    @Override
    public SkillType levelSource() {
        return SkillType.MACES;
    }

    @Override
    public double bonusFor(Player attacker, LivingEntity target, int level) {
        return getJudgmentDamageBonus(level);
    }

    @Override
    public String debugLabel() {
        return "Judgment=";
    }

    @Override
    public void applyBonus(Player player, int skillLevel) {
        activePlayers.add(player.getUniqueId());
    }

    @Override
    public void removeBonus(Player player) {
        activePlayers.remove(player.getUniqueId());
        marks.clearSource(player.getUniqueId());
    }

    @Override
    public void onActivate(Player player) {
        activePlayers.add(player.getUniqueId());
    }

    @Override
    public void onDeactivate(Player player) {
        removeBonus(player);
    }

    @Override
    public boolean isActive(Player player) {
        return activePlayers.contains(player.getUniqueId());
    }

    @Override
    public List<String> getLoreDescription(int skillLevel) {
        return applyLoreTemplates(Map.of(
                "procChance", String.format("%.1f", getProcChance(skillLevel) * 100),
                "damageBonus", String.format("%.0f", getJudgmentDamageBonus(skillLevel) * 100)
        ));
    }

    @Override
    public double getBonusValue(int skillLevel) {
        // Bonus fraction applied to judged targets, not to the hit that applies the judgment - see affectsDamage().
        return getJudgmentDamageBonus(skillLevel);
    }

    @Override
    public boolean affectsDamage() {
        return false; // Proc applies the judgment, bonus checked separately on judged targets
    }

    @Override
    public String getFormattedBonus(int skillLevel) {
        return applyFormattedBonusTemplate(Map.of(
                "damageBonus", String.format("%.0f", getJudgmentDamageBonus(skillLevel) * 100)
        ));
    }

    @Override
    public void shutdown() {
        marks.clear();
        activePlayers.clear();
    }
}
