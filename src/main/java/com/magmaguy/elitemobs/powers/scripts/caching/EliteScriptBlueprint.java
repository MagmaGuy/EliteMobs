package com.magmaguy.elitemobs.powers.scripts.caching;

import com.magmaguy.elitemobs.config.CustomConfigFields;
import com.magmaguy.elitemobs.powers.scripts.loading.ScriptValueNormalizer;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;

import java.util.*;


public class EliteScriptBlueprint {
    @Getter
    private final CustomConfigFields customConfigFields;
    @Getter
    private final ScriptActionsBlueprint scriptActionsBlueprint;
    @Getter
    private final ScriptConditionsBlueprint scriptConditionsBlueprint;
    @Getter
    private final ScriptZoneBlueprint scriptZoneBlueprint;
    @Getter
    private final ScriptEventsBlueprint scriptEventsBlueprint;
    @Getter
    private final ScriptCooldownsBlueprint scriptCooldownsBlueprint;
    private final String filename;
    @Getter
    private final String scriptName;


    public EliteScriptBlueprint(CustomConfigFields customConfigFields,
                                Map<String, Object> configurationValues,
                                String scriptName) {
        this.filename = customConfigFields.getFilename();
        this.scriptName = scriptName;
        this.customConfigFields = customConfigFields;
        this.scriptEventsBlueprint = new ScriptEventsBlueprint(configurationValues, scriptName, filename);
        this.scriptConditionsBlueprint = new ScriptConditionsBlueprint(optionalMap(configurationValues, "Conditions"), scriptName, filename);
        this.scriptZoneBlueprint = new ScriptZoneBlueprint(configurationValues, scriptName, filename);
        this.scriptActionsBlueprint = new ScriptActionsBlueprint(configurationValues, scriptName, filename);
        this.scriptCooldownsBlueprint = new ScriptCooldownsBlueprint(optionalMap(configurationValues, "Cooldowns"), scriptName, filename);
    }

    private static Map<?, ?> optionalMap(Map<String, Object> values, String key) {
        Object value = values.get(key);
        if (value == null) return null;
        if (value instanceof Map<?, ?> map) return map;
        throw new IllegalArgumentException(key + " must contain key/value pairs, not "
                + (value instanceof List<?> ? "a list" : value.getClass().getSimpleName()));
    }

    public static List<EliteScriptBlueprint> parseBossScripts(Map<String, Object> configurationValues,
                                                              CustomConfigFields customConfigFields) {
        if (configurationValues == null || configurationValues.isEmpty()) return Collections.emptyList();
        List<EliteScriptBlueprint> eliteScripts = new ArrayList<>();
        for (Map.Entry<String, Object> entry : configurationValues.entrySet()) {
            if (!(entry.getValue() instanceof Map<?, ?> scriptValues)) {
                Logger.warn("Script " + entry.getKey() + " in " + customConfigFields.getFilename() + " is not a valid map!");
                continue;
            }
            try {
                eliteScripts.add(new EliteScriptBlueprint(customConfigFields,
                        ScriptValueNormalizer.normalizeMap(scriptValues), entry.getKey()));
            } catch (RuntimeException invalid) {
                Logger.warn("Skipped script " + entry.getKey() + " in " + customConfigFields.getFilename()
                        + ": " + invalid.getMessage());
            }
        }
        return eliteScripts;
    }

}

