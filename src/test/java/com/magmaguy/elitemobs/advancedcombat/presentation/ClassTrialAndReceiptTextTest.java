package com.magmaguy.elitemobs.advancedcombat.presentation;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.advancedcombat.abilities.FixedAbilitySpec;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Class trial messages and the ability receipt through the language file. The receipt's English is pinned by
 * {@link ClassAbilityReceiptEnglishGoldenTest}; the trial lines need a live arena, so their English is pinned here
 * against the literals the trial sent before they became translatable.
 */
class ClassTrialAndReceiptTextTest {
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
    void trialLinesAreTheEnglishTheTrialSentBefore() {
        Map<ClassUiText, String> before = new LinkedHashMap<>();
        before.put(ClassUiText.TRIAL_REQUIREMENTS_UNMET,
                "&cMeet this class's training requirements before challenging its instructor.");
        before.put(ClassUiText.TRIAL_FEE_CHANGED, "&eThe entry fee changed. Reopen the class menu for the current price.");
        before.put(ClassUiText.TRIAL_ARENA_MISSING, "&cThe Wood League arena is not available.");
        before.put(ClassUiText.TRIAL_ARENA_BUSY, "&eThe arena is in use. Wait for the current group or class trial to finish.");
        before.put(ClassUiText.TRIAL_CONTENT_MISSING, "&cThis instructor's trial is unavailable. Ask an administrator to "
                + "check its required content. You were not charged.");
        before.put(ClassUiText.TRIAL_ADMIT_FAILED, "&cThe trial could not begin. You were not charged.");
        before.put(ClassUiText.TRIAL_FEE_FAILED, "&cThe entry fee could not be paid. The trial was cancelled.");
        before.put(ClassUiText.TRIAL_INSTRUCTOR_FAILED, "&cThe instructor could not complete this trial.");
        before.put(ClassUiText.TRIAL_INSTRUCTOR_GONE, "&cThe instructor disappeared; no class was unlocked.");
        before.put(ClassUiText.TRIAL_TIME_LIMIT, "&eThe trial time limit was reached.");
        before.put(ClassUiText.TRIAL_DATA_UNAVAILABLE,
                "&cYour class data became unavailable. Contact an administrator about this victory.");
        before.put(ClassUiText.TRIAL_REFUNDED, "&eYour trial entry fee was refunded.");
        before.forEach((text, english) -> assertEquals(english, ClassText.ui(text), text.name()));
        assertEquals("&cThis attempt costs " + "2,500" + " coins.",
                ClassText.ui(ClassUiText.TRIAL_FEE_UNAFFORDABLE, "$fee", "2,500"));
        assertEquals("&aUnlocked and activated " + "Paladin" + "!",
                ClassText.ui(ClassUiText.TRIAL_UNLOCKED, "$class", "Paladin"));
        assertEquals("&6Class Unlocked!", ClassText.ui(ClassUiText.TRIAL_UNLOCKED_TITLE));
        assertEquals("&f" + "Paladin" + " &ais now active", ClassText.ui(ClassUiText.TRIAL_UNLOCKED_SUBTITLE, "$class", "Paladin"));
        // No built-in ability grants night vision, so the golden receipts never reach this phrase.
        assertEquals("Night Vision for 20s", ClassText.ui(ClassUiText.RECEIPT_FOR,
                "$effect", ClassText.ui(ClassUiText.RECEIPT_NIGHT_VISION),
                "$duration", "20" + ClassText.ui(ClassUiText.RECEIPT_SECONDS)));
    }

    @Test
    void aSpanishFileTranslatesTheReceiptAndTheTrialLines() throws Exception {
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
        for (ClassUiText text : ClassUiText.values())
            assertEquals(text.english(), data.get(ClassText.UI_FILE + "." + text.key(), "es"),
                    text.key() + " is written for the translator with its English");
        set(data, ClassUiText.RECEIPT_FOR, "$effect durante $duration");
        set(data, ClassUiText.RECEIPT_SECONDS, " s");
        set(data, ClassUiText.RECEIPT_DAMAGE_BONUS, "+$percent de daño");
        set(data, ClassUiText.RECEIPT_CONTROL_JOIN, "$left y $right");
        set(data, ClassUiText.RECEIPT_SLOWNESS, "Lentitud III");
        set(data, ClassUiText.RECEIPT_WEAKEN, "daño enemigo -$percent");
        set(data, ClassUiText.TRIAL_TIME_LIMIT, "&eSe acabó el tiempo de la prueba.");
        set(data, ClassUiText.TRIAL_FEE_UNAFFORDABLE, "&cEste intento cuesta $fee monedas.");
        TranslationCsvParser.write(data, csv);
        new TranslationsConfig();

        FixedAbilitySpec strength = BuiltInClassContent.abilityRegistry().require("berserker.signature");
        String summary = ClassAbilityActivationFeedback.summary(strength, 100);
        assertTrue(summary.contains("+23% de daño durante 6.25 s"), summary);
        assertFalse(summary.contains("damage for"), summary);

        FixedAbilitySpec plague = BuiltInClassContent.abilityRegistry().require("plaguebringer.utility");
        String controls = ClassAbilityActivationFeedback.summary(plague, 100);
        assertTrue(controls.contains("Lentitud III y daño enemigo -23% durante 7.5 s"), controls);

        assertEquals("&eSe acabó el tiempo de la prueba.", ClassText.ui(ClassUiText.TRIAL_TIME_LIMIT));
        assertEquals("&cEste intento cuesta 2,500 monedas.",
                ClassText.ui(ClassUiText.TRIAL_FEE_UNAFFORDABLE, "$fee", "2,500"));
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
