package com.magmaguy.elitemobs.skills.bonuses.skills.maces;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DungeonsConfig;
import com.magmaguy.elitemobs.presentation.actionbar.ActionBarCompositor;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonus;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusRegistry;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import com.magmaguy.elitemobs.skills.bonuses.interfaces.CooldownSkill;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Avatar of Judgment (COOLDOWN) - Massive damage boost with visual effects for 10 seconds.
 * Tier 4 unlock.
 */
public class AvatarOfJudgmentSkill extends SkillBonus implements CooldownSkill {

    public static final String SKILL_ID = "maces_avatar_of_judgment";
    private static final double BASE_COOLDOWN_SECONDS = 90; // seconds, 0.5% shorter per skill level, never below half
    private static final int BUFF_DURATION_TICKS = 200; // 10 seconds

    /**
     * Skill level used when the skill's numbers are quoted, matching the rest of the skill
     * documentation.
     */
    public static final int REFERENCE_SKILL_LEVEL = 50;

    /**
     * Total damage multiplier while the Avatar buff is up: 2.0 plus 0.03 per skill level, so 2.03x at
     * level 1, 3.5x at {@link #REFERENCE_SKILL_LEVEL} and 5.0x at level 100. The buff lasts
     * {@value #BUFF_DURATION_TICKS} ticks (10 seconds) and the cooldown is 90 seconds, 0.5% shorter
     * per skill level (68 seconds at level 50, 45 seconds from level 100).
     * <p>
     * Read together with {@code EliteMobDamagedByPlayerEvent.applySkillBonuses()}, which merges
     * {@link #getDamageBoost(int)} as the multiplier itself (not as {@code 1.0 + x} the way the
     * mark/debuff bonuses are merged).
     */
    private static final double DAMAGE_BOOST_BASE = 2.0;
    private static final double DAMAGE_BOOST_PER_LEVEL = 0.03;

    private static final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();
    private static final Set<UUID> activePlayers = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, BukkitRunnable> buffTasks = new ConcurrentHashMap<>();

    public AvatarOfJudgmentSkill() {
        super(SkillType.MACES, 75, "Avatar of Judgment",
              "Become an avatar of divine wrath. Massive damage boost for 10 seconds.",
              SkillBonusType.COOLDOWN, 4, SKILL_ID);
    }

    @Override
    public long getCooldownSeconds(int skillLevel) {
        return scaledCooldown(BASE_COOLDOWN_SECONDS, skillLevel);
    }

    @Override
    public boolean isOnCooldown(Player player) {
        Long cooldownEnd = cooldowns.get(player.getUniqueId());
        if (cooldownEnd == null) return false;
        if (System.currentTimeMillis() >= cooldownEnd) {
            cooldowns.remove(player.getUniqueId());
            return false;
        }
        return true;
    }

    @Override
    public void startCooldown(Player player, int skillLevel) {
        long cooldownMs = getCooldownSeconds(skillLevel) * 1000L;
        cooldowns.put(player.getUniqueId(), System.currentTimeMillis() + cooldownMs);
    }

    @Override
    public long getRemainingCooldown(Player player) {
        Long cooldownEnd = cooldowns.get(player.getUniqueId());
        if (cooldownEnd == null) return 0;
        long remaining = (cooldownEnd - System.currentTimeMillis()) / 1000L;
        return Math.max(0, remaining);
    }

    @Override
    public void endCooldown(Player player) {
        cooldowns.remove(player.getUniqueId());
    }

    @Override
    public void onActivate(Player player, Object event) {
        activateAvatar(player);
    }

    /**
     * Activates the Avatar of Judgment transformation.
     */
    public void activateAvatar(Player player) {
        if (!isActive(player) || isOnCooldown(player)) return;

        int skillLevel = SkillBonusRegistry.getPlayerSkillLevel(player, SkillType.MACES);

        stopBuff(player.getUniqueId());

        // Apply visual buff effects
        player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, BUFF_DURATION_TICKS, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, BUFF_DURATION_TICKS, 0));

        // Initial transformation effect
        player.getWorld().playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1.0f, 1.5f);
        player.getWorld().spawnParticle(Particle.END_ROD,
            player.getLocation().add(0, 1, 0), 100, 1, 1, 1, 0.3);

        // Particle aura while active
        BukkitRunnable aura = new BukkitRunnable() {
            int ticksRemaining = BUFF_DURATION_TICKS;

            @Override
            public void run() {
                if (buffTasks.get(player.getUniqueId()) != this) {
                    cancel();
                    return;
                }
                if (ticksRemaining <= 0 || !player.isOnline()) {
                    buffTasks.remove(player.getUniqueId(), this);
                    if (player.isOnline()) {
                        ActionBarCompositor.show(player, ActionBarCompositor.Source.SKILL_FEEDBACK,
                                DungeonsConfig.getAvatarFadesMessage());
                    }
                    cancel();
                    return;
                }

                // Aura particles
                if (ticksRemaining % 5 == 0) {
                    double angle = (BUFF_DURATION_TICKS - ticksRemaining) * 0.3;
                    for (int i = 0; i < 2; i++) {
                        double x = Math.cos(angle + i * Math.PI) * 0.8;
                        double z = Math.sin(angle + i * Math.PI) * 0.8;
                        player.getWorld().spawnParticle(Particle.END_ROD,
                            player.getLocation().add(x, 1 + Math.sin(angle * 0.5) * 0.3, z),
                            1, 0, 0, 0, 0);
                    }
                }

                ticksRemaining -= 5;
            }
        };
        aura.runTaskTimer(MetadataHandler.PLUGIN, 0, 5);
        buffTasks.put(player.getUniqueId(), aura);

        startCooldown(player, skillLevel);
        incrementProcCount(player);
    }

    /**
     * Checks if the player currently has the Avatar buff active.
     */
    public static boolean hasAvatarBuff(Player player) {
        return buffTasks.containsKey(player.getUniqueId());
    }

    /**
     * The total damage multiplier applied while the Avatar buff is up.
     * <p>
     * This is the multiplier, not a bonus fraction - see {@link #DAMAGE_BOOST_BASE} for how it is
     * merged.
     */
    public double getDamageBoost(int skillLevel) {
        return scaled(DAMAGE_BOOST_BASE, DAMAGE_BOOST_PER_LEVEL, 10.0, skillLevel);
    }

    @Override
    public void applyBonus(Player player, int skillLevel) {
        activePlayers.add(player.getUniqueId());
    }

    @Override
    public void removeBonus(Player player) {
        activePlayers.remove(player.getUniqueId());
        stopBuff(player.getUniqueId());
        cooldowns.remove(player.getUniqueId());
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
    public boolean affectsDamage() {
        return false; // Avatar triggers as a side effect; damage boost is applied via hasAvatarBuff() check
    }

    @Override
    public List<String> getLoreDescription(int skillLevel) {
        return applyLoreTemplates(Map.of(
                "damageBoost", String.format("%.0f", (getDamageBoost(skillLevel) - 1) * 100),
                "cooldown", String.valueOf(getCooldownSeconds(skillLevel))
        ));
    }

    @Override
    public double getBonusValue(int skillLevel) {
        return getDamageBoost(skillLevel);
    }

    @Override
    public String getFormattedBonus(int skillLevel) {
        return applyFormattedBonusTemplate(Map.of(
                "damageBoost", String.format("%.0f", (getDamageBoost(skillLevel) - 1) * 100),
                "cooldown", String.valueOf(getCooldownSeconds(skillLevel))
        ));
    }

    @Override
    public void shutdown() {
        activePlayers.clear();
        buffTasks.values().forEach(BukkitRunnable::cancel);
        buffTasks.clear();
        cooldowns.clear();
    }

    private static void stopBuff(UUID playerId) {
        BukkitRunnable task = buffTasks.remove(playerId);
        if (task != null) task.cancel();
    }
}
