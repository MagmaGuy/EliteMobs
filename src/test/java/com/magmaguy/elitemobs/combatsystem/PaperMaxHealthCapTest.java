package com.magmaguy.elitemobs.combatsystem;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Paper 26.4 keeps the max health cap in config/paper-global.yml; spigot.yml is gone there. */
class PaperMaxHealthCapTest {
    private static final String PAPER_GLOBAL = """
            # This is the global configuration file for Paper.
            _version: 31
            anticheat:
              obfuscation:
                items:
                  all-models:
                    also-obfuscate: []
            attributes:
              # Overrides the maximum value of attributes, by attribute id.
              overrides:
                minecraft:attack_damage:
                  max: 2048.0
            %s
            block-updates:
              disable-noteblock-updates: false
            """;

    private static File write(Path folder, String maxHealthOverride) throws IOException {
        Path file = folder.resolve("paper-global.yml");
        Files.writeString(file, PAPER_GLOBAL.formatted(maxHealthOverride), StandardCharsets.UTF_8);
        return file.toFile();
    }

    private static YamlConfiguration read(File file) {
        return YamlConfiguration.loadConfiguration(file);
    }

    @Test
    void aMissingOverrideIsAddedAndTheRestOfTheFileKeepsItsValues(@TempDir Path folder) throws IOException {
        File file = write(folder, "");

        assertEquals(LevelScaling.PaperCap.RAISED, LevelScaling.raisePaperMaxHealthCap(file));

        YamlConfiguration saved = read(file);
        assertEquals(LevelScaling.DEFAULT_MINECRAFT_MAX_HEALTH, saved.getDouble(LevelScaling.PAPER_MAX_HEALTH_KEY));
        assertEquals(2048D, saved.getDouble("attributes.overrides.minecraft:attack_damage.max"));
        assertEquals(31, saved.getInt("_version"));
        assertFalse(saved.getBoolean("block-updates.disable-noteblock-updates", true));
        assertTrue(Files.readString(file.toPath()).contains("# Overrides the maximum value of attributes"), "comments stay");
    }

    @Test
    void aLowerOverrideIsRaised(@TempDir Path folder) throws IOException {
        File file = write(folder, "    minecraft:max_health:\n      max: 1024.0");

        assertEquals(LevelScaling.PaperCap.RAISED, LevelScaling.raisePaperMaxHealthCap(file));

        assertEquals(LevelScaling.DEFAULT_MINECRAFT_MAX_HEALTH, read(file).getDouble(LevelScaling.PAPER_MAX_HEALTH_KEY));
    }

    @Test
    void aHighEnoughOverrideLeavesTheFileUntouched(@TempDir Path folder) throws IOException {
        File file = write(folder, "    minecraft:max_health:\n      max: 2.0E15");
        String before = Files.readString(file.toPath());

        assertEquals(LevelScaling.PaperCap.SUFFICIENT, LevelScaling.raisePaperMaxHealthCap(file));

        assertEquals(before, Files.readString(file.toPath()));
    }

    @Test
    void aServerWithoutTheFileIsLeftAlone(@TempDir Path folder) throws IOException {
        File absent = folder.resolve("paper-global.yml").toFile();

        assertEquals(LevelScaling.PaperCap.NO_FILE, LevelScaling.raisePaperMaxHealthCap(absent));

        assertFalse(absent.exists());
    }
}
