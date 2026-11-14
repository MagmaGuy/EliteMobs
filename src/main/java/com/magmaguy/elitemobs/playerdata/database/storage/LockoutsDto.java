package com.magmaguy.elitemobs.playerdata.database.storage;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.magmaguy.elitemobs.playerdata.database.storage.PlayerDataJson.*;

/**
 * The {@code DungeonBossLockoutsJson} and {@code QuestLockoutsJson} documents:
 * {@code {"v":1,"lockouts":{"boss.yml:10,64,-3":1731600000000}}}. Keys are the boss identifier or quest filename,
 * values the lockout's expiry as Unix time in milliseconds.
 */
public record LockoutsDto(Map<String, Long> lockouts) {

    public String toJson() {
        JsonObject document = newDocument();
        JsonObject map = new JsonObject();
        for (Map.Entry<String, Long> lockout : lockouts.entrySet())
            map.addProperty(lockout.getKey(), lockout.getValue());
        document.add("lockouts", map);
        return write(document);
    }

    public static LockoutsDto fromJson(String text) throws StoredValueException {
        JsonObject document = parseDocument(text);
        try {
            Map<String, Long> lockouts = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> lockout : requiredObject(document, "lockouts").entrySet()) {
                JsonElement value = lockout.getValue();
                if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
                    throw new IllegalArgumentException("lockout " + lockout.getKey() + " has no expiry time");
                lockouts.put(lockout.getKey(), value.getAsLong());
            }
            return new LockoutsDto(lockouts);
        } catch (RuntimeException failure) {
            throw new StoredValueException("has malformed lockouts (" + failure.getMessage() + ")", failure);
        }
    }
}
