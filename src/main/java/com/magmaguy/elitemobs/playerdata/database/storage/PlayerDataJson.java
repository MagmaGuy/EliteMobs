package com.magmaguy.elitemobs.playerdata.database.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Shared shape of the JSON player-data documents: a top-level object {@code {"v":1, ...}} with explicit fields and
 * no Java class names. Field helpers reject a missing required field instead of guessing a default.
 */
public final class PlayerDataJson {
    public static final int VERSION = 1;
    private static final Gson GSON = new GsonBuilder()
            .disableHtmlEscaping()
            .serializeSpecialFloatingPointValues()
            .create();

    private PlayerDataJson() {
    }

    static JsonObject newDocument() {
        JsonObject document = new JsonObject();
        document.addProperty("v", VERSION);
        return document;
    }

    static String write(JsonElement element) {
        return GSON.toJson(element);
    }

    /** Parses a document and checks its version. Anything else is unreadable, never an empty value. */
    static JsonObject parseDocument(String json) throws StoredValueException {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json);
        } catch (RuntimeException failure) {
            throw new StoredValueException("is not valid JSON (" + failure.getMessage() + ")", failure);
        }
        if (parsed == null || !parsed.isJsonObject()) throw new StoredValueException("is not a JSON object");
        JsonObject document = parsed.getAsJsonObject();
        JsonElement version = document.get("v");
        if (version == null || !version.isJsonPrimitive() || !version.getAsJsonPrimitive().isNumber())
            throw new StoredValueException("has no format version");
        if (version.getAsInt() != VERSION)
            throw new StoredValueException("has format version " + version + ", which this EliteMobs version does not support");
        return document;
    }

    static JsonElement required(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) throw new IllegalArgumentException("missing field " + key);
        return value;
    }

    static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    static String requiredString(JsonObject object, String key) {
        return required(object, key).getAsString();
    }

    static int requiredInt(JsonObject object, String key) {
        return required(object, key).getAsInt();
    }

    static long requiredLong(JsonObject object, String key) {
        return required(object, key).getAsLong();
    }

    static double requiredDouble(JsonObject object, String key) {
        return required(object, key).getAsDouble();
    }

    static boolean requiredBoolean(JsonObject object, String key) {
        JsonElement value = required(object, key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())
            throw new IllegalArgumentException("field " + key + " is not true or false");
        return value.getAsBoolean();
    }

    static Integer optionalInt(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsInt();
    }

    static Boolean optionalBoolean(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : requiredBoolean(object, key);
    }

    static JsonObject requiredObject(JsonObject object, String key) {
        JsonElement value = required(object, key);
        if (!value.isJsonObject()) throw new IllegalArgumentException("field " + key + " is not an object");
        return value.getAsJsonObject();
    }

    static JsonObject optionalObject(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) return null;
        if (!value.isJsonObject()) throw new IllegalArgumentException("field " + key + " is not an object");
        return value.getAsJsonObject();
    }

    static JsonArray requiredArray(JsonObject object, String key) {
        JsonElement value = required(object, key);
        if (!value.isJsonArray()) throw new IllegalArgumentException("field " + key + " is not a list");
        return value.getAsJsonArray();
    }

    static JsonArray optionalArray(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) return null;
        if (!value.isJsonArray()) throw new IllegalArgumentException("field " + key + " is not a list");
        return value.getAsJsonArray();
    }

    static UUID uuid(JsonObject object, String key) {
        String value = string(object, key);
        return value == null ? null : UUID.fromString(value);
    }

    static List<String> stringList(JsonArray array) {
        if (array == null) return null;
        List<String> values = new ArrayList<>(array.size());
        for (JsonElement element : array) values.add(element == null || element.isJsonNull() ? null : element.getAsString());
        return values;
    }

    static JsonArray stringArray(List<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) array.add(value);
        return array;
    }

    static void putString(JsonObject object, String key, String value) {
        if (value != null) object.addProperty(key, value);
    }

    static void putUuid(JsonObject object, String key, UUID value) {
        if (value != null) object.addProperty(key, value.toString());
    }
}
