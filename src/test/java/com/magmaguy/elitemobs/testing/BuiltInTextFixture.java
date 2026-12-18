package com.magmaguy.elitemobs.testing;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.GamblingConfig;
import com.magmaguy.elitemobs.config.QuestsConfig;
import com.magmaguy.elitemobs.config.TransportConfig;
import com.magmaguy.elitemobs.config.menus.MenusConfig;
import com.magmaguy.elitemobs.config.translations.TranslationCsvParser;
import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import com.magmaguy.magmacore.MagmaCore;
import org.bukkit.plugin.java.JavaPlugin;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * A mocked server with config.yml set to one language, loading the configuration files that own the built-in text
 * moved out of code: config.yml, Quests.yml, GamblingSettings.yml, Transport.yml and the premade menus.
 */
public final class BuiltInTextFixture implements AutoCloseable {
    public static final String CHINESE = "chineseSimplified";
    public static final String CHINESE_CODE = "zh_cn";

    private final JavaPlugin previousPlugin;
    private final MagmaCore previousCore;
    private final Path dataFolder;

    public BuiltInTextFixture(String language) throws Exception {
        MockBukkit.mock();
        previousPlugin = MetadataHandler.PLUGIN;
        JavaPlugin plugin = MockBukkit.createMockPlugin("EliteMobs");
        MetadataHandler.PLUGIN = plugin;
        Field coreInstance = MagmaCore.class.getDeclaredField("instance");
        coreInstance.setAccessible(true);
        previousCore = MagmaCore.getInstance();
        coreInstance.set(null, null);
        MagmaCore.createInstance(plugin);
        dataFolder = plugin.getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        Files.writeString(dataFolder.resolve("config.yml"), "language: " + language + "\nautoUpdateTranslations: false\n");
        load();
    }

    /** Loads config.yml, which starts the translations, then the files whose text is checked. */
    public void load() {
        new DefaultConfig();
        new QuestsConfig();
        new GamblingConfig();
        new TransportConfig();
        new MenusConfig();
    }

    public Path csv() {
        return dataFolder.resolve("translations").resolve(CHINESE + ".csv");
    }

    /** Writes the language file as a server leaves it for its translator. */
    public TranslationCsvParser.TranslationData writtenLanguageFile() throws Exception {
        TranslationsConfig.shutdown();
        return TranslationCsvParser.parse(csv());
    }

    /** Puts these rows in the language column and reloads, as a translator's edit followed by /em reload would. */
    public void translate(Map<String, String> rows) throws Exception {
        TranslationCsvParser.TranslationData data = writtenLanguageFile();
        rows.forEach((key, translation) -> data.set(key, CHINESE_CODE, translation));
        TranslationCsvParser.write(data, csv());
        load();
    }

    public Path dataFolder() {
        return dataFolder;
    }

    @Override
    public void close() throws Exception {
        try {
            TranslationsConfig.shutdown();
            Field language = DefaultConfig.class.getDeclaredField("language");
            language.setAccessible(true);
            language.set(null, "english");
            new TranslationsConfig();
        } finally {
            MetadataHandler.PLUGIN = previousPlugin;
            Field coreInstance = MagmaCore.class.getDeclaredField("instance");
            coreInstance.setAccessible(true);
            coreInstance.set(null, previousCore);
            MockBukkit.unmock();
        }
    }
}
