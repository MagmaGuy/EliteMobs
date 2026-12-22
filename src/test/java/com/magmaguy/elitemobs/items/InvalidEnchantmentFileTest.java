package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;

/** An enchantment file that cannot be read turns off that enchantment, not EliteMobs. */
class InvalidEnchantmentFileTest {
    public static class ResourcePlugin extends JavaPlugin {
        @Override public InputStream getResource(String name) {
            return InvalidEnchantmentFileTest.class.getClassLoader().getResourceAsStream(name);
        }
    }

    private JavaPlugin previousPlugin;
    private Path folder;

    @BeforeEach
    void open() {
        MockBukkit.mock();
        previousPlugin = MetadataHandler.PLUGIN;
        MetadataHandler.PLUGIN = MockBukkit.loadSimple(ResourcePlugin.class);
        folder = MetadataHandler.PLUGIN.getDataFolder().toPath().resolve("enchantments");
        EliteEnchantmentCatalog.prepare();
    }

    @AfterEach
    void close() {
        EliteEnchantmentCatalog.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = previousPlugin;
    }

    @Test
    void brokenFilesAreLeftOutAndNamed() throws IOException {
        Set<String> all = EliteEnchantmentCatalog.definitionIds();
        assertTrue(all.contains("elitemobs:drilling") && all.contains("elitemobs:hunter"), all.toString());
        Files.writeString(folder.resolve("drilling.yml"), "name: [unclosed\n");
        Files.writeString(folder.resolve("my_effect.yml"), "name: My effect\nmaxLevel: 1\nscript: missing.lua\n");

        List<String> warnings = prepareAgain(2);

        assertTrue(warnings.stream().anyMatch(line -> line.contains("drilling.yml")), warnings.toString());
        assertTrue(warnings.stream().anyMatch(line -> line.contains("my_effect.yml")), warnings.toString());
        assertEquals(all.size() - 1, EliteEnchantmentCatalog.definitionIds().size());
        assertFalse(EliteEnchantmentCatalog.definitionIds().contains("elitemobs:drilling"));
        assertTrue(EliteEnchantmentCatalog.ownsFilename("drilling.yml"), "items that carry it keep it as a custom enchantment");
    }

    @Test
    void aSecondFileForTheSameEnchantmentIsLeftOut() throws IOException {
        Set<String> all = EliteEnchantmentCatalog.definitionIds();
        Files.copy(folder.resolve("hunter.yml"), folder.resolve("hunter.yaml"));
        prepareAgain(1);
        assertEquals(all, EliteEnchantmentCatalog.definitionIds());
    }

    @Test
    void aMissingDefaultIsWrittenAlthoughAnotherFileIsBroken() throws IOException {
        Files.writeString(folder.resolve("drilling.yml"), "name: [unclosed\n");
        for (String name : List.of("critical_strikes", "hunter", "summon_wolf")) Files.delete(folder.resolve(name + ".yml"));
        prepareAgain(1);
        assertTrue(EliteEnchantmentCatalog.definitionIds().containsAll(
                Set.of("elitemobs:critical_strikes", "elitemobs:hunter", "elitemobs:summon_wolf")));
    }

    private static List<String> prepareAgain(int expectedWarnings) {
        ArgumentCaptor<String> warnings = ArgumentCaptor.forClass(String.class);
        try (var logger = mockStatic(Logger.class)) {
            EliteEnchantmentCatalog.prepare();
            logger.verify(() -> Logger.warn(warnings.capture()), times(expectedWarnings));
        }
        return warnings.getAllValues();
    }
}
