package com.magmaguy.elitemobs.config;

import com.magmaguy.magmacore.config.ConfigurationFile;
import lombok.Getter;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;

/**
 * Configuration for the skill leveling system.
 */
public class SkillsConfig extends ConfigurationFile {

    @Getter
    private static boolean skillSystemEnabled;
    @Getter
    private static String skillsMenuTitle;
    @Getter
    private static boolean showCombatLevelDisplay;
    @Getter
    private static boolean showXPBar;
    @Getter
    private static boolean armorSkillHealthBonusEnabled;
    @Getter
    private static boolean scalePlayerHealthDisplayToVanilla;
    @Getter
    private static boolean forceDefaultHealthWhenArmorSkillHealthBonusDisabled;
    @Getter
    private static List<String> skillWorldExclusions;
    @Getter
    private static List<String> classLabelWorldExclusions;
    @Getter
    private static String skillBarTitleFormat;
    @Getter
    private static String skillLevelUpTitleFormat;
    @Getter
    private static String combatLevelFormat;
    @Getter
    private static double customXpPerkMultiplier = 1D;
    private static SkillsConfig instance;

    public SkillsConfig() {
        super("skills.yml");
    }

    public static void toggleSkillSystem(boolean enabled) {
        skillSystemEnabled = enabled;
        instance.fileConfiguration.set("skillSystemEnabled", enabled);
        ConfigurationEngine.fileSaverCustomValues(instance.fileConfiguration, instance.file);
    }

    public static boolean isWorldExcludedFromSkills(Player player) {
        if (player == null || player.getWorld() == null) return false;
        return isWorldExcludedFromSkills(player.getWorld().getName());
    }

    public static boolean isWorldExcludedFromSkills(String worldName) {
        return worldIsExcluded(worldName, skillWorldExclusions);
    }

    public static boolean isWorldExcludedFromClassLabels(Player player) {
        if (player == null || player.getWorld() == null) return false;
        return worldIsExcluded(player.getWorld().getName(), classLabelWorldExclusions);
    }

    private static boolean worldIsExcluded(String worldName, List<String> excludedWorlds) {
        if (excludedWorlds == null || excludedWorlds.isEmpty()) return false;
        if (worldName == null || worldName.isBlank()) return false;
        String normalizedWorldName = worldName.trim();
        //Plain loop: this runs on every player move, so it avoids building a stream each time
        for (String excludedWorld : excludedWorlds) {
            if (excludedWorld == null) continue;
            String trimmed = excludedWorld.trim();
            if (!trimmed.isEmpty() && trimmed.equalsIgnoreCase(normalizedWorldName)) return true;
        }
        return false;
    }

    @Override
    public void initializeValues() {
        instance = this;
        skillSystemEnabled = ConfigurationEngine.setBoolean(
                List.of("Enables or disables the skill leveling system.",
                        "When enabled, players will earn XP for different weapon types and armor."),
                fileConfiguration, "skillSystemEnabled", true);

        customXpPerkMultiplier = ConfigurationEngine.setDouble(
                List.of("Multiplier for elitemobs.perks.xp.customboost.<skill> and .all.",
                        "Overrides fixed XP perks. Must be finite and non-negative; 1.25 gives +25%.",
                        "Applies only to eligible combat weapon/armor skill XP, before the public award event."),
                fileConfiguration, "customXpPerkMultiplier", 1D);
        if (!Double.isFinite(customXpPerkMultiplier) || customXpPerkMultiplier < 0D) {
            com.magmaguy.magmacore.util.Logger.warn("Invalid customXpPerkMultiplier in skills.yml; using 1.0.");
            customXpPerkMultiplier = 1D;
        }

        armorSkillHealthBonusEnabled = ConfigurationEngine.setBoolean(
                List.of("Whether Armor skill grants bonus max health (+1 heart per level above 1).",
                        "Set to false to disable this mechanic."),
                fileConfiguration, "armorSkillHealthBonusEnabled", true);

        scalePlayerHealthDisplayToVanilla = ConfigurationEngine.setBoolean(
                List.of("Whether EliteMobs should scale the player's client-side health display back to the vanilla 10 hearts while keeping the real Armor skill max health.",
                        "This is purely visual: players keep their full EliteMobs HP and combat calculations are unchanged."),
                fileConfiguration, "scalePlayerHealthDisplayToVanilla", false);

        forceDefaultHealthWhenArmorSkillHealthBonusDisabled = ConfigurationEngine.setBoolean(
                List.of("Only applies when armorSkillHealthBonusEnabled is false.",
                        "If true, players are forced to vanilla 20 max health on join/updates.",
                        "If false, existing max health values are left untouched."),
                fileConfiguration, "forceDefaultHealthWhenArmorSkillHealthBonusDisabled", false);

        skillWorldExclusions = ConfigurationEngine.setList(
                List.of("Sets worlds where the EliteMobs skill system is inactive for players.",
                        "Players in these worlds do not receive EliteMobs skill bonuses, armor skill bonus health, skill XP, skill XP bars or combat level displays.",
                        "Use this for event worlds where every player should have the same attributes.",
                        "World names are exact and case-insensitive. Leave this empty to allow skills in every world.",
                        "Example:",
                        "- event_world"),
                file, fileConfiguration, "skillWorldExclusions", Collections.emptyList(), false);

        classLabelWorldExclusions = ConfigurationEngine.setList(
                List.of("Hides only the class label above players in these worlds.",
                        "Player names, combat health displays, skills and XP are unchanged.",
                        "Players without a selected class keep their normal combat level display.",
                        "World names are exact and case-insensitive; surrounding spaces are ignored.",
                        "Leave empty to show class labels in every world. showCombatLevelDisplay still controls all these displays."),
                file, fileConfiguration, "classLabelWorldExclusions", Collections.emptyList(), false);

        skillsMenuTitle = ConfigurationEngine.setString(
                List.of("Title of the skills menu."),
                file, fileConfiguration, "skillsMenuTitle", "&5&lYour Skills", true);

        showCombatLevelDisplay = ConfigurationEngine.setBoolean(
                List.of("Whether to show the class or combat level display above players.",
                        "Combat level is the average of the two highest weapon skills and armor.",
                        "The display follows player visibility and scoreboard team name-tag visibility exposed by Spigot.",
                        "Packet-only name-tag changes cannot be detected; disable this setting if another plugin hides names that way."),
                fileConfiguration, "showCombatLevelDisplay", true);

        showXPBar = ConfigurationEngine.setBoolean(
                List.of("Whether to show an animated XP progress bar when gaining skill XP.",
                        "The bar shows level progress and plays effects on level up."),
                fileConfiguration, "showXPBar", true);
        skillBarTitleFormat = ConfigurationEngine.setString(
                List.of("Format for the skill XP bar title.",
                        "Use $skillName for the skill name, $level for the level, $xpText for the XP gained text."),
                file, fileConfiguration, "skillBarTitleFormat", "&6$skillName &7Lv.$level$xpText", true);
        skillLevelUpTitleFormat = ConfigurationEngine.setString(
                List.of("Format for the skill level up boss bar title.",
                        "Use $skillName for the skill name, $level for the new level."),
                file, fileConfiguration, "skillLevelUpTitleFormat", "&e&l\u2726 $skillName LEVEL UP! &7\u2192 &eLv.$level &e&l\u2726", true);
        combatLevelFormat = ConfigurationEngine.setString(
                List.of("Format for displaying the combat level.",
                        "Use $level for the combat level number."),
                file, fileConfiguration, "combatLevelFormat", "&6&lCombat Lv. $level", true);
    }
}
