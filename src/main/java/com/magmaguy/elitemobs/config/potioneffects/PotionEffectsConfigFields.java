package com.magmaguy.elitemobs.config.potioneffects;

import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;

public class PotionEffectsConfigFields {

    private final String fileName;
    private final boolean isEnabled;
    private final String name;
    private final int onHitDuration;
    private final double value;

    public PotionEffectsConfigFields(String fileName,
                                     boolean isEnabled,
                                     String name,
                                     int onHitDuration,
                                     double value) {
        this.fileName = fileName + ".yml";
        this.isEnabled = isEnabled;
        this.name = name;
        this.onHitDuration = onHitDuration;
        this.value = value;
    }

    public PotionEffectsConfigFields(FileConfiguration fileConfiguration, File file) {
        this.fileName = file.getName();
        this.isEnabled = fileConfiguration.getBoolean("isEnabled");
        this.name = TranslationsConfig.add(fileName, "name", fileConfiguration.getString("name"));
        this.onHitDuration = fileConfiguration.getInt("onHitDuration");
        this.value = fileConfiguration.getDouble("value");
    }

    public void generateConfigDefaults(FileConfiguration fileConfiguration) {
        fileConfiguration.addDefault("isEnabled", isEnabled);
        fileConfiguration.addDefault("name", name);
        fileConfiguration.addDefault("onHitDuration", onHitDuration);
        fileConfiguration.addDefault("value", value);
    }

    public String getFileName() {
        return fileName;
    }

    public boolean isEnabled() {
        return isEnabled;
    }

    public String getName() {
        return name;
    }

    public double getValue() {
        return value;
    }

    public int getOnHitDuration() {
        return onHitDuration;
    }
}
