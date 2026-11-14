package com.magmaguy.elitemobs.playerdata.database.storage;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.magmaguy.elitemobs.quests.Quest;

import java.util.ArrayList;
import java.util.List;

import static com.magmaguy.elitemobs.playerdata.database.storage.PlayerDataJson.*;

/**
 * The {@code QuestStatusJson} document {@code {"v":1,"quests":[...]}}. A quest record that cannot be rebuilt, for
 * example because its quest file was removed, stays in the document unchanged and is written back with the player's
 * other quests, so it returns when its content does.
 */
public final class QuestStatusCodec {
    private QuestStatusCodec() {
    }

    /**
     * @param quests     the quests rebuilt for play, in stored order
     * @param unresolved stored records that were not rebuilt, kept verbatim
     * @param skipped    one line per unresolved record saying why
     */
    public record Decoded(ArrayList<Quest> quests, List<JsonElement> unresolved, List<String> skipped) {
    }

    public static Decoded decode(String json) throws StoredValueException {
        JsonObject document = parseDocument(json);
        JsonArray records;
        try {
            records = requiredArray(document, "quests");
        } catch (RuntimeException failure) {
            throw new StoredValueException("has a malformed quest list (" + failure.getMessage() + ")", failure);
        }
        ArrayList<Quest> quests = new ArrayList<>();
        List<JsonElement> unresolved = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (JsonElement record : records) {
            try {
                quests.add(QuestMapper.toRuntime(QuestDto.fromJson(record)));
            } catch (MissingContentException | RuntimeException failure) {
                unresolved.add(record);
                skipped.add(describe(record) + ": " + failure.getMessage());
            }
        }
        return new Decoded(quests, unresolved, skipped);
    }

    /** Fails rather than writing a partial list when a quest cannot be represented. */
    public static String encode(List<Quest> quests, List<JsonElement> unresolved) {
        JsonObject document = newDocument();
        JsonArray records = new JsonArray();
        if (quests != null)
            for (Quest quest : quests) {
                if (quest == null) throw new IllegalArgumentException("null quest in the player's quest list");
                records.add(QuestMapper.toDto(quest).toJson());
            }
        if (unresolved != null) for (JsonElement record : unresolved) records.add(record);
        document.add("quests", records);
        return write(document);
    }

    /** Converts a legacy {@code List<Quest>}; a quest that cannot be represented fails the whole value. */
    public static String fromLegacy(Object legacy) throws StoredValueException {
        if (legacy == null) return encode(List.of(), List.of());
        if (!(legacy instanceof List<?> list))
            throw new StoredValueException("holds a " + legacy.getClass().getName() + " instead of a quest list");
        JsonObject document = newDocument();
        JsonArray records = new JsonArray();
        for (Object element : list) {
            if (element == null) {
                records.add(JsonNull.INSTANCE);
                continue;
            }
            if (!(element instanceof Quest quest))
                throw new StoredValueException("holds a " + element.getClass().getName() + " in its quest list");
            try {
                records.add(QuestMapper.toDto(quest).toJson());
            } catch (RuntimeException failure) {
                throw new StoredValueException("holds a quest that cannot be converted (" + failure.getMessage() + ")", failure);
            }
        }
        document.add("quests", records);
        return write(document);
    }

    private static String describe(JsonElement record) {
        if (record == null || !record.isJsonObject()) return "unreadable quest record";
        JsonObject json = record.getAsJsonObject();
        String config = string(json, "config");
        String id = string(json, "id");
        return "quest " + (config != null ? config : string(json, "type")) + (id == null ? "" : " (" + id + ")");
    }
}
