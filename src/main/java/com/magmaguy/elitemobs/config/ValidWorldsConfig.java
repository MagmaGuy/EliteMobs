package com.magmaguy.elitemobs.config;

import com.magmaguy.magmacore.config.ConfigurationFile;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ValidWorldsConfig extends ConfigurationFile {
    private static final String VALID_WORLDS_KEY = "validWorlds";
    // World names can contain dots, Bukkit's default separator. No folder name can contain this one.
    private static final char PATH_SEPARATOR = '\0';
    @Getter
    private static final List<String> validWorlds = new ArrayList<>();
    @Getter
    private static ValidWorldsConfig instance;
    @Getter
    private static boolean disableEliteItemPowersInInvalidWorlds;
    // Worlds set to false; a world not recorded yet counts as valid, as it does for spawning.
    private static volatile Set<String> invalidWorlds = Set.of();

    public ValidWorldsConfig() {
        super("ValidWorlds.yml");
        instance = this;
    }

    public static void addWorld(String worldName) {
        if (instance.fileConfiguration.contains(validWorldsPath(worldName))) return;

        instance.fileConfiguration.set(validWorldsPath(worldName), true);
        ConfigurationEngine.fileSaverOnlyDefaults(instance.fileConfiguration, instance.file);
        validWorlds.add(worldName);
    }

    /** Whether the file has this world set to true. */
    public static boolean isValidWorld(World world) {
        return instance.fileConfiguration.getBoolean(validWorldsPath(world.getName()));
    }

    private static String validWorldsPath(String worldName) {
        return VALID_WORLDS_KEY + PATH_SEPARATOR + worldName;
    }

    /** The shared loader splits keys at dots: it reads "world_1.21" as "21" inside a section "world_1". */
    private static FileConfiguration loadWithWholeNames(File file) {
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.options().pathSeparator(PATH_SEPARATOR);
        try {
            configuration.load(file);
        } catch (IOException | InvalidConfigurationException failure) {
            throw new IllegalStateException("Could not read " + file, failure);
        }
        return configuration;
    }

    /** Earlier versions saved "world_1.21" as "21" inside "world_1". Keeps those settings. */
    private static void joinNestedNames(ConfigurationSection validWorldsSection) {
        for (String key : new ArrayList<>(validWorldsSection.getKeys(false))) {
            if (!(validWorldsSection.get(key) instanceof ConfigurationSection nested)) continue;
            validWorldsSection.set(key, null);
            joinNestedNames(validWorldsSection, key, nested);
        }
    }

    private static void joinNestedNames(ConfigurationSection validWorldsSection, String prefix, ConfigurationSection nested) {
        for (String key : nested.getKeys(false)) {
            String worldName = prefix + "." + key;
            if (nested.get(key) instanceof ConfigurationSection deeper)
                joinNestedNames(validWorldsSection, worldName, deeper);
            else if (!validWorldsSection.contains(worldName))
                validWorldsSection.set(worldName, nested.get(key));
        }
    }

    /** Whether EliteMobs gear powers are off for this player: the option is on and their world is set to false. */
    public static boolean itemPowersDormant(Player player) {
        return disableEliteItemPowersInInvalidWorlds && invalidWorlds.contains(player.getWorld().getName());
    }

    @Override
    public void initializeValues() {
        fileConfiguration = loadWithWholeNames(file);
        disableEliteItemPowersInInvalidWorlds = ConfigurationEngine.setBoolean(
                List.of("When true, EliteMobs gear goes dormant in the worlds set to false below: its potion effects",
                        "stop, and its enchantment powers, item sets and staff or wand enchantments do not trigger.",
                        "Everything comes back in a world set to true. The gear's own damage and armor values still",
                        "apply, like any item's."),
                fileConfiguration, "disableEliteItemPowersInInvalidWorlds", false);

        // Names go in as values: Bukkit keeps defaults in a configuration of their own, which splits them at dots.
        fileConfiguration.addDefault(VALID_WORLDS_KEY, new HashMap<String, Boolean>());
        ConfigurationSection savedWorlds = fileConfiguration.getConfigurationSection(VALID_WORLDS_KEY);
        if (savedWorlds != null) joinNestedNames(savedWorlds);
        for (World world : Bukkit.getWorlds())
            if (!fileConfiguration.contains(validWorldsPath(world.getName())))
                fileConfiguration.set(validWorldsPath(world.getName()), true);
        ConfigurationEngine.setComments(fileConfiguration, VALID_WORLDS_KEY,
                List.of("Whether elites will spawn in each world."));

        fileConfiguration.options().copyDefaults(true);
        ConfigurationSection validWorldsSection = fileConfiguration.getConfigurationSection(VALID_WORLDS_KEY);

        validWorlds.clear();
        invalidWorlds = Set.of();
        if (validWorldsSection == null) return;
        Set<String> invalid = new HashSet<>();
        for (String key : validWorldsSection.getKeys(false))
            if (validWorldsSection.getBoolean(key))
                validWorlds.add(key);
            else invalid.add(key);
        invalidWorlds = Set.copyOf(invalid);
    }
}
