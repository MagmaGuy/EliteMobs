package com.magmaguy.elitemobs.config.npcs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.magmaguy.elitemobs.npcs.NPCInteractions;
import org.bukkit.entity.Villager;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/** Shared presentation and entry point for root-class instructors. */
public abstract class ClassTrainerConfig extends NPCsConfigFields {
    private static final JsonObject SKINS = readSkins();
    private final String defaultDisguise;
    private final String defaultSkin;
    private final String legacySkin;

    protected ClassTrainerConfig(String root, String name, String className, String location,
                                 String greeting, String farewell) {
        this(root, name, className, location, greeting, farewell, root);
    }

    protected ClassTrainerConfig(String root, String name, String className, String location,
                                 String greeting, String farewell, String skin) {
        super("class_trainer_" + root, true, "&6" + name, "&e<" + className + " Instructor>",
                Villager.Profession.NITWIT, "em_adventurers_guild," + location,
                List.of(greeting), List.of("Inspect your training\\nand specializations."),
                List.of(farewell), true, 3, NPCInteractions.NPCInteractionType.CLASS_TRAINER);
        setClassRoot(root);
        defaultDisguise = "custom:ag_class_" + root;
        defaultSkin = disguise(skin);
        legacySkin = "player " + skin + " setskin " + profile(skin);
        setDisguise(defaultDisguise);
        setCustomDisguiseData(defaultSkin);
    }

    public static String disguise(String root) {
        // LibsDisguises recognizes a JSON skin only when id comes first, followed by name.
        // Keep the original texture value and signature intact.
        JsonObject source = profile(root);
        JsonObject ordered = new JsonObject();
        ordered.add("id", source.get("id"));
        ordered.add("name", source.get("name"));
        ordered.add("properties", source.get("properties"));
        return "player " + root + " setskin " + ordered;
    }

    private static JsonObject profile(String skin) {
        return SKINS.getAsJsonObject(skin).getAsJsonObject("profile");
    }

    @Override
    protected void migrateLegacyDefaults() {
        if (defaultDisguise.equals(fileConfiguration.getString("disguise", defaultDisguise)))
            migrateStringIfExact("customDisguiseData", legacySkin, defaultSkin);
    }

    /** A server may customize either the NPC configuration or the separate LibsDisguises alias. */
    public String legacySkinToReplace() {
        if (!defaultDisguise.equals(getDisguise()) || !defaultSkin.equals(getCustomDisguiseData())
                || legacySkin.equals(defaultSkin)) return null;
        return legacySkin;
    }

    private static JsonObject readSkins() {
        try (var stream = Objects.requireNonNull(ClassTrainerConfig.class.getResourceAsStream(
                "/class_trainers/skins.json"), "Missing trainer skins");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (Exception failure) {
            throw new IllegalStateException("Cannot load bundled class trainer skins", failure);
        }
    }
}
