package com.magmaguy.elitemobs.config;

import com.magmaguy.magmacore.config.ConfigurationFile;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;

import java.io.IOException;
import java.util.List;

/**
 * The deliberately narrow feature flag for the [Alpha] Advanced Combat System baseline.
 *
 * <p>Balance values and class definitions are intentionally versioned with the plugin while the
 * feature is in alpha. This prevents locally modified values from contaminating tester
 * feedback.</p>
 */
public final class AdvancedCombatSystemConfig extends ConfigurationFile {
    private static AdvancedCombatSystemConfig instance;

    @Getter
    private static boolean enabled;

    @Getter
    private static boolean enableInAllWorlds;

    @Getter
    private static boolean allowClassAbilitiesOutsideEliteMobsWorlds;

    @Getter
    private static boolean enableCombatHud;

    @Getter
    private static boolean showJoinMessage;

    @Getter
    private static boolean showDeveloperMessage;

    public AdvancedCombatSystemConfig() {
        super("AdvancedCombatSystem.yml");
        instance = this;
    }

    /** Disables the login notice for every administrator, persisting before reporting success. */
    public static boolean dismissDeveloperMessage() {
        if (instance == null) return false;
        if (!showDeveloperMessage) return true;
        instance.fileConfiguration.set("showDeveloperMessage", false);
        try {
            instance.fileConfiguration.save(instance.file);
            showDeveloperMessage = false;
            return true;
        } catch (IOException exception) {
            instance.fileConfiguration.set("showDeveloperMessage", true);
            Logger.warn("Could not save the advanced combat developer message dismissal: "
                    + exception.getMessage());
            return false;
        }
    }

    @Override
    public void initializeValues() {
        enabled = ConfigurationEngine.setBoolean(
                List.of(
                        "Enables the fixed [Alpha] Advanced Combat System baseline in EliteMobs dungeons and worlds.",
                        "This feature is under active development. Please test the unchanged defaults and send feedback to the developer.",
                        "Localization and customization settings are deliberately deferred during alpha.",
                        "They will be added after the system has been tested, feedback has been gathered, and the system is out of alpha.",
                        "Please keep the fixed defaults while we establish a solid baseline; no balance settings are exposed yet."),
                fileConfiguration,
                "enabled",
                true);
        enableInAllWorlds = ConfigurationEngine.setBoolean(
                List.of(
                        "Runs the whole [Alpha] Advanced Combat System in every world, not only in EliteMobs dungeons and worlds.",
                        "WARNING: while this is true, vanilla food and natural health regeneration no longer apply in normal worlds.",
                        "Hunger stays fixed and never drains, eating heals instead of feeding, and health comes back slowly out of combat.",
                        "Players also get the larger health pool, the combat HUD, always-on class controls and class XP in every world.",
                        "Leave this false to keep the combat system inside EliteMobs content. Needs enabled: true."),
                fileConfiguration,
                "enableInAllWorlds",
                false);
        allowClassAbilitiesOutsideEliteMobsWorlds = ConfigurationEngine.setBoolean(
                List.of(
                        "Allows players to enable class ability controls outside EliteMobs dungeons and protected worlds.",
                        "Players opt in per session by double-tapping F while sneaking. EliteMobs combat content is always enabled."),
                fileConfiguration,
                "allowClassAbilitiesOutsideEliteMobsWorlds",
                true);
        enableCombatHud = ConfigurationEngine.setBoolean(
                List.of(
                        "Displays the graphical combat HUD when ResourcePackManager is enabled.",
                        "Set to false to use the text action bar for health, class resources and ability feedback.",
                        "The text display is also used automatically when ResourcePackManager is absent or disabled."),
                fileConfiguration,
                "enableCombatHud",
                true);
        showJoinMessage = ConfigurationEngine.setBoolean(
                List.of(
                        "Shows the class control toggle notice on login to players with at least one unlocked class.",
                        "Set to false to hide this notice. This does not enable or disable combat."),
                fileConfiguration,
                "showJoinMessage",
                true);
        showDeveloperMessage = ConfigurationEngine.setBoolean(
                List.of(
                        "Shows administrators MagmaGuy's message about the new combat system when they log in.",
                        "Clicking Dismiss permanently sets this to false for the entire server.",
                        "Set this back to true to show the message again. This does not enable or disable combat."),
                fileConfiguration,
                "showDeveloperMessage",
                true);
    }
}
