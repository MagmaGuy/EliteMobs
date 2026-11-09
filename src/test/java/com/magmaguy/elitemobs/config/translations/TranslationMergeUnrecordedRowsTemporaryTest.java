package com.magmaguy.elitemobs.config.translations;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DefaultConfig;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * crqyyds, #suggestions 1569164888842965084: a downloaded translation update must not replace a translation that
 * EliteMobs has no record of shipping, and must record what it writes so a later edit survives the next update.
 */
@EnabledIfEnvironmentVariable(named = "NIGHTBREAK_TEMP_TICKET_TESTS", matches = "true")
class TranslationMergeUnrecordedRowsTemporaryTest {
    private static final String LIVE = """
            "key","en","fr"
            "text.aaa","Hello","Bonjour"
            "text.bbb","Bye","Au revoir mec"
            "text.filled","Sword","Épée"
            "ui.unregistered","Click","Clic"
            "ui.placeholder","Close","Close"
            "ui.blank","Back",""
            "ui.current","Yes","Oui"
            "menu.lore[0]","A","a"
            "menu.lore[1]","B","b"
            """;
    private static final String BASELINE = """
            "key","en","fr"
            "text.aaa","Hello","Bonjour"
            "text.bbb","Bye","Au revoir"
            "text.filled","Sword",""
            "menu.lore[0]","A","a"
            "menu.lore[1]","B","b"
            """;
    private static final String PUBLISHED = """
            "key","en","fr"
            "text.aaa","Hello","Salut"
            "text.bbb","Bye","Adieu"
            "text.filled","Sword","Glaive"
            "ui.unregistered","Click","Cliquez"
            "ui.placeholder","Close","Fermer"
            "ui.blank","Back","Retour"
            "ui.current","Yes","Oui"
            "menu.lore[0]","A","x"
            "menu.lore[1]","B","y"
            "ui.fresh","Open","Ouvrir"
            "somefile.name","Hello","Salut"
            """;
    private static final String PUBLISHED_AGAIN = """
            "key","en","fr"
            "text.aaa","Hello","Coucou"
            "ui.unregistered","Click","Cliquer"
            "ui.placeholder","Close","Fermer tout"
            "ui.current","Yes","Oui oui"
            "ui.fresh","Open","Ouvrir la porte"
            """;

    private JavaPlugin previousPlugin;
    private String previousLanguage;
    private boolean previousAutoUpdate;
    private Path folder;
    private TranslationsConfigFields fields;

    @BeforeEach void open() throws Exception {
        MockBukkit.mock();
        previousPlugin = MetadataHandler.PLUGIN;
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin();
        previousLanguage = DefaultConfig.getLanguage();
        previousAutoUpdate = DefaultConfig.isAutoUpdateTranslations();
        setDefault("language", "french");
        setDefault("autoUpdateTranslations", true);
        folder = MetadataHandler.PLUGIN.getDataFolder().toPath().resolve("translations");
        Files.createDirectories(folder);
        write("french.csv", LIVE);
        write("french_data.csv", BASELINE);
    }

    @AfterEach void close() throws Exception {
        if (fields != null) fields.shutdown();
        setDefault("language", previousLanguage);
        setDefault("autoUpdateTranslations", previousAutoUpdate);
        MetadataHandler.PLUGIN = previousPlugin;
        MockBukkit.unmock();
    }

    @Test void unrecordedTranslationsAreKeptAndMergedRowsAreRecorded() throws Exception {
        write("french.csv.update", PUBLISHED);
        fields = new TranslationsConfigFields();

        assertEquals("Salut", fields.getRaw("text", "aaa"), "a row holding its recorded translation takes the update");
        assertEquals("Au revoir mec", fields.getRaw("text", "bbb"), "a row edited since it was recorded is kept");
        assertEquals("Épée", fields.getRaw("text", "filled"), "a translation filled in after a blank was recorded is kept");
        assertEquals("Clic", fields.getRaw("ui", "unregistered"), "a translation with no record is kept");
        assertEquals("Fermer", fields.getRaw("ui", "placeholder"), "an unrecorded English placeholder takes the update");
        assertEquals("Retour", fields.getRaw("ui", "blank"), "an unrecorded blank takes the update");
        assertEquals(List.of("x", "y"), fields.getRaw("menu", "lore"));
        assertEquals("Ouvrir", fields.getRaw("ui", "fresh"));
        assertNull(fields.getRaw("somefile", "name"), "a field-key copy of a content line is not added");

        fields.shutdown();
        fields = null;
        var baseline = TranslationCsvParser.parse(folder.resolve("french_data.csv"));
        assertEquals("Salut", baseline.get("text.aaa", "fr"));
        assertEquals("Au revoir", baseline.get("text.bbb", "fr"));
        assertFalse(baseline.hasKey("ui.unregistered"), "a kept unrecorded row stays unrecorded");
        for (String[] row : new String[][]{{"ui.placeholder", "Close", "Fermer"}, {"ui.blank", "Back", "Retour"},
                {"ui.current", "Yes", "Oui"}, {"ui.fresh", "Open", "Ouvrir"}}) {
            assertEquals(row[1], baseline.get(row[0], "en"), row[0] + " records its English");
            assertEquals(row[2], baseline.get(row[0], "fr"), row[0] + " records the downloaded translation");
        }
    }

    @Test void editsAfterAMergeSurviveTheNextUpdate() throws Exception {
        write("french.csv.update", PUBLISHED);
        fields = new TranslationsConfigFields();
        fields.shutdown();
        fields = null;

        var live = TranslationCsvParser.parse(folder.resolve("french.csv"));
        live.set("text.aaa", "fr", "Salut toi");
        live.set("ui.placeholder", "fr", "Fermez");
        live.set("ui.fresh", "fr", "Ouvre");
        TranslationCsvParser.write(live, folder.resolve("french.csv"));
        write("french.csv.update", PUBLISHED_AGAIN);
        fields = new TranslationsConfigFields();

        assertEquals("Salut toi", fields.getRaw("text", "aaa"));
        assertEquals("Fermez", fields.getRaw("ui", "placeholder"), "an edit to a row only the merge recorded is kept");
        assertEquals("Ouvre", fields.getRaw("ui", "fresh"), "an edit to a row the merge added is kept");
        assertEquals("Clic", fields.getRaw("ui", "unregistered"), "an unrecorded row is kept again");
        assertEquals("Oui oui", fields.getRaw("ui", "current"), "an untouched recorded row still takes updates");
    }

    private void write(String name, String contents) throws Exception {
        Files.writeString(folder.resolve(name), contents, StandardCharsets.UTF_8);
    }

    private static void setDefault(String field, Object value) throws Exception {
        var declared = DefaultConfig.class.getDeclaredField(field);
        declared.setAccessible(true);
        declared.set(null, value);
    }
}
