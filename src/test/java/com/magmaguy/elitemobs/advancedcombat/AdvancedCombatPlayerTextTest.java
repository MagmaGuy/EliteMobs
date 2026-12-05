package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityFailureReason;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassPresentationTheme;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.translations.TranslationCsvParser;
import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Advanced Combat System's chat, action-bar and label text through the language file. Each English line is pinned
 * against the literal the code sent before it became translatable, so English servers see exactly what they saw.
 */
class AdvancedCombatPlayerTextTest {
    private static final String ENTRY_WARNING = "&6&l[Beta] Advanced Combat System &7is active here. The classes and "
            + "the feel of combat are where we want them, but the numbers still need a lot of tuning. &fPlease share "
            + "your feedback with the developer&7!";

    private JavaPlugin previousPlugin;
    private String previousLanguage;
    private boolean mocked;

    @AfterEach
    void close() throws Exception {
        if (!mocked) return;
        try {
            TranslationsConfig.shutdown();
            setLanguage(previousLanguage);
            new TranslationsConfig();
        } finally {
            MetadataHandler.PLUGIN = previousPlugin;
            MockBukkit.unmock();
        }
    }

    @Test
    void failureMessagesAreTheEnglishSentBefore() {
        for (AbilityFailureReason reason : AbilityFailureReason.values())
            for (double reach : new double[]{0D, 7.6D, 12.4D, 30D})
                assertEquals(before("Shield Bash", reason, reach),
                        AdvancedCombatModule.failureMessage("Shield Bash", reason, reach), reason + " at " + reach);
    }

    /** The switch {@code AdvancedCombatModule.failureMessage} used before the lines moved to the language file. */
    private static String before(String abilityName, AbilityFailureReason reason, double reach) {
        String within = reach > 0D ? " within " + Math.round(reach) + " blocks" : " in range";
        return switch (reason) {
            case NO_VALID_TARGET -> "&c" + abilityName + " needs a valid target.";
            case NO_CORPSE -> "&cAim at a recent Elite corpse.";
            case PATH_BLOCKED -> "&c" + abilityName + " is blocked by terrain.";
            case UNSAFE_DESTINATION -> "&c" + abilityName + " could not find safe footing.";
            case NOT_MOVING -> "&c" + abilityName + " only works while you are sprinting.";
            case NO_ELITE_TARGET -> "&c" + abilityName + " needs an Elite" + within + ". Class skills don't hit vanilla mobs.";
            case NO_LARGE_TARGET -> "&c" + abilityName + " needs a large foe or boss" + within + ".";
            case NO_BOSS_TARGET -> "&c" + abilityName + " needs a boss" + within + ".";
            case NO_LOW_HEALTH_ALLY -> "&c" + abilityName + " needs you or an ally below 35% health.";
            case NO_WOUNDED_TARGET -> "&c" + abilityName + " needs a foe below half health.";
            case ENGINE_CLOSED, WRONG_THREAD, ABILITY_NOT_REGISTERED -> "&c" + abilityName
                    + " is unavailable due to an internal error. Please report this.";
            case INVALID_LEVEL, INVALID_PLAYER, NONE -> "&c" + abilityName + " cannot be used right now.";
        };
    }

    @Test
    void chatActionBarAndLabelsAreTheEnglishSentBefore() {
        Map<ClassUiText, String> before = new LinkedHashMap<>();
        before.put(ClassUiText.ENTRY_WARNING, ENTRY_WARNING);
        before.put(ClassUiText.COMBAT_STARTED, "&cEntering combat!");
        before.put(ClassUiText.COMBAT_ENDED, "&aOut of combat &8- &7slow healing resumed");
        before.put(ClassUiText.SKILLS_IN_TRANSPORT, "&eClass skills are unavailable during transport.");
        before.put(ClassUiText.CONTROLS_INACTIVE, "&cClass controls are not active here.");
        before.put(ClassUiText.SELECT_CLASS_FIRST, "&eSelect an unlocked class with &f/em class&e first.");
        before.put(ClassUiText.CLASS_DATA_LOAD_FAILED,
                "&cYour [Beta] Advanced Combat System class data could not be loaded. Please report this to the developer.");
        before.put(ClassUiText.CLASS_DATA_UNAVAILABLE,
                "&cYour [Beta] Advanced Combat System class data became unavailable. Class mechanics were disabled safely; please report this to the developer.");
        before.put(ClassUiText.RUN_NO_CLASS,
                "&eNo class was selected when this instance began, so class abilities are unavailable for this run.");
        before.put(ClassUiText.RUN_SELECTION_LOCKED, "&cYour class and input profile are locked until this run ends.");
        before.put(ClassUiText.COMBAT_SELECTION_LOCKED, "&cYou cannot change classes or controls while in combat.");
        before.put(ClassUiText.DEBUG_SCALE_DISABLED,
                "&eClasses were not changed: the [Beta] Advanced Combat System is disabled.");
        before.put(ClassUiText.DEBUG_SCALE_RUN_LOCKED,
                "&eClasses were not changed: they are locked for your current dungeon or trial run.");
        before.put(ClassUiText.DEBUG_SCALE_NOT_LOADED,
                "&eClasses were not changed: your class data is not loaded yet. Try again in a moment.");
        before.put(ClassUiText.DEATH_REFUSED, "&dDeath refused!");
        before.put(ClassUiText.DEATH_REFUSED_WARD, "&dDeath refused! &fYour ward pulled you back.");
        before.put(ClassUiText.GUARD_DEATH, "Death guard");
        before.put(ClassUiText.GUARD_WARD, "Phylactery ward");
        before.put(ClassUiText.CORPSE_LABEL, "&5&lCorpse");
        before.put(ClassUiText.STEED_NAME, "Divine Steed");
        before.put(ClassUiText.INPUT_JUMP, "Jump");
        before.put(ClassUiText.INPUT_ATTACK, "Attack");
        before.put(ClassUiText.INPUT_USE, "Use");
        before.put(ClassUiText.MOBILITY, "Mobility");
        before.put(ClassUiText.SIGNATURE, "Signature");
        before.put(ClassUiText.UTILITY, "Utility");
        before.put(ClassUiText.DEVELOPER_READ, "&a[Click to read!]");
        before.put(ClassUiText.DEVELOPER_READ_HOVER, "&7Read MagmaGuy's free Patreon post");
        before.put(ClassUiText.DEVELOPER_DISMISS, "&c[Dismiss permanently]");
        before.put(ClassUiText.DEVELOPER_DISMISS_HOVER, "&7Stop showing this message to all administrators on this server");
        before.put(ClassUiText.COMMAND_DESCRIPTION_CLASS, "Shows your [Beta] Advanced Combat System class profile.");
        before.put(ClassUiText.COMMAND_DESCRIPTION_CONTROLS,
                "Toggles [Beta] Advanced Combat System class controls outside EliteMobs content.");
        before.put(ClassUiText.COMMAND_DESCRIPTION_INFO, "Explains one [Beta] Advanced Combat System class form.");
        before.put(ClassUiText.COMMAND_DESCRIPTION_SELECT, "Selects an unlocked [Beta] Advanced Combat System class form.");
        before.put(ClassUiText.COMMAND_DESCRIPTION_MENU_ACTION,
                "Handles a short-lived [Beta] Advanced Combat System class-menu action.");
        before.forEach((text, english) -> assertEquals(english, ClassText.ui(text), text.name()));

        // Corrected wording, approved for the beta: the old line read "from the MagmaGuy, the developer about".
        assertEquals("&6[EliteMobs] &fA message from MagmaGuy, the developer, about the new combat system.",
                ClassText.ui(ClassUiText.DEVELOPER_MESSAGE));

        assertEquals("&7Scaled &f" + 14 + " &7class branch(es) to level &f" + 30 + "&7. Pick one with &f/em class&7.",
                ClassText.ui(ClassUiText.DEBUG_SCALE_DONE, "$forms", 14, "$level", 30));
        assertEquals("&eClasses were not changed at level &f" + 30 + "&e.",
                ClassText.ui(ClassUiText.DEBUG_SCALE_UNCHANGED, "$level", 30));
        assertEquals("&cNot enough " + "Mana" + " &7(" + "42" + "/" + 60 + " required).",
                AdvancedCombatModule.notEnoughResource("Mana", "42", 60));
        assertEquals("&cHP " + "18.5" + "/" + "40", AdvancedCombatRuntime.healthLine("18.5", "40"));
        assertEquals(ClassPresentationTheme.gradient(ClassPresentationTheme.ELITE, "[Beta] Advanced Combat System")
                        + " &8» &7New: hold &fsneak&7 and double-tap &fF&7 to toggle class"
                        + " controls anywhere outside EliteMobs content.",
                AdvancedCombatModule.controlToggleNotice(true));
        assertEquals(ClassPresentationTheme.gradient(ClassPresentationTheme.ELITE, "[Beta] Advanced Combat System")
                        + " &8» &7New: use &f/em class controls&7 to toggle class"
                        + " controls anywhere outside EliteMobs content.",
                AdvancedCombatModule.controlToggleNotice(false));
        assertEquals(ClassPresentationTheme.gradient(ClassPresentationTheme.GOLD, "No class active!")
                        + " &7Open &f/em class &7and pick a free class to use abilities here.",
                AdvancedCombatRuntime.noClassChatLine());
        assertEquals(ClassPresentationTheme.gradient(ClassPresentationTheme.GOLD, "No class")
                        + " &8» &7pick one with &f/em class",
                AdvancedCombatRuntime.noClassActionBar());
        assertEquals("&7" + "Phylactery ward" + " faded",
                ClassText.ui(ClassUiText.GUARD_FADED, "$guard", ClassText.ui(ClassUiText.GUARD_WARD)));
        assertEquals("&5" + "Death guard" + " &f" + 7L + "s", ClassText.ui(ClassUiText.GUARD_COUNTDOWN,
                "$time", 7L + ClassText.ui(ClassUiText.RECEIPT_SECONDS),
                "$guard", ClassText.ui(ClassUiText.GUARD_DEATH)));
    }

    @Test
    void aSpanishFileTranslatesTheCombatLines() throws Exception {
        MockBukkit.mock();
        mocked = true;
        previousPlugin = MetadataHandler.PLUGIN;
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        Path csv = MetadataHandler.PLUGIN.getDataFolder().toPath().resolve("translations").resolve("spanish.csv");
        previousLanguage = setLanguage("spanish");
        new TranslationsConfig();
        ClassText.registerAll();
        TranslationsConfig.shutdown();

        TranslationCsvParser.TranslationData data = TranslationCsvParser.parse(csv);
        assertEquals(ENTRY_WARNING, data.get(ClassText.UI_FILE + "." + ClassUiText.ENTRY_WARNING.key(), "es"),
                "the approved entry warning is written for the translator unchanged");
        set(data, ClassUiText.ENTRY_WARNING, "&6&l[Beta] Sistema de Combate Avanzado &7está activo aquí.");
        set(data, ClassUiText.SYSTEM_NAME, "[Beta] Sistema de Combate Avanzado");
        set(data, ClassUiText.CONTROLS_NOTICE_BEDROCK,
                "$system &8» &7Nuevo: usa &f/em class controls&7 para activar los controles de clase.");
        set(data, ClassUiText.FAILURE_NO_BOSS_TARGET, "&c$ability necesita un jefe $reach.");
        set(data, ClassUiText.FAILURE_WITHIN_BLOCKS, "a menos de $blocks bloques");
        set(data, ClassUiText.NOT_ENOUGH_RESOURCE, "&cNo tienes suficiente $resource &7($amount/$cost).");
        set(data, ClassUiText.CORPSE_LABEL, "&5&lCadáver");
        TranslationCsvParser.write(data, csv);
        new TranslationsConfig();

        assertEquals("&6&l[Beta] Sistema de Combate Avanzado &7está activo aquí.", ClassText.ui(ClassUiText.ENTRY_WARNING));
        assertEquals(ClassPresentationTheme.gradient(ClassPresentationTheme.ELITE, "[Beta] Sistema de Combate Avanzado")
                        + " &8» &7Nuevo: usa &f/em class controls&7 para activar los controles de clase.",
                AdvancedCombatModule.controlToggleNotice(false));
        assertEquals("&cGolpe de escudo necesita un jefe a menos de 12 bloques.",
                AdvancedCombatModule.failureMessage("Golpe de escudo", AbilityFailureReason.NO_BOSS_TARGET, 12D));
        assertEquals("&cNo tienes suficiente Maná &7(42/60).", AdvancedCombatModule.notEnoughResource("Maná", "42", 60));
        assertEquals("&5&lCadáver", ClassText.ui(ClassUiText.CORPSE_LABEL));
    }

    private static void set(TranslationCsvParser.TranslationData data, ClassUiText text, String spanish) {
        data.set(ClassText.UI_FILE + "." + text.key(), "es", spanish);
    }

    private static String setLanguage(String language) throws Exception {
        Field field = DefaultConfig.class.getDeclaredField("language");
        field.setAccessible(true);
        String previous = (String) field.get(null);
        field.set(null, language);
        return previous;
    }
}
