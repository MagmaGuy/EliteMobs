package com.magmaguy.elitemobs.playerdata.statusscreen;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.translations.TranslationCsvParser;
import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.ChatColor;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Classes entry of the player status menu, the main menu's button and the dialog's page, reads its words from the
 * class menu's language keys, {@code advanced_combat_menu.<key>}.
 */
class ClassesEntryTranslationTest {
    private static final String LANGUAGE = "chineseSimplified";
    private static final String CODE = "zh_cn";
    private static final Map<String, String> ROWS = Map.of(
            "classesTitle", "Classes",
            "classesButtonDescription", "Inspect class branches, requirements, levels, and your active selection.",
            "clickToOpen", "&eClick to open.",
            "classesDialogBody", "&7Choose a class and inspect its progression.",
            "openClasses", "Open Classes");

    private org.bukkit.plugin.java.JavaPlugin previousPlugin;
    private String previousLanguage;
    private Path csv;

    @BeforeEach
    void open() {
        MockBukkit.mock();
        previousPlugin = MetadataHandler.PLUGIN;
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        csv = MetadataHandler.PLUGIN.getDataFolder().toPath().resolve("translations").resolve(LANGUAGE + ".csv");
        previousLanguage = DefaultConfig.getLanguage();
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
    void inEnglishTheEntryIsUnchanged() throws Exception {
        setLanguage("english");
        new TranslationsConfig();

        ItemStack item = CoverPage.classesItem();
        assertEquals(ChatColorConverter.convert("&dClasses"), item.getItemMeta().getDisplayName());
        assertEquals(ChatColorConverter.convert(List.of("&7Inspect class branches, requirements,",
                "&7levels, and your active selection.", "", "&eClick to open.")), item.getItemMeta().getLore());

        PlayerStatusScreenDialog.ClassesDialogText dialog = PlayerStatusScreenDialog.classesDialogText();
        assertEquals("<g:#6D3AA8:#A855F7>⚗ Classes</g>", dialog.title());
        assertEquals("&7Choose a class and inspect its progression.", dialog.body());
        assertEquals("<g:#267A78:#58B8A9>Open Classes</g>", dialog.button());
    }

    @Test
    void aTranslatedLanguageFileChangesTheEntry() throws Exception {
        setLanguage(LANGUAGE);
        new TranslationsConfig();
        ClassText.registerAll();
        // Shutting down writes the language file the way a server leaves it for its translator.
        TranslationsConfig.shutdown();

        TranslationCsvParser.TranslationData data = TranslationCsvParser.parse(csv);
        ROWS.forEach((key, english) ->
                assertEquals(english, data.get(ClassText.UI_FILE + "." + key, "en"), "row " + key + " is written"));
        data.set(ClassText.UI_FILE + ".classesTitle", CODE, "职业");
        data.set(ClassText.UI_FILE + ".classesButtonDescription", CODE, "查看职业分支、需求、等级和当前选择。");
        data.set(ClassText.UI_FILE + ".clickToOpen", CODE, "&e点击打开。");
        data.set(ClassText.UI_FILE + ".classesDialogBody", CODE, "&7选择职业并查看其成长。");
        data.set(ClassText.UI_FILE + ".openClasses", CODE, "打开职业");
        TranslationCsvParser.write(data, csv);
        new TranslationsConfig();

        ItemMeta meta = CoverPage.classesItem().getItemMeta();
        assertEquals(ChatColorConverter.convert("&d职业"), meta.getDisplayName());
        assertEquals(List.of("查看职业分支、需求、等级和当前选择。", "", "点击打开。"),
                meta.getLore().stream().map(ChatColor::stripColor).toList());
        assertEquals(ChatColorConverter.convert("&7查看职业分支、需求、等级和当前选择。"), meta.getLore().getFirst(),
                "the description keeps its grey");

        PlayerStatusScreenDialog.ClassesDialogText dialog = PlayerStatusScreenDialog.classesDialogText();
        assertEquals("<g:#6D3AA8:#A855F7>⚗ 职业</g>", dialog.title());
        assertEquals("&7选择职业并查看其成长。", dialog.body());
        assertEquals("<g:#267A78:#58B8A9>打开职业</g>", dialog.button());
    }

    private static void setLanguage(String language) throws Exception {
        Field field = DefaultConfig.class.getDeclaredField("language");
        field.setAccessible(true);
        field.set(null, language);
    }
}
