package com.magmaguy.elitemobs.skills.bonuses.skills.swords;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.config.DungeonsConfig;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonus;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusRegistry;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import com.magmaguy.elitemobs.skills.bonuses.interfaces.CooldownSkill;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vorpal Strike (COOLDOWN) - Critical attacks have a chance to deal massive bonus damage.
 * Only triggers on critical hits.
 * Tier 4 unlock.
 */
public class VorpalStrikeSkill extends SkillBonus implements CooldownSkill {

    public static final String SKILL_ID = "swords_vorpal_strike";
    private static final double BASE_COOLDOWN = 30; // seconds, 0.5% shorter per skill level, never below half
    private static final double BASE_DAMAGE_MULTIPLIER = 1.45; // 45% bonus damage

    private static final Map<UUID, BukkitRunnable> cooldownTasks = new ConcurrentHashMap<>();
    private static final Set<UUID> activePlayers = ConcurrentHashMap.newKeySet();

    public VorpalStrikeSkill() {
        super(SkillType.SWORDS, 75, "Vorpal Strike",
              "Critical hits can deal devastating bonus damage.",
              SkillBonusType.COOLDOWN, 4, SKILL_ID);
    }

    @Override
    public long getCooldownSeconds(int skillLevel) {
        return scaledCooldown(BASE_COOLDOWN, skillLevel);
    }

    @Override
    public boolean isOnCooldown(Player player) {
        return cooldownTasks.containsKey(player.getUniqueId());
    }

    @Override
    public void startCooldown(Player player, int skillLevel) {
        UUID uuid = player.getUniqueId();
        endCooldown(player);
        long seconds = getCooldownSeconds(skillLevel);

        BukkitRunnable expiry = new BukkitRunnable() {
            @Override
            public void run() {
                if (!cooldownTasks.remove(uuid, this)) return;
                Player p = org.bukkit.Bukkit.getPlayer(uuid);
                if (p == player && player.isOnline() && isActive(player)) {
                    p.sendMessage(DungeonsConfig.getVorpalStrikeReadyMessage());
                }
            }
        };
        expiry.runTaskLater(MetadataHandler.PLUGIN, seconds * 20L);
        cooldownTasks.put(uuid, expiry);
    }

    @Override
    public long getRemainingCooldown(Player player) {
        return 0; // Simplified
    }

    @Override
    public void endCooldown(Player player) {
        BukkitRunnable task = cooldownTasks.remove(player.getUniqueId());
        if (task != null) task.cancel();
    }

    @Override
    public void onActivate(Player player, Object event) {
        if (!(event instanceof EliteMobDamagedByPlayerEvent damageEvent)) return;

        // Only triggers on critical hits
        if (!damageEvent.isCriticalStrike()) return;

        int skillLevel = SkillBonusRegistry.getPlayerSkillLevel(player, SkillType.SWORDS);
        double multiplier = getDamageMultiplier(skillLevel);

        damageEvent.setDamage(damageEvent.getDamage() * multiplier);

        // Visual effects
        if (damageEvent.getEliteMobEntity().getLivingEntity() != null) {
            damageEvent.getEliteMobEntity().getLivingEntity().getWorld().spawnParticle(
                    Particle.CRIT,
                    damageEvent.getEliteMobEntity().getLivingEntity().getLocation().add(0, 1, 0),
                    30, 0.5, 0.5, 0.5, 0.3
            );
        }

        startCooldown(player, skillLevel);
        incrementProcCount(player);
        SkillBonus.sendSkillActionBar(player, this);
    }

    /**
     * A crit follow-up worth 1.45x plus 0.006x per skill level (1.75x at level 50), on a 30 second
     * cooldown that is 0.5% shorter per level (23 seconds at level 50).
     */
    private double getDamageMultiplier(int skillLevel) {
        // Base 1.45x + 0.006x per level, capped at 2.5x
        return scaled(BASE_DAMAGE_MULTIPLIER, 0.006, 2.5, skillLevel);
    }

    /**
     * Vorpal Strike only fires on critical hits, so the gate lives here: on a non-crit this
     * returns false without starting the cooldown, and the dispatcher consumes neither the
     * cooldown nor the proc feedback. On success the cooldown is started inside
     * {@link #onActivate(Player, Object)}, never by the dispatcher — the side-effect COOLDOWN
     * branch verifies the skill went on cooldown to detect that it actually fired.
     */
    @Override
    public boolean tryActivate(Player player, Object event) {
        if (!(event instanceof EliteMobDamagedByPlayerEvent damageEvent)) return false;
        if (!damageEvent.isCriticalStrike()) return false;
        if (isOnCooldown(player)) return false;
        onActivate(player, damageEvent);
        return true;
    }

    @Override
    public void applyBonus(Player player, int skillLevel) {
        activePlayers.add(player.getUniqueId());
    }

    @Override
    public void removeBonus(Player player) {
        UUID uuid = player.getUniqueId();
        activePlayers.remove(uuid);
        endCooldown(player);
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
        double multiplier = getDamageMultiplier(skillLevel);
        double cooldown = getCooldownSeconds(skillLevel);
        return applyLoreTemplates(Map.of(
                "multiplier", String.format("%.1f", multiplier),
                "cooldown", String.format("%.1f", cooldown)
        ));
    }

    @Override
    public double getBonusValue(int skillLevel) {
        return getDamageMultiplier(skillLevel);
    }

    @Override
    public String getFormattedBonus(int skillLevel) {
        return applyFormattedBonusTemplate(Map.of(
                "multiplier", String.format("%.1f", getDamageMultiplier(skillLevel)),
                "cooldown", String.format("%d", getCooldownSeconds(skillLevel))));
    }

    @Override
    public boolean affectsDamage() {
        // Only triggers on critical hits via onProc, not via generic damage multiplier
        return false;
    }

    @Override
    public void shutdown() {
        cooldownTasks.values().forEach(BukkitRunnable::cancel);
        cooldownTasks.clear();
        activePlayers.clear();
    }
}
