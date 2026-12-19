package com.magmaguy.elitemobs.config;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfigFields;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfig;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfig;
import com.magmaguy.magmacore.MagmaCore;
import com.magmaguy.magmacore.config.OutdatedConfigurationArchive;
import com.magmaguy.magmacore.enchantments.EnchantmentCatalog;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConfigurationRetirementTest {
    private ResourcePlugin plugin;

    public static class ResourcePlugin extends JavaPlugin {
        @Override public InputStream getResource(String name) {
            return ConfigurationRetirementTest.class.getClassLoader().getResourceAsStream(name);
        }
    }

    @BeforeEach void open() throws Exception {
        resetMagmaCoreInstance();
        MockBukkit.mock();
        plugin = MockBukkit.loadSimple(ResourcePlugin.class);
        MetadataHandler.PLUGIN = plugin;
        OutdatedConfigurationArchive.register(plugin);
    }
    @AfterEach void close() throws Exception {
        OutdatedConfigurationArchive.unregister(plugin);
        MockBukkit.unmock();
        resetMagmaCoreInstance();
    }

    private static void resetMagmaCoreInstance() throws Exception {
        // Each MockBukkit server owns a different plugin data directory.
        var instance = MagmaCore.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, null);
    }

    @Test void retiredSharedDefaultIsArchivedBeforeItsRealBundledReplacementIsGenerated() throws Exception {
        Path directory = plugin.getDataFolder().toPath().resolve("enchantments");
        Files.createDirectories(directory);
        Path old = directory.resolve("loud_strikes.yml");
        String contents = "# customized\r\nisEnabled: true\r\nname: Custom old name\r\nmaxLevelV2: 99\r\n";
        Files.writeString(old, contents);
        OutdatedConfigurationArchive.archiveFor(plugin);
        assertFalse(Files.exists(old));
        EnchantmentCatalog.initializeDefaults(plugin, directory, List.of("loud_strikes"));
        var replacement = YamlConfiguration.loadConfiguration(old.toFile());
        assertEquals("loud_strikes.lua", replacement.getString("script"));
        assertTrue(Files.isRegularFile(directory.resolve("loud_strikes.lua")));
        assertFalse(replacement.contains("maxLevelV2"));
        Path archive = plugin.getDataFolder().toPath().getParent().resolve("MagmaCore/outdated files");
        try (var files = Files.walk(archive)) {
            var originals = files.filter(Files::isRegularFile).toList();
            assertEquals(1, originals.size());
            assertEquals(contents, Files.readString(originals.getFirst()));
        }
        OutdatedConfigurationArchive.archiveFor(plugin);
        assertTrue(Files.exists(old));
    }

    @Test void welcomeQuestWithScottyIsArchivedAndRegeneratedWithoutHim() throws Exception {
        Path directory = plugin.getDataFolder().toPath().resolve("customquests");
        Files.createDirectories(directory);
        Path quest = directory.resolve("ag_welcome_quest_1.yml");
        String contents = "# customized welcome quest\r\nname: My welcome quest\r\ncustomObjectives:\r\n"
                + "  Objective13:\r\n    objectiveType: DIALOG\r\n    filename: scroll_applier_config.yml\r\n    npcName: Scotty\r\n";
        Files.writeString(quest, contents);
        OutdatedConfigurationArchive.archiveFor(plugin);
        assertFalse(Files.exists(quest));
        MagmaCore.createInstance(plugin);
        new CustomQuestsConfig();
        var fields = CustomQuestsConfig.getCustomQuests().get("ag_welcome_quest_1.yml");
        assertNotNull(fields);
        assertTrue(fields.isEnabled());
        var replacement = YamlConfiguration.loadConfiguration(quest.toFile());
        var objectives = replacement.getConfigurationSection("customObjectives");
        assertNotNull(objectives);
        assertEquals(14, objectives.getKeys(false).size());
        assertFalse(objectives.contains("Objective13"));
        // Kelly the scrapper was removed with elite scrap.
        assertFalse(objectives.contains("Objective9"));
        for (String objective : objectives.getKeys(false)) {
            assertNotEquals("scroll_applier_config.yml", objectives.getString(objective + ".filename"));
            assertNotEquals("scrapper_config.yml", objectives.getString(objective + ".filename"));
        }
        assertEquals("wood_league_arena_master.yml", objectives.getString("Objective14.filename"));
        assertEquals("story_dungeons_quest_giver.yml", objectives.getString("Objective15.filename"));
        assertEquals("training_dummy_lv1.yml", objectives.getString("Objective16.filename"));
        String regenerated = Files.readString(quest);
        OutdatedConfigurationArchive.archiveFor(plugin);
        assertEquals(regenerated, Files.readString(quest));
        Path archive = plugin.getDataFolder().toPath().getParent().resolve("MagmaCore/outdated files");
        try (var files = Files.walk(archive)) {
            var originals = files.filter(Files::isRegularFile).toList();
            assertEquals(1, originals.size());
            assertEquals(contents, Files.readString(originals.getFirst()));
        }
    }

    @Test void releasedGrapplingScriptIsReplacedAndCustomizedOnesStay() throws Exception {
        Path directory = plugin.getDataFolder().toPath().resolve("enchantments");
        Files.createDirectories(directory);
        Path script = directory.resolve("grappling_hook.lua");
        byte[] released;
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("retired/grappling_hook_10.9.7.lua")) {
            released = input.readAllBytes();
        }
        byte[] bundled;
        try (InputStream input = plugin.getResource("enchantments/grappling_hook.lua")) {
            bundled = input.readAllBytes();
        }
        Files.write(script, released);
        OutdatedConfigurationArchive.archiveFor(plugin);
        assertFalse(Files.exists(script));
        EnchantmentCatalog.initializeDefaults(plugin, directory, List.of("grappling_hook"));
        assertArrayEquals(bundled, Files.readAllBytes(script));
        // The regenerated default never matches, so later boots keep it.
        OutdatedConfigurationArchive.archiveFor(plugin);
        assertArrayEquals(bundled, Files.readAllBytes(script));
        Path archive = plugin.getDataFolder().toPath().getParent().resolve("MagmaCore/outdated files");
        try (var files = Files.walk(archive)) {
            var originals = files.filter(Files::isRegularFile).toList();
            assertEquals(1, originals.size());
            assertArrayEquals(released, Files.readAllBytes(originals.getFirst()));
        }
        byte[] customized = ("-- tuned pull speed\n" + new String(released, java.nio.charset.StandardCharsets.UTF_8))
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(script, customized);
        OutdatedConfigurationArchive.archiveFor(plugin);
        assertArrayEquals(customized, Files.readAllBytes(script));
    }

    @Test void retirementRulesNeverListACurrentBundledDefault() throws Exception {
        // A listed current default would be archived and regenerated on every boot.
        java.util.Map<String, java.util.Map<String, java.util.Set<String>>> retired = new java.util.HashMap<>();
        try (InputStream input = plugin.getResource(OutdatedConfigurationArchive.RULES_RESOURCE)) {
            java.util.Map<?, ?> rules = new org.yaml.snakeyaml.Yaml().load(input);
            for (var category : rules.entrySet())
                for (Object rule : (List<?>) category.getValue())
                    if (rule instanceof java.util.Map<?, ?> fields && fields.containsKey("sha256"))
                        for (Object file : (List<?>) fields.get("files"))
                            retired.computeIfAbsent((String) category.getKey(), ignored -> new java.util.HashMap<>())
                                    .computeIfAbsent((String) file, ignored -> new java.util.HashSet<>())
                                    .addAll(((List<?>) fields.get("sha256")).stream().map(String::valueOf).toList());
        }
        int powers = 0;
        for (Class<? extends com.magmaguy.elitemobs.config.luapowers.LuaPowersConfigFields> type :
                new com.magmaguy.magmacore.shaded.reflections.Reflections("com.magmaguy.elitemobs.config.luapowers.premade")
                        .getSubTypesOf(com.magmaguy.elitemobs.config.luapowers.LuaPowersConfigFields.class)) {
            if (java.lang.reflect.Modifier.isAbstract(type.getModifiers())) continue;
            var premade = type.getDeclaredConstructor().newInstance();
            assertFalse(retired.getOrDefault("powers", java.util.Map.of()).getOrDefault(premade.getFilename(), java.util.Set.of())
                    .contains(sourceHash(premade.getSource().getBytes(java.nio.charset.StandardCharsets.UTF_8))), premade.getFilename());
            powers++;
        }
        assertTrue(powers > 20, "premade Lua powers were found: " + powers);
        Path enchantments = Path.of(getClass().getClassLoader().getResource("enchantments/grappling_hook.lua").toURI()).getParent();
        try (var scripts = Files.list(enchantments)) {
            for (Path script : scripts.filter(path -> path.toString().endsWith(".lua")).toList())
                assertFalse(retired.getOrDefault("enchantments", java.util.Map.of())
                        .getOrDefault(script.getFileName().toString(), java.util.Set.of())
                        .contains(sourceHash(Files.readAllBytes(script))), script.getFileName().toString());
        }
    }

    private static String sourceHash(byte[] source) throws Exception {
        byte[] normalized = new String(source, java.nio.charset.StandardCharsets.UTF_8).replace("\r", "")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(normalized));
    }

    @Test void nativeDefaultsNoLongerRegenerateTheRetiredKey() {
        var fields = new EnchantmentsConfigFields("sharpness.yml", true, "Sharpness", 5, 1, true, 10);
        var yaml = new YamlConfiguration();
        fields.setFileConfiguration(yaml);
        fields.processConfigFields();
        assertEquals(5, yaml.getInt("maxLevel"));
        assertFalse(yaml.contains("maxLevelV2"));
    }

    @Test void oldSaintNickAndHisQuestAreArchivedAndOtherFilesStay() throws Exception {
        // santa.yml and xmas_quest_0.yml as a 10.9.22 server wrote them (Spigot 26.4 testbed, copied unchanged).
        Path npcs = plugin.getDataFolder().toPath().resolve("npcs");
        Path quests = plugin.getDataFolder().toPath().resolve("customquests");
        Files.createDirectories(npcs);
        Files.createDirectories(quests);
        byte[] santa = fixture("retired/saint-nick-10.9.22/santa.yml");
        byte[] quest = fixture("retired/saint-nick-10.9.22/xmas_quest_0.yml");
        Files.write(npcs.resolve("santa.yml"), santa);
        Files.write(quests.resolve("xmas_quest_0.yml"), quest);
        // An NPC and a quest that only share a file name pattern or nothing at all stay as they are.
        String otherNpc = "isEnabled: true\nname: Barkeep\nquestFileName:\n- my_quest.yml\n";
        String renamedSanta = "isEnabled: true\nname: My Santa\nquestFileName:\n- my_xmas_quest.yml\n";
        String otherQuest = "isEnabled: true\ncustomObjectives:\n  Objective1:\n    objectiveType: FETCH_ITEM\n    filename: my_present.yml\n";
        Files.writeString(npcs.resolve("barkeep.yml"), otherNpc);
        Files.writeString(npcs.resolve("my_santa.yml"), renamedSanta);
        Files.writeString(quests.resolve("my_xmas_quest.yml"), otherQuest);

        OutdatedConfigurationArchive.archiveFor(plugin);

        assertFalse(Files.exists(npcs.resolve("santa.yml")));
        assertFalse(Files.exists(quests.resolve("xmas_quest_0.yml")));
        assertEquals(otherNpc, Files.readString(npcs.resolve("barkeep.yml")));
        assertEquals(renamedSanta, Files.readString(npcs.resolve("my_santa.yml")));
        assertEquals(otherQuest, Files.readString(quests.resolve("my_xmas_quest.yml")));
        Path archive = plugin.getDataFolder().toPath().getParent().resolve("MagmaCore/outdated files");
        try (var files = Files.walk(archive)) {
            var originals = files.filter(Files::isRegularFile).toList();
            assertEquals(2, originals.size());
            var archived = originals.stream().map(path -> {
                try { return java.util.HexFormat.of().formatHex(Files.readAllBytes(path)); }
                catch (java.io.IOException exception) { throw new java.io.UncheckedIOException(exception); }
            }).collect(java.util.stream.Collectors.toSet());
            assertEquals(java.util.Set.of(java.util.HexFormat.of().formatHex(santa), java.util.HexFormat.of().formatHex(quest)), archived);
        }

        // An admin who kept the old Saint Nick under the old names but pointed him elsewhere keeps him.
        String keptSanta = new String(santa, java.nio.charset.StandardCharsets.UTF_8).replace("- xmas_quest_0.yml", "- my_xmas_quest.yml");
        assertNotEquals(new String(santa, java.nio.charset.StandardCharsets.UTF_8), keptSanta);
        Files.writeString(npcs.resolve("santa.yml"), keptSanta);
        OutdatedConfigurationArchive.archiveFor(plugin);
        assertEquals(keptSanta, Files.readString(npcs.resolve("santa.yml")));
    }

    private byte[] fixture(String name) throws Exception {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(name)) {
            assertNotNull(input, name);
            return input.readAllBytes();
        }
    }

    @Test void archivedScrapDefaultsStayRetired() throws Exception {
        Path directory = plugin.getDataFolder().toPath().resolve("customitems");
        Files.createDirectories(directory);
        List<String> sizes = List.of("tiny", "small", "medium", "large", "huge");
        for (int index = 0; index < sizes.size(); index++) {
            Files.writeString(directory.resolve("elite_scrap_" + sizes.get(index) + ".yml"),
                    "# customized old scrap\nisEnabled: true\nname: My scrap\nenchantments: ['repair," + (index + 1) + "']\n");
        }
        Path current = directory.resolve("my_item.yml");
        String currentYaml = "isEnabled: true\nmaterial: DIAMOND_SWORD\nname: My weapon\nlore: []\nenchantments: ['elitemobs:hunter,3']\n";
        Files.writeString(current, currentYaml);
        OutdatedConfigurationArchive.archiveFor(plugin);
        for (String size : sizes) assertFalse(Files.exists(directory.resolve("elite_scrap_" + size + ".yml")));
        assertEquals(currentYaml, Files.readString(current));
        MagmaCore.createInstance(plugin);
        new CustomItemsConfig();
        // Repairs cost coins now, so the scrap defaults no longer regenerate.
        for (String size : sizes) {
            assertNull(CustomItemsConfig.getCustomItems().get("elite_scrap_" + size + ".yml"));
            assertFalse(Files.exists(directory.resolve("elite_scrap_" + size + ".yml")));
        }
        Path archive = plugin.getDataFolder().toPath().getParent().resolve("MagmaCore/outdated files");
        try (var files = Files.walk(archive)) {
            var originals = files.filter(Files::isRegularFile).toList();
            assertEquals(5, originals.size());
            for (Path original : originals) assertTrue(Files.readString(original).startsWith("# customized old scrap\n"));
        }
    }

    /** Unedited class-loot chances move to the new defaults; an edited chance and the rest of the file stay. */
    @Test void unEditedClassLootChancesTakeTheNewDefaults() throws Exception {
        Path settings = plugin.getDataFolder().toPath().resolve("ClassLootSettings.yml");
        Files.createDirectories(settings.getParent());
        Files.writeString(settings, "enabled: true\ndropChance:\n  TRASH: 0.05\n  MINIBOSS: 0.25\n  BOSS: 1.0\n"
                + "selection:\n  relevantChance: 0.6\n");
        OutdatedConfigurationArchive.archiveFor(plugin);
        var updated = YamlConfiguration.loadConfiguration(settings.toFile());
        assertEquals(0.5, updated.getDouble("dropChance.BOSS"));
        assertEquals(0.3, updated.getDouble("dropChance.MINIBOSS"));
        assertEquals(0.05, updated.getDouble("dropChance.TRASH"));
        assertEquals(0.6, updated.getDouble("selection.relevantChance"));

        Files.writeString(settings, "dropChance:\n  TRASH: 0.05\n  MINIBOSS: 0.4\n  BOSS: 0.8\n");
        OutdatedConfigurationArchive.archiveFor(plugin);
        var edited = YamlConfiguration.loadConfiguration(settings.toFile());
        assertEquals(0.8, edited.getDouble("dropChance.BOSS"));
        assertEquals(0.4, edited.getDouble("dropChance.MINIBOSS"));
    }
}
