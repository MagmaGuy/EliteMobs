package com.magmaguy.elitemobs.advancedcombat.presentation;

import com.magmaguy.elitemobs.advancedcombat.classes.AbilityDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassCatalog;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassResourceType;
import com.magmaguy.elitemobs.advancedcombat.classes.PassiveDefinition;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import com.magmaguy.elitemobs.advancedcombat.progression.UnlockBlocker;
import com.magmaguy.elitemobs.advancedcombat.weapons.AdvancedMagicWeaponIntegration;
import com.magmaguy.elitemobs.config.menus.premade.SkillBonusMenuConfig;
import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import com.magmaguy.elitemobs.skills.SkillType;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The language file's view of the class system. Class content is keyed by its stable ids,
 * {@code advanced_combat_classes.<formId>.name}, {@code .<formId>.<slot>.name|description},
 * {@code .<formId>.passive.description} and {@code .resources.<resource>.name|description}; menu, command, control and
 * tutorial wording by {@link ClassUiText}, {@code advanced_combat_menu.<key>}. Ids and the English definitions stay
 * the identity of a class: only what a player reads goes through here. Text comes back raw, with {@code &} codes, for
 * the caller to colour as it does in English, and is the English itself while the language is English.
 */
public final class ClassText {
    public static final String CONTENT_FILE = "advanced_combat_classes";
    public static final String UI_FILE = "advanced_combat_menu";

    // A reload or a language change builds a new language file, so the cache belongs to the instance it was read from.
    private static final Map<String, String> cache = new ConcurrentHashMap<>();
    private static Object cacheOwner;

    private ClassText() {
    }

    public static String formName(ClassFormDefinition form) {
        return translate(CONTENT_FILE, form.id() + ".name", form.displayName());
    }

    public static String abilityName(AbilityDefinition ability) {
        return translate(CONTENT_FILE, ability.id() + ".name", ability.displayName());
    }

    public static String abilityDescription(AbilityDefinition ability) {
        return translate(CONTENT_FILE, ability.id() + ".description", ability.description());
    }

    public static String passiveDescription(PassiveDefinition passive) {
        return translate(CONTENT_FILE, passive.id() + ".description", passive.description());
    }

    public static String resourceName(ClassResourceType type) {
        return translate(CONTENT_FILE, resourceKey(type) + ".name", type.displayName());
    }

    public static String resourceDescription(ClassResourceType type) {
        return translate(CONTENT_FILE, resourceKey(type) + ".description", type.description());
    }

    /** A skill's name as the skill menus show it, from {@code skill_bonus_menu.yml}. */
    public static String skillName(SkillType skill) {
        return SkillBonusMenuConfig.getSkillTypeDisplayName(skill);
    }

    /** Free text from elsewhere, such as why a class needs other content, keyed by its English like content text. */
    public static String text(String english) {
        if (english == null || TranslationsConfig.isEnglish()) return english;
        return TranslationsConfig.translateText(english);
    }

    /**
     * The line in the server's language with its {@code $words} filled in: {@code ui(START_AS, "$class", name,
     * "$level", 10)}.
     */
    public static String ui(ClassUiText text, Object... replacements) {
        if (replacements.length % 2 != 0) throw new IllegalArgumentException("ui takes $word and value pairs");
        String line = translate(UI_FILE, text.key(), text.english());
        for (int i = 0; i < replacements.length; i += 2)
            line = line.replace(String.valueOf(replacements[i]), String.valueOf(replacements[i + 1]));
        return line;
    }

    /** Why a lock with its own explanation holds: the trial's is a menu line, content's is free text. */
    public static String blockerReason(UnlockBlocker blocker) {
        if (blocker.kind() == UnlockBlocker.Kind.CLASS_CHALLENGE) return ui(ClassUiText.CHALLENGE_REASON);
        return text(blocker.reason());
    }

    /** {@code first and second}, in the server's language. */
    public static String and(String left, String right) {
        return ui(ClassUiText.AND, "$left", left, "$right", right);
    }

    /**
     * Writes every class key into the language file at startup, so a translator's export (`/em language custom`) has
     * them all before anyone opens a menu.
     */
    public static void registerAll() {
        if (TranslationsConfig.isEnglish() || TranslationsConfig.getTranslationsConfigFields() == null) return;
        ClassCatalog catalog = BuiltInClassContent.catalog();
        for (ClassFormDefinition form : catalog.forms()) {
            formName(form);
            form.optionalRootKit().ifPresent(kit -> {
                abilityName(kit.mobility());
                abilityDescription(kit.mobility());
            });
            abilityName(form.signature());
            abilityDescription(form.signature());
            abilityName(form.utility());
            abilityDescription(form.utility());
            passiveDescription(form.passive());
        }
        for (ClassResourceType type : ClassResourceType.values()) {
            resourceName(type);
            resourceDescription(type);
        }
        for (ClassUiText text : ClassUiText.values()) ui(text);
        text(AdvancedMagicWeaponIntegration.UNAVAILABLE_REASON);
    }

    private static String resourceKey(ClassResourceType type) {
        return "resources." + type.name().toLowerCase(Locale.ROOT);
    }

    private static String translate(String file, String key, String english) {
        if (english == null || TranslationsConfig.isEnglish()) return english;
        Object owner = TranslationsConfig.getTranslationsConfigFields();
        if (owner == null) return english;
        synchronized (ClassText.class) {
            if (cacheOwner != owner) {
                cache.clear();
                cacheOwner = owner;
            }
        }
        return cache.computeIfAbsent(file + "." + key, ignored -> TranslationsConfig.addRaw(file, key, english));
    }
}
