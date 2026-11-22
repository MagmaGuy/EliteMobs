package com.magmaguy.elitemobs.config.custombosses;

import com.magmaguy.elitemobs.config.EliteMobsConfigInheritance;
import com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.RegionalBossEntity;
import com.magmaguy.magmacore.config.CustomConfig;

import java.util.HashMap;
import java.util.List;
import java.io.File;

public class CustomBossesConfig extends CustomConfig {

    private static HashMap<String, CustomBossesConfigFields> customBosses = new HashMap<>();
    private static CustomBossesConfig instance;
    private static java.util.Map<String, java.util.Set<String>> itemSources = java.util.Map.of();
    private static java.util.Map<String, java.util.Set<String>> phaseOwners = java.util.Map.of();

    public static java.util.Set<String> bossesDropping(String itemFilename) {
        return itemSources.getOrDefault(itemFilename, java.util.Set.of());
    }

    /**
     * The phase 1 boss files that list {@code bossFilename} as a later phase. A later phase file has no spawn points
     * and no loaded copies under its own name, so whatever it drops is found through the boss that owns it.
     */
    public static java.util.Set<String> phaseOwners(String bossFilename) {
        return phaseOwners.getOrDefault(bossFilename, java.util.Set.of());
    }

    private static void rebuildItemSources() {
        var index = new java.util.HashMap<String, java.util.Set<String>>();
        var owners = new java.util.HashMap<String, java.util.Set<String>>();
        for (var boss : customBosses.values()) {
            if (boss.getPhases() != null)
                for (String phase : boss.getPhases()) {
                    // Entries read "filename:healthFraction"; an entry PhaseBossEntity would reject owns nothing.
                    String phaseFilename = phase.split(":", -1)[0].trim();
                    if (!phaseFilename.isEmpty() && !phaseFilename.equals(boss.getFilename()))
                        owners.computeIfAbsent(phaseFilename, ignored -> new java.util.HashSet<>()).add(boss.getFilename());
                }
            if (boss.getCustomLootTable() == null) continue;
            for (var entry : boss.getCustomLootTable().getEntries())
                if (entry instanceof com.magmaguy.elitemobs.items.customloottable.EliteCustomLootEntry item)
                    index.computeIfAbsent(item.getFilename(), ignored -> new java.util.HashSet<>()).add(boss.getFilename());
        }
        index.replaceAll((item, sources) -> java.util.Set.copyOf(sources));
        itemSources = java.util.Map.copyOf(index);
        owners.replaceAll((phase, bosses) -> java.util.Set.copyOf(bosses));
        phaseOwners = java.util.Map.copyOf(owners);
    }


    public CustomBossesConfig() {
        super("custombosses", "com.magmaguy.elitemobs.config.custombosses.premade",
                CustomBossesConfigFields.class, EliteMobsConfigInheritance.POLICY);
        instance = this;
        customBosses = new HashMap<>();
        for (String key : super.getCustomConfigFieldsHashMap().keySet())
            if (super.getCustomConfigFieldsHashMap().get(key).isEnabled()) {
                CustomBossesConfigFields customBossesConfigFields = (CustomBossesConfigFields) super.getCustomConfigFieldsHashMap().get(key);
                customBosses.put(key, customBossesConfigFields);
            }
        rebuildItemSources();
    }

    public static void initializeBosses() {
        for (CustomBossesConfigFields customBossesConfigFields : customBosses.values()) {
            if (customBossesConfigFields.isRegionalBoss()) {
                //Instanced regional bosses don't actually get initialized alongside normal Regional Bosses
                if (customBossesConfigFields.isInstanced()) {
                    //Initialize the regional bosses in the world
                    List<String> locations = customBossesConfigFields.processStringList("spawnLocations", customBossesConfigFields.getSpawnLocations(), customBossesConfigFields.getSpawnLocations(), false);
                    for (String string : locations)
                        InstancedBossEntity.add(string, customBossesConfigFields);
                    continue;
                }

                CustomBossesConfigFields.getRegionalElites().put(customBossesConfigFields.getFilename(), customBossesConfigFields);
                //Reinforcement elites are only temporary and situational, don't initialize them
                if (!customBossesConfigFields.isReinforcement()) {
                    //Initialize the regional bosses in the world
                    List<String> locations = customBossesConfigFields.processStringList("spawnLocations", customBossesConfigFields.getSpawnLocations(), customBossesConfigFields.getSpawnLocations(), false);
                    for (String string : locations) {
                        try {
                            RegionalBossEntity.initializeSpawn(customBossesConfigFields, string);
                        } catch (IllegalArgumentException failure) {
                            com.magmaguy.magmacore.util.Logger.warn("Rejected regional boss "
                                    + customBossesConfigFields.getFilename() + " at " + string + ": " + failure.getMessage());
                        }
                    }
                }
            }
        }
    }

    public static HashMap<String, ? extends CustomBossesConfigFields> getCustomBosses() {
        return customBosses;
    }

    public static CustomBossesConfigFields getCustomBoss(String fileName) {
        return customBosses.get(fileName);
    }

    public static CustomBossesConfigFields registerRuntimeFile(File file) {
        if (instance == null) throw new IllegalStateException("Custom boss configuration is not initialized");
        for (var loaded : instance.getCustomConfigFieldsHashMap().values()) {
            if (loaded.getFilename().equalsIgnoreCase(file.getName()) && !sameFile(loaded.getFile(), file))
                throw new IllegalArgumentException("Another configuration already owns filename " + file.getName());
        }
        CustomBossesConfigFields fields = (CustomBossesConfigFields) instance.registerFile(file);
        if (fields != null && fields.isEnabled()) customBosses.put(fields.getFilename(), fields);
        rebuildItemSources();
        return fields;
    }

    public static void unregisterRuntimeFile(File file) {
        if (instance == null) return;
        instance.getCustomConfigFieldsHashMap().entrySet().removeIf(entry -> sameFile(entry.getValue().getFile(), file));
        customBosses.entrySet().removeIf(entry -> sameFile(entry.getValue().getFile(), file));
        rebuildItemSources();
    }

    private static boolean sameFile(File left, File right) {
        return left != null && left.toPath().toAbsolutePath().normalize()
                .equals(right.toPath().toAbsolutePath().normalize());
    }

}
