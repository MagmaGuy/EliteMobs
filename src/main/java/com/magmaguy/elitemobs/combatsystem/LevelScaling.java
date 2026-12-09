package com.magmaguy.elitemobs.combatsystem;

import com.magmaguy.easyminecraftgoals.NMSAdapter;
import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Owns the live, playtested EliteMobs combat curve: exponential elite health plus the offensive
 * and defensive skill adjustments used by the damage pipelines. Advanced level-difference
 * damage modifiers intentionally do not live here.
 */
public class LevelScaling {

    // ========================================
    // CORE SCALING CONSTANTS
    // Modify these to adjust how level differences feel
    // ========================================

    /**
     * The base of the exponential scaling formula.
     * <p>
     * With a value of 2.0, power doubles every LEVELS_PER_POWER_DOUBLE levels.
     * <ul>
     *   <li>2.0 = Power doubles (default, recommended)</li>
     *   <li>1.5 = Power increases by 50%</li>
     *   <li>3.0 = Power triples (very punishing)</li>
     * </ul>
     */
    public static final double SCALING_BASE = 2.0;

    /**
     * How many levels difference results in power multiplication by SCALING_BASE.
     * <p>
     * With default values (SCALING_BASE=2.0, LEVELS_PER_POWER_DOUBLE=5):
     * <ul>
     *   <li>5 levels higher = 2x stronger</li>
     *   <li>10 levels higher = 4x stronger</li>
     *   <li>5 levels lower = 0.5x (half) strength</li>
     * </ul>
     * <p>
     * Adjusting this value:
     * <ul>
     *   <li>Lower value (e.g., 3) = Levels matter MORE, smaller viable range</li>
     *   <li>Higher value (e.g., 10) = Levels matter LESS, larger viable range</li>
     * </ul>
     */
    public static final double LEVELS_PER_POWER_DOUBLE = 5.0;

    /**
     * Fallback maximum mob health allowed.
     * <p>
     * EliteMobs writes this value to spigot.yml at startup under settings.attribute.maxHealth.max.
     * Runtime health clamping should use {@link #getMinecraftMaxHealth()} so it follows the server's active value.
     * <p>
     * Large and finite: a level 200 boss with a health multiplier of 15 needs about 3.6E13, and entity health is a
     * float, so an unbounded cap would let extreme levels overflow it.
     */
    public static final double DEFAULT_MINECRAFT_MAX_HEALTH = 1.0E15D;

    /** The spigot.yml key that holds the server's max health cap. */
    public static final String SPIGOT_MAX_HEALTH_KEY = "settings.attribute.maxHealth.max";

    private static final String SPIGOT_CONFIG_CLASS = "org.spigotmc.SpigotConfig";

    /** Where a server without spigot.yml (Paper 26.4 and newer) keeps the same cap, in config/paper-global.yml. */
    public static final String PAPER_MAX_HEALTH_KEY = "attributes.overrides.minecraft:max_health.max";

    /**
     * Resolves SpigotConfig.maxHealth once; the value itself is still read on every call so a re-applied cap shows
     * up immediately. Null when there is no Spigot server (pure unit tests).
     */
    private static final class SpigotMaxHealthField {
        private static final Field FIELD = resolve();

        private static Field resolve() {
            try {
                return Class.forName(SPIGOT_CONFIG_CLASS).getField("maxHealth");
            } catch (ReflectiveOperationException | LinkageError ignored) {
                return null;
            }
        }
    }

    public static double getMinecraftMaxHealth() {
        try {
            // Spigot applies the spigot.yml cap at startup and keeps the applied value here. The configuration can
            // already hold a higher cap that the server does not enforce yet.
            Field maxHealthField = SpigotMaxHealthField.FIELD;
            if (maxHealthField != null) {
                double activeMaxHealth = maxHealthField.getDouble(null);
                if (Double.isFinite(activeMaxHealth) && activeMaxHealth > 0D) return activeMaxHealth;
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Pure unit tests have no Spigot server; fall back to the configuration.
        }
        try {
            // A server without SpigotConfig (Paper 26.4 and newer) keeps the cap on the attribute alone.
            NMSAdapter adapter = NMSManager.getAdapter();
            if (adapter != null) {
                double activeMaxHealth = adapter.getMaxHealthCap();
                if (Double.isFinite(activeMaxHealth) && activeMaxHealth > 0D) return activeMaxHealth;
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Fall back to the configuration.
        }
        try {
            YamlConfiguration spigotConfig = spigotConfig();
            if (spigotConfig != null) {
                double configuredMaxHealth = spigotConfig.getDouble(SPIGOT_MAX_HEALTH_KEY, DEFAULT_MINECRAFT_MAX_HEALTH);
                if (Double.isFinite(configuredMaxHealth) && configuredMaxHealth > 0D) return configuredMaxHealth;
            }
        } catch (Exception ignored) {
            // Bukkit is not initialized in pure unit tests.
        }
        return DEFAULT_MINECRAFT_MAX_HEALTH;
    }

    /** The setting that holds the server's max health cap, as an admin looks for it: the key and its file. */
    public static String maxHealthSetting() {
        boolean spigotYml;
        try {
            spigotYml = spigotConfig() != null;
        } catch (RuntimeException noServer) {
            spigotYml = true;
        }
        return spigotYml ? SPIGOT_MAX_HEALTH_KEY + " in spigot.yml" : PAPER_MAX_HEALTH_KEY + " in config/paper-global.yml";
    }

    /** spigot.yml as the server holds it, or null on a server that has none (Paper 26.4 and newer). */
    private static YamlConfiguration spigotConfig() {
        try {
            return Bukkit.getServer().spigot().getConfig();
        } catch (LinkageError absent) {
            return null;
        }
    }

    /**
     * The startup step: raises a spigot.yml max health cap below {@link #DEFAULT_MINECRAFT_MAX_HEALTH} to that value,
     * saves spigot.yml and applies the cap to the running server. Installs written at the 2048 of earlier versions,
     * or at the server's default of 1024, are raised on their next start. A higher value is left alone.
     */
    public static void raiseServerMaxHealthCap() {
        YamlConfiguration spigotConfig = spigotConfig();
        if (spigotConfig == null) {
            raiseAttributeMaxHealthCap();
            return;
        }
        double configuredMaxHealth = spigotConfig.getDouble(SPIGOT_MAX_HEALTH_KEY);
        if (!Double.isFinite(configuredMaxHealth) || configuredMaxHealth < DEFAULT_MINECRAFT_MAX_HEALTH) {
            spigotConfig.set(SPIGOT_MAX_HEALTH_KEY, DEFAULT_MINECRAFT_MAX_HEALTH);
            try {
                File spigotConfigContainer = new File(MetadataHandler.PLUGIN.getDataFolder().getParentFile()
                        .getCanonicalFile().getParentFile(), "spigot.yml");
                spigotConfig.save(spigotConfigContainer);
                Logger.info("New default max health set correctly!");
            } catch (IOException e) {
                Logger.warn("Failed to save max health value! For the plugin to work correctly, you should increase "
                        + SPIGOT_MAX_HEALTH_KEY + " in spigot.yml to " + DEFAULT_MINECRAFT_MAX_HEALTH);
            }
        }
        // The server enforces the cap it started with, so a raised cap must be applied before elites use it.
        if (getMinecraftMaxHealth() < DEFAULT_MINECRAFT_MAX_HEALTH) {
            applySpigotAttributeCaps();
            if (getMinecraftMaxHealth() < DEFAULT_MINECRAFT_MAX_HEALTH)
                Logger.warn("Restart the server to apply the max health of " + DEFAULT_MINECRAFT_MAX_HEALTH
                        + " set in spigot.yml. Until then, elite health is capped at " + getMinecraftMaxHealth() + ".");
        }
    }

    /**
     * The startup step on a server without spigot.yml (Paper 26.4 and newer), where the cap lives on the attribute
     * and in config/paper-global.yml. Raises a lower cap in that file, as the spigot.yml step does, and on the
     * running server, because the file is only read at startup.
     */
    private static void raiseAttributeMaxHealthCap() {
        String setting = PAPER_MAX_HEALTH_KEY + " in config/paper-global.yml";
        PaperCap file = PaperCap.NO_FILE;
        try {
            File paperConfig = new File(MetadataHandler.PLUGIN.getDataFolder().getParentFile().getCanonicalFile()
                    .getParentFile(), "config" + File.separator + "paper-global.yml");
            file = raisePaperMaxHealthCap(paperConfig);
            if (file == PaperCap.RAISED) Logger.info("New default max health set correctly!");
        } catch (IOException | RuntimeException e) {
            Logger.warn("Failed to save max health value! For the plugin to work correctly, you should increase "
                    + setting + " to " + DEFAULT_MINECRAFT_MAX_HEALTH);
        }
        NMSAdapter adapter = NMSManager.getAdapter();
        double before = adapter == null ? -1D : adapter.getMaxHealthCap();
        if (before >= DEFAULT_MINECRAFT_MAX_HEALTH) return;
        if (adapter != null && adapter.raiseMaxHealthCap(DEFAULT_MINECRAFT_MAX_HEALTH)) {
            // Said only when the file could not take it: otherwise the next start has the cap from the beginning.
            if (file == PaperCap.NO_FILE)
                Logger.info("Raised the server's max health cap from " + before + " to " + DEFAULT_MINECRAFT_MAX_HEALTH
                        + " until it stops. To make it permanent, set " + setting + ".");
        } else {
            Logger.warn("Could not raise the server's max health cap. Restart the server to apply " + setting
                    + ". Until then, elite health is capped at " + getMinecraftMaxHealth() + ".");
        }
    }

    /** What {@link #raisePaperMaxHealthCap(File)} found: no file, a cap it raised, or one that was high enough. */
    enum PaperCap { NO_FILE, RAISED, SUFFICIENT }

    /**
     * Raises the max health cap in a paper-global.yml below {@link #DEFAULT_MINECRAFT_MAX_HEALTH} to that value and
     * saves the file. A higher value is left alone, and so is everything else in the file. A server that is not
     * Paper 26.4 or newer has no such file.
     */
    static PaperCap raisePaperMaxHealthCap(File paperConfig) throws IOException {
        if (!paperConfig.isFile()) return PaperCap.NO_FILE;
        YamlConfiguration config = new YamlConfiguration();
        // Paper writes long lines; Bukkit's default width would fold them.
        config.options().width(Integer.MAX_VALUE);
        try {
            config.load(paperConfig);
        } catch (org.bukkit.configuration.InvalidConfigurationException invalid) {
            throw new IOException(invalid);
        }
        double configured = config.getDouble(PAPER_MAX_HEALTH_KEY, -1D);
        if (Double.isFinite(configured) && configured >= DEFAULT_MINECRAFT_MAX_HEALTH) return PaperCap.SUFFICIENT;
        config.set(PAPER_MAX_HEALTH_KEY, DEFAULT_MINECRAFT_MAX_HEALTH);
        config.save(paperConfig);
        return PaperCap.RAISED;
    }

    /**
     * Re-applies Spigot's attribute caps from the in-memory spigot.yml. Spigot reads them only at startup, so a max
     * health cap EliteMobs raises later would otherwise wait for a restart. Check {@link #getMinecraftMaxHealth()}
     * afterwards; it still reports the old cap if the server could not re-apply it.
     */
    public static void applySpigotAttributeCaps() {
        try {
            Method attributeMaxes = Class.forName(SPIGOT_CONFIG_CLASS).getDeclaredMethod("attributeMaxes");
            attributeMaxes.setAccessible(true);
            attributeMaxes.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // The server keeps its startup cap until it restarts.
        }
    }

    // ========================================
    // CALCULATION METHODS
    // ========================================
    /**
     * Base HP constant for the exponential scaling formula.
     * <p>
     * This is tuned so that level 25 mobs have approximately 70 HP.
     * Formula: HP = BASE_MOB_HP * 2^(level / 5)
     * <p>
     * At level 25: 2.1875 * 2^5 = 2.1875 * 32 = 70 HP
     */
    public static final double BASE_MOB_HP = 2.1875;

    /**
     * Target number of hits for a player to die when fighting same-level content
     * with full appropriate gear and defensive skills.
     * <p>
     * This constant is used in boss damage scaling to ensure consistent difficulty.
     * At any level, a properly geared player should survive approximately this many
     * normal hits from same-level elite mobs.
     */
    public static final double TARGET_HITS_TO_KILL_PLAYER = 5.0;

    /**
     * Controls how fast the skill-based damage adjustment scales exponentially
     * in the defensive (elite→player) damage formula.
     * <p>
     * Formula: {@code skillAdjustment = 2^((mobLevel - armorSkillLevel) / SKILL_SCALING_RATE)}
     * <ul>
     *   <li>At +7.5 levels: damage doubles</li>
     *   <li>At +15 levels: damage quadruples</li>
     *   <li>At -7.5 levels: damage halves</li>
     * </ul>
     * <p>
     * This rate is mirrored by the offensive adjustment for a symmetric approved curve.
     */
    public static final double SKILL_SCALING_RATE = 7.5;

    // ========================================
    // OFFENSIVE FORMULA CONSTANTS (Player → Elite)
    // Mirror the defensive constants for symmetry
    // ========================================

    /**
     * Target number of sword hits to kill a standard elite mob (healthMultiplier=1.0)
     * at matched combat (weapon skill level == mob level, weapon level == mob level).
     * <p>
     * This is the core offensive balance constant. A mob with healthMultiplier=2.0
     * will take exactly 2× this many hits, at ALL levels.
     * <p>
     * Note: This is defined in sword hits (1.6 attacks/sec). Other melee weapons
     * use a tuned pacing factor in {@link WeaponOffenseCalculator#getAttackSpeedFactor}
     * instead of full theoretical DPS normalization.
     */
    public static final double TARGET_HITS_TO_KILL_MOB = 3.0;

    /**
     * Reference weapon attack speed used to define {@link #TARGET_HITS_TO_KILL_MOB}.
     * <p>
     * Sword speed is 1.6 attacks/sec. Other melee weapon speeds are compared against
     * this reference by {@link WeaponOffenseCalculator#getAttackSpeedFactor}.
     */
    public static final double REFERENCE_ATTACK_SPEED = 1.6;

    /**
     * Controls how fast the skill-based damage adjustment scales exponentially
     * in the offensive (player→elite) damage formula.
     * <p>
     * Formula: {@code skillAdjustment = 2^((weaponSkillLevel - mobLevel) / OFFENSIVE_SKILL_SCALING_RATE)}
     * <ul>
     *   <li>At +7.5 skill levels above mob: damage doubles</li>
     *   <li>At -7.5 skill levels below mob: damage halves</li>
     * </ul>
     * <p>
     * Matches the defensive {@link #SKILL_SCALING_RATE} for symmetric scaling.
     */
    public static final double OFFENSIVE_SKILL_SCALING_RATE = 7.5;

    private LevelScaling() {
        // Utility class - no instantiation
    }

    /**
     * Calculates mob health using pure exponential level scaling.
     * <p>
     * This replaces the old damage modifier system. Now level difficulty is
     * built directly into mob HP with a guaranteed ratio:
     * <ul>
     *   <li>+5 levels = EXACTLY 2x more HP</li>
     *   <li>-5 levels = EXACTLY 0.5x HP</li>
     *   <li>This holds true at ALL level ranges</li>
     * </ul>
     * <p>
     * The formula is purely exponential:
     * <pre>
     * HP = BASE_MOB_HP * 2^(level / 5)
     * </pre>
     *
     * @param level         The mob's level
     * @param baseEntityHP  The base HP from the entity type (unused in pure exponential, kept for API compatibility)
     * @return The calculated max health for the mob
     *
     * <h3>Example HP Values:</h3>
     * <table border="1">
     *   <tr><th>Level</th><th>HP</th><th>+5 Levels</th></tr>
     *   <tr><td>1</td><td>~2.5</td><td>→ 5 (2x)</td></tr>
     *   <tr><td>5</td><td>~4.4</td><td>→ 8.75 (2x)</td></tr>
     *   <tr><td>10</td><td>~8.75</td><td>→ 17.5 (2x)</td></tr>
     *   <tr><td>25</td><td>~70</td><td>→ 140 (2x)</td></tr>
     *   <tr><td>50</td><td>~2240</td><td>→ 4480 (2x)</td></tr>
     * </table>
     */
    public static double calculateMobHealth(int level, double baseEntityHP) {
        // Pure exponential scaling: guarantees +5 levels = exactly 2x HP at all levels
        double health = BASE_MOB_HP * Math.pow(SCALING_BASE, level / LEVELS_PER_POWER_DOUBLE);
        // Cap at Minecraft's maximum allowed health value
        return Math.min(health, getMinecraftMaxHealth());
    }


    // ========================================
    // OFFENSIVE FORMULA METHODS (Player → Elite)
    // ========================================

    /**
     * Calculates the base damage a player should deal per sword hit to a normalized
     * elite mob (healthMultiplier=1.0) at the given mob level.
     * <p>
     * {@code baseDamage = calculateMobHealth(mobLevel, 0) / TARGET_HITS_TO_KILL_MOB}
     * <p>
     * This ensures that at matched combat, a standard mob always takes exactly
     * {@link #TARGET_HITS_TO_KILL_MOB} sword hits to kill, at ALL levels.
     *
     * @param mobLevel The elite mob's level
     * @return The base damage per sword hit
     */
    public static double calculateBaseDamageToElite(int mobLevel) {
        return calculateMobHealth(mobLevel, 0) / TARGET_HITS_TO_KILL_MOB;
    }

    /**
     * Calculates the offensive skill adjustment multiplier.
     * <p>
     * {@code skillAdjustment = 2^((weaponSkillLevel - mobLevel) / OFFENSIVE_SKILL_SCALING_RATE)}
     * <p>
     * When skill level matches mob level, returns 1.0 (baseline).
     * When skill level is higher, returns > 1.0 (bonus damage).
     * When skill level is lower, returns < 1.0 (reduced damage).
     *
     * @param weaponSkillLevel The player's weapon skill level
     * @param mobLevel         The elite mob's level
     * @return The skill adjustment multiplier
     */
    public static double calculateOffensiveSkillAdjustment(int weaponSkillLevel, int mobLevel) {
        return Math.pow(2.0, (weaponSkillLevel - mobLevel) / OFFENSIVE_SKILL_SCALING_RATE);
    }

}
