package com.magmaguy.elitemobs.config.customarenas;

import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ArenaPlayerLimitTest {
    @BeforeEach void open() { MockBukkit.mock(); }

    @AfterEach void close() { MockBukkit.unmock(); }

    @ParameterizedTest
    @CsvSource({"'',100", "'maximumPlayerCount: 0',100", "'maximumPlayerCount: 5',5"})
    void anArenaWithoutALimitIsNotLimitedToOnePlayer(String yaml, int expected) throws Exception {
        var file = new YamlConfiguration();
        file.loadFromString(yaml);
        var fields = new CustomArenasConfigFields("arena.yml", true);
        fields.setFileConfiguration(file);
        try (var translations = mockStatic(TranslationsConfig.class, answer -> answer.getArgument(answer.getArguments().length - 1))) {
            fields.processConfigFields();
        }
        assertEquals(expected, fields.getMaximumPlayerCount());
    }
}
