package com.magmaguy.elitemobs.advancedcombat.weapons;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfigFields;
import com.magmaguy.elitemobs.config.translations.TranslationCsvParser;
import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.ChatColor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The Advanced Arcane Wand and Staff are built in code, not from an item file, and still show the server's language:
 * their name and lore are content text rows, keyed by their English like any custom item's.
 */
class AdvancedMagicWeaponTranslationTest {
    private static final String LANGUAGE = "chineseSimplified";
    private static final String CODE = "zh_cn";

    private org.bukkit.plugin.java.JavaPlugin previousPlugin;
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
    void theWandAndStaffShowTheirTranslation() throws Exception {
        CustomItemsConfigFields wand = AdvancedMagicWeaponItems.wand();
        CustomItemsConfigFields staff = AdvancedMagicWeaponItems.staff();
        assertEquals("Advanced Arcane Wand", ChatColor.stripColor(wand.getName()), "English until translated");
        // Shutting down writes the rows the way a server leaves them for its translator.
        TranslationsConfig.shutdown();

        TranslationCsvParser.TranslationData data = TranslationCsvParser.parse(csv);
        data.set(textRow(data, "<gradient:#D9B8FF:#8A5CFF>Advanced Arcane Wand</gradient>"), CODE,
                "<gradient:#D9B8FF:#8A5CFF>高级奥术魔杖</gradient>");
        data.set(textRow(data, "<gradient:#76EFC4:#00C96E:#0A7A44>Advanced Staff of Wonders</gradient>"), CODE,
                "<gradient:#76EFC4:#00C96E:#0A7A44>高级奇迹法杖</gradient>");
        data.set(textRow(data, String.join("\n", AdvancedMagicWeaponItems.WAND_LORE)), CODE,
                List.of("&7左键发射追踪魔法飞弹。", "&7飞弹向上和两侧弧线飞向目标。", "&8随魔杖技能和物品等级成长。"));
        TranslationCsvParser.write(data, csv);
        new TranslationsConfig();

        wand = AdvancedMagicWeaponItems.wand();
        staff = AdvancedMagicWeaponItems.staff();
        assertEquals("高级奥术魔杖", ChatColor.stripColor(wand.getName()));
        assertEquals(ChatColorConverter.convert("<gradient:#D9B8FF:#8A5CFF>高级奥术魔杖</gradient>"), wand.getName(),
                "the gradient is kept, expanded the way an item file's name is");
        assertEquals("高级奇迹法杖", ChatColor.stripColor(staff.getName()));
        assertEquals(ChatColorConverter.convert(List.of("&7左键发射追踪魔法飞弹。", "&7飞弹向上和两侧弧线飞向目标。",
                "&8随魔杖技能和物品等级成长。")), wand.getLore());
    }

    /** The key of the content text row whose English is this text. */
    private static String textRow(TranslationCsvParser.TranslationData data, String english) {
        for (String key : data.getKeys()) {
            Object value = data.get(key, "en");
            String text = value instanceof List<?> list ? String.join("\n", list.stream().map(String::valueOf).toList())
                    : (String) value;
            if (key.startsWith("text.") && english.equals(text)) return key;
        }
        assertNotNull(null, "no text row for " + english);
        return null;
    }

    private static String setLanguage(String language) throws Exception {
        Field field = DefaultConfig.class.getDeclaredField("language");
        field.setAccessible(true);
        String previous = (String) field.get(null);
        field.set(null, language);
        return previous;
    }
}
