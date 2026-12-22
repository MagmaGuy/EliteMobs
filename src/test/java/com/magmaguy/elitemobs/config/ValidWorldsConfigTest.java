package com.magmaguy.elitemobs.config;

import com.magmaguy.magmacore.MagmaCore;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** World names can contain dots, which Bukkit's YAML paths otherwise read as nested sections. */
class ValidWorldsConfigTest {
    @TempDir Path directory;
    private ServerMock server;
    private MockedStatic<MagmaCore> core;

    @BeforeEach
    void start() {
        server = MockBukkit.mock();
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        MagmaCore instance = mock(MagmaCore.class);
        when(instance.getRequestingPlugin()).thenReturn(plugin);
        core = mockStatic(MagmaCore.class);
        core.when(MagmaCore::getInstance).thenReturn(instance);
    }

    @AfterEach
    void stop() {
        core.close();
        MockBukkit.unmock();
    }

    @Test
    void settingsNestedByOlderVersionsAreKept() throws IOException {
        World world = server.addSimpleWorld("world");
        World dotted = server.addSimpleWorld("world_1.21");
        World deeper = server.addSimpleWorld("world_1.21.4");
        World enabled = server.addSimpleWorld("mine.resource");
        load("""
                disableEliteItemPowersInInvalidWorlds: true
                validWorlds:
                  world: false
                  world_1:
                    '21': false
                  mine:
                    resource: true
                """);
        for (int restart = 0; restart < 2; restart++) {
            assertFalse(ValidWorldsConfig.isValidWorld(world));
            assertFalse(ValidWorldsConfig.isValidWorld(dotted));
            assertTrue(ValidWorldsConfig.isValidWorld(enabled));
            assertTrue(ValidWorldsConfig.isValidWorld(deeper), "a world without an entry gets the default");
            assertEquals(Set.of("mine.resource", "world_1.21.4"), Set.copyOf(ValidWorldsConfig.getValidWorlds()));
            assertEquals(Map.of("world", false, "world_1.21", false, "world_1.21.4", true, "mine.resource", true), savedWorlds());
            new ValidWorldsConfig();
        }
        var player = server.addPlayer();
        player.teleport(dotted.getSpawnLocation());
        assertTrue(ValidWorldsConfig.itemPowersDormant(player));
        player.teleport(enabled.getSpawnLocation());
        assertFalse(ValidWorldsConfig.itemPowersDormant(player));
    }

    @Test
    void worldsLoadedLaterAreAddedUnderTheirWholeName() throws IOException {
        server.addSimpleWorld("world");
        load("");
        World late = server.addSimpleWorld("late.world");
        ValidWorldsConfig.addWorld("late.world");
        ValidWorldsConfig.addWorld("late.world");
        assertTrue(ValidWorldsConfig.isValidWorld(late));
        assertEquals(Map.of("world", true, "late.world", true), savedWorlds());
        assertEquals(1, ValidWorldsConfig.getValidWorlds().stream().filter("late.world"::equals).count());
    }

    @Test
    void aWorldThatIsNotLoadedKeepsItsSetting() throws IOException {
        server.addSimpleWorld("world");
        load("""
                validWorlds:
                  later: false
                  later.too: false
                """);
        assertEquals(Map.of("world", true, "later", false, "later.too", false), savedWorlds());
    }

    private void load(String yaml) throws IOException {
        Files.writeString(directory.resolve("ValidWorlds.yml"), yaml);
        new ValidWorldsConfig();
    }

    /** What the file holds, read without splitting names at their dots. */
    private Map<String, Object> savedWorlds() {
        var saved = new YamlConfiguration();
        saved.options().pathSeparator('\0');
        assertDoesNotThrow(() -> saved.load(directory.resolve("ValidWorlds.yml").toFile()));
        assertTrue(saved.contains("disableEliteItemPowersInInvalidWorlds"));
        return saved.getConfigurationSection("validWorlds").getValues(false);
    }
}
