package com.magmaguy.elitemobs.playerdata.database.storage;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import static com.magmaguy.elitemobs.playerdata.database.storage.PlayerDataJson.*;

/**
 * The {@code PlayerQuestCooldownsJson} document: {@code {"v":1,"cooldowns":[{"permission":"...","permanent":false,
 * "expiresAt":1731600000000}]}}. {@code expiresAt} is the Unix time in milliseconds, 0 for a permanent cooldown.
 */
public record CooldownsDto(List<CooldownDto> cooldowns) {

    public record CooldownDto(String permission, boolean permanent, long expiresAt) {
    }

    public String toJson() {
        JsonObject document = newDocument();
        JsonArray array = new JsonArray();
        for (CooldownDto cooldown : cooldowns) {
            JsonObject json = new JsonObject();
            putString(json, "permission", cooldown.permission());
            json.addProperty("permanent", cooldown.permanent());
            json.addProperty("expiresAt", cooldown.expiresAt());
            array.add(json);
        }
        document.add("cooldowns", array);
        return write(document);
    }

    public static CooldownsDto fromJson(String text) throws StoredValueException {
        JsonObject document = parseDocument(text);
        try {
            List<CooldownDto> cooldowns = new ArrayList<>();
            for (JsonElement element : requiredArray(document, "cooldowns")) {
                if (!element.isJsonObject()) throw new IllegalArgumentException("cooldown is not an object");
                JsonObject json = element.getAsJsonObject();
                cooldowns.add(new CooldownDto(string(json, "permission"), requiredBoolean(json, "permanent"),
                        requiredLong(json, "expiresAt")));
            }
            return new CooldownsDto(cooldowns);
        } catch (RuntimeException failure) {
            throw new StoredValueException("has malformed cooldowns (" + failure.getMessage() + ")", failure);
        }
    }
}
