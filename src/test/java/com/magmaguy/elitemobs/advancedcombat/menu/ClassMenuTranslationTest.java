package com.magmaguy.elitemobs.advancedcombat.menu;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassBand;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassCatalog;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassResourceType;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.elitemobs.advancedcombat.progression.ClassProgressionModule;
import com.magmaguy.elitemobs.advancedcombat.progression.ClassProgressionStore;
import com.magmaguy.elitemobs.advancedcombat.progression.FoundationLevelSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.InputProfile;
import com.magmaguy.elitemobs.advancedcombat.progression.ProfileSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.StoredClassProfile;
import com.magmaguy.elitemobs.advancedcombat.progression.StoredClassProgress;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.translations.TranslationCsvParser;
import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.SkillXPCalculator;
import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The class menu through a language file: every class key is written for translators, a translated row changes what
 * the menu shows, and the colours and icons keyed by class resource survive a translated name.
 */
class ClassMenuTranslationTest {
    private static final String LANGUAGE = "spanish";
    private static final String CODE = "es";

    private JavaPlugin previousPlugin;
    private String previousLanguage;
    private Path csv;

    @BeforeEach
    void open() throws Exception {
        MockBukkit.mock();
        previousPlugin = MetadataHandler.PLUGIN;
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        csv = MetadataHandler.PLUGIN.getDataFolder().toPath().resolve("translations").resolve(LANGUAGE + ".csv");
        previousLanguage = setLanguage(LANGUAGE);
        new TranslationsConfig();
        ClassText.registerAll();
        // Shutting down writes the language file the way a server leaves it for its translator.
        TranslationsConfig.shutdown();
    }

    @AfterEach
    void close() throws Exception {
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
    void everyClassKeyIsWrittenWithItsEnglish() throws Exception {
        TranslationCsvParser.TranslationData data = TranslationCsvParser.parse(csv);
        ClassCatalog catalog = BuiltInClassContent.catalog();
        for (ClassFormDefinition form : catalog.forms()) {
            assertRow(data, ClassText.CONTENT_FILE + "." + form.id() + ".name", form.displayName());
            assertRow(data, ClassText.CONTENT_FILE + "." + form.signature().id() + ".name", form.signature().displayName());
            assertRow(data, ClassText.CONTENT_FILE + "." + form.signature().id() + ".description",
                    form.signature().description());
            assertRow(data, ClassText.CONTENT_FILE + "." + form.utility().id() + ".name", form.utility().displayName());
            assertRow(data, ClassText.CONTENT_FILE + "." + form.passive().id() + ".description",
                    form.passive().description());
            form.optionalRootKit().ifPresent(kit -> assertRow(data,
                    ClassText.CONTENT_FILE + "." + kit.mobility().id() + ".name", kit.mobility().displayName()));
        }
        for (ClassResourceType type : ClassResourceType.values()) {
            String key = ClassText.CONTENT_FILE + ".resources." + type.name().toLowerCase(java.util.Locale.ROOT);
            assertRow(data, key + ".name", type.displayName());
            assertRow(data, key + ".description", type.description());
        }
        for (ClassUiText text : ClassUiText.values())
            assertRow(data, ClassText.UI_FILE + "." + text.key(), text.english());
    }

    @Test
    void aTranslatedRowChangesTheMenuAndKeepsItsColours() throws Exception {
        ClassCatalog catalog = BuiltInClassContent.catalog();
        ClassFormDefinition paladin = catalog.require("paladin");
        assertEquals(ClassResourceType.RESOLVE, catalog.lineageOf("paladin").resourceType(),
                "the fixture relies on Paladin's Resolve colours");

        TranslationCsvParser.TranslationData data = TranslationCsvParser.parse(csv);
        data.set(ClassText.CONTENT_FILE + ".paladin.name", CODE, "Paladín");
        data.set(ClassText.CONTENT_FILE + "." + paladin.signature().id() + ".description", CODE, "Descripción de prueba.");
        data.set(ClassText.CONTENT_FILE + ".resources.resolve.name", CODE, "Determinación");
        data.set(ClassText.UI_FILE + "." + ClassUiText.LOCKED.key(), CODE, "Bloqueado");
        data.set(ClassText.UI_FILE + "." + ClassUiText.BLOCKER_SKILL_LEVEL.key(), CODE,
                "&cNecesitas nivel &f$required &cen $skill&c. &7Tienes nivel &f$current&7.");
        data.set(ClassText.UI_FILE + "." + ClassUiText.STAT_DAMAGE_TAKEN_THROUGH_LINKS.key(), CODE,
                "Daño recibido por vínculos");
        TranslationCsvParser.write(data, csv);
        new TranslationsConfig();

        ClassMenuView view = lockedPaladinView(catalog);
        ClassMenuView.FormView form = view.requireForm("paladin");
        assertFalse(form.unlocked(), "the fixture player has not reached Paladin's skill levels");
        assertEquals("Paladín", form.displayName());
        assertEquals("Determinación", form.resourceName());

        ClassMenuPresentation page = ClassMenuPresenter.form(view, form, true);
        String rendered = page.title() + "\n" + String.join("\n", page.bodyLines()) + "\n"
                + String.join("\n", page.actions().stream().map(action -> action.label() + "\n" + action.tooltip()).toList());
        assertFalse(rendered.contains("Paladin"), "no English class name is left:\n" + rendered);
        assertTrue(rendered.contains("Descripción de prueba."), "the signature description is translated:\n" + rendered);
        assertTrue(rendered.contains(ClassMenuStyle.gradient(ClassMenuStyle.RED, "Bloqueado")),
                "the lock state is translated:\n" + rendered);
        assertFalse(rendered.contains("Locked"), "no English lock state is left:\n" + rendered);
        assertTrue(rendered.contains("&cNecesitas nivel &f10 &cen &f"), "the lock line is translated:\n" + rendered);
        assertFalse(rendered.contains("You need level"), "no English lock line is left:\n" + rendered);

        // Colours and icons follow the resource, so a translated name keeps Resolve's gold and shield.
        assertEquals(ClassMenuStyle.gradient(ClassMenuStyle.GOLD, "Paladín"), page.title());
        assertTrue(rendered.contains(ClassMenuStyle.gradient(ClassMenuStyle.GOLD, "Determinación")),
                "the resource line keeps its colour:\n" + rendered);
        assertEquals(Material.SHIELD, ClassMenuInventoryAdapter.rootMaterial(form));

        // A damage-taken reduction stays a green bonus under its translated label.
        ClassMenuView.PassiveView aegis = new ClassMenuView.PassiveView("Aegis", "Fixture", 1, false,
                ClassMenuProjector.passiveStats("aegis", 1));
        String bonus = String.join("\n", ClassMenuBonusText.lines(form, aegis));
        assertTrue(bonus.contains("&7Daño recibido por vínculos &a-8.5%"), "the reduction is shown as a bonus:\n" + bonus);
    }

    private static void assertRow(TranslationCsvParser.TranslationData data, String key, String english) {
        assertNotNull(data.get(key, "en"), "missing row " + key);
        assertEquals(english, data.get(key, "en"), key + " en");
        assertEquals(english, data.get(key, CODE), key + " starts as its English for the translator");
    }

    /** A player past the starter band whose skills are all level 3, so Paladin is locked behind its skills. */
    private static ClassMenuView lockedPaladinView(ClassCatalog catalog) {
        UUID playerId = UUID.randomUUID();
        Map<SkillType, Integer> levels = new EnumMap<>(SkillType.class);
        for (SkillType skill : SkillType.values()) levels.put(skill, 3);
        ClassProgressionModule progression = new ClassProgressionModule(catalog,
                id -> Optional.of(new FoundationLevelSnapshot(id, levels)), new StarterStore(), Runnable::run);
        ProfileSnapshot profile = progression.load(playerId).join();
        return ClassMenuProjector.project(catalog, profile, levels::get);
    }

    private static String setLanguage(String language) throws Exception {
        Field field = DefaultConfig.class.getDeclaredField("language");
        field.setAccessible(true);
        String previous = (String) field.get(null);
        field.set(null, language);
        return previous;
    }

    private static final class StarterStore implements ClassProgressionStore {
        private StoredClassProfile profile;
        private final Map<String, StoredClassProgress> rows = new LinkedHashMap<>();

        @Override
        public StoredClassProfile loadOrCreateProfile(UUID playerId, int catalogVersion) {
            if (profile == null) {
                for (ClassFormDefinition root : BuiltInClassContent.catalog().roots())
                    if (root.band() == ClassBand.STARTER)
                        rows.put(root.id(), new StoredClassProgress(playerId, root.id(),
                                SkillXPCalculator.totalXPForLevel(root.band().effectiveEnd()), catalogVersion, true));
                profile = new StoredClassProfile(playerId, null, InputProfile.DEFAULT.storedId(), catalogVersion);
            }
            return profile;
        }

        @Override
        public List<StoredClassProgress> loadAllProgress(UUID playerId) {
            return new ArrayList<>(rows.values());
        }

        @Override
        public void saveProfile(StoredClassProfile profile) {
            this.profile = profile;
        }

        @Override
        public void saveProgress(StoredClassProgress progress) {
            rows.put(progress.formId(), progress);
        }

        @Override
        public void savePlayerAggregate(StoredClassProfile profile, Collection<StoredClassProgress> progress) {
            saveProfile(profile);
            progress.forEach(this::saveProgress);
        }
    }
}
