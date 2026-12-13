package com.magmaguy.elitemobs.playerdata.database.storage;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.magmaguy.elitemobs.playerdata.database.storage.PlayerDataJson.*;

/**
 * One saved quest, element of the {@code QuestStatusJson} document {@code {"v":1,"quests":[...]}}.
 * Objectives are stored by value so progress survives quest file edits, as it did before. The reward is stored by
 * reference: a custom quest's reward is rebuilt from its quest file, a dynamic quest keeps its rolled currency.
 */
public record QuestDto(String type, UUID id, UUID player, String name, String giver, String taker, int level,
                       boolean accepted, String config, ObjectivesDto objectives, RewardDto reward) {
    public static final String CUSTOM = "custom";
    public static final String DYNAMIC = "dynamic";

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("type", type);
        putUuid(json, "id", id);
        putUuid(json, "player", player);
        putString(json, "name", name);
        putString(json, "giver", giver);
        putString(json, "taker", taker);
        json.addProperty("level", level);
        json.addProperty("accepted", accepted);
        putString(json, "config", config);
        json.add("objectives", objectives.toJson());
        if (reward != null) json.add("reward", reward.toJson());
        return json;
    }

    public static QuestDto fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException("quest record is not an object");
        JsonObject json = element.getAsJsonObject();
        String type = requiredString(json, "type");
        if (!CUSTOM.equals(type) && !DYNAMIC.equals(type)) throw new IllegalArgumentException("unknown quest type " + type);
        String config = string(json, "config");
        if (CUSTOM.equals(type) && config == null) throw new IllegalArgumentException("custom quest without a quest file");
        JsonObject reward = optionalObject(json, "reward");
        return new QuestDto(type, uuid(json, "id"), uuid(json, "player"), string(json, "name"),
                string(json, "giver"), string(json, "taker"), requiredInt(json, "level"),
                requiredBoolean(json, "accepted"), config,
                ObjectivesDto.fromJson(requiredObject(json, "objectives")),
                reward == null ? null : RewardDto.fromJson(reward));
    }

    /** The quest's objectives with their progress, in quest order. A null entry is kept as stored. */
    public record ObjectivesDto(UUID id, boolean over, boolean forceOver, boolean turnedIn, List<ObjectiveDto> list) {
        JsonObject toJson() {
            JsonObject json = new JsonObject();
            putUuid(json, "id", id);
            json.addProperty("over", over);
            json.addProperty("forceOver", forceOver);
            json.addProperty("turnedIn", turnedIn);
            if (list != null) {
                JsonArray array = new JsonArray();
                for (ObjectiveDto objective : list) array.add(objective == null ? JsonNull.INSTANCE : objective.toJson());
                json.add("list", array);
            }
            return json;
        }

        static ObjectivesDto fromJson(JsonObject json) {
            JsonArray array = optionalArray(json, "list");
            List<ObjectiveDto> list = null;
            if (array != null) {
                list = new ArrayList<>(array.size());
                for (JsonElement element : array)
                    list.add(element == null || element.isJsonNull() ? null : ObjectiveDto.fromJson(element));
            }
            return new ObjectivesDto(uuid(json, "id"), requiredBoolean(json, "over"),
                    requiredBoolean(json, "forceOver"), requiredBoolean(json, "turnedIn"), list);
        }
    }

    /**
     * One objective. {@code type} is custom_kill, dynamic_kill, fetch, dialog, arena or class_unlock; only the
     * fields of that type are set.
     */
    public record ObjectiveDto(String type, int current, int target, boolean completed, String name,
                               String boss, String entity, Integer minLevel, String item, Boolean readyToPickUp,
                               String npc, String location, List<String> dialog, String arena, String classId) {
        public static final String CUSTOM_KILL = "custom_kill";
        public static final String DYNAMIC_KILL = "dynamic_kill";
        public static final String FETCH = "fetch";
        public static final String DIALOG = "dialog";
        public static final String ARENA = "arena";
        public static final String CLASS_UNLOCK = "class_unlock";

        JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("type", type);
            json.addProperty("current", current);
            json.addProperty("target", target);
            json.addProperty("completed", completed);
            putString(json, "name", name);
            putString(json, "boss", boss);
            putString(json, "entity", entity);
            if (minLevel != null) json.addProperty("minLevel", minLevel);
            putString(json, "item", item);
            if (readyToPickUp != null) json.addProperty("readyToPickUp", readyToPickUp);
            putString(json, "npc", npc);
            putString(json, "location", location);
            if (dialog != null) json.add("dialog", stringArray(dialog));
            putString(json, "arena", arena);
            putString(json, "classId", classId);
            return json;
        }

        static ObjectiveDto fromJson(JsonElement element) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("objective is not an object");
            JsonObject json = element.getAsJsonObject();
            String type = requiredString(json, "type");
            ObjectiveDto objective = new ObjectiveDto(type, requiredInt(json, "current"), requiredInt(json, "target"),
                    requiredBoolean(json, "completed"), string(json, "name"), string(json, "boss"),
                    string(json, "entity"), optionalInt(json, "minLevel"), string(json, "item"),
                    optionalBoolean(json, "readyToPickUp"), string(json, "npc"), string(json, "location"),
                    stringList(optionalArray(json, "dialog")), string(json, "arena"), string(json, "classId"));
            switch (type) {
                case CUSTOM_KILL -> require(objective.boss, "boss");
                case DYNAMIC_KILL -> {
                    require(objective.entity, "entity");
                    require(objective.minLevel, "minLevel");
                }
                case FETCH -> require(objective.readyToPickUp, "readyToPickUp");
                case DIALOG, ARENA, CLASS_UNLOCK -> {
                }
                default -> throw new IllegalArgumentException("unknown objective type " + type);
            }
            return objective;
        }

        private static void require(Object value, String field) {
            if (value == null) throw new IllegalArgumentException("objective without " + field);
        }
    }

    /**
     * The quest reward by reference. {@code source} "config": rebuilt from quest file {@code config}.
     * {@code source} "stored": rebuilt from {@code entries}, the amounts rolled when the quest was offered.
     */
    public record PendingOffer(String definition, int level, String difficulty, Integer picks, List<String> items) {
        JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("definition", definition);
            json.addProperty("level", level);
            json.addProperty("difficulty", difficulty);
            if (picks != null) json.addProperty("picks", picks);
            json.add("items", stringArray(items));
            return json;
        }

        static PendingOffer fromJson(JsonObject json) {
            if (json == null) return null;
            return new PendingOffer(requiredString(json, "definition"), requiredInt(json, "level"),
                    requiredString(json, "difficulty"), optionalInt(json, "picks"), stringList(requiredArray(json, "items")));
        }
    }

    public record RewardDto(String source, int level, UUID player, boolean procedural, String config,
                            List<LootEntryDto> entries, PendingOffer pending) {
        public RewardDto(String source, int level, UUID player, boolean procedural, String config, List<LootEntryDto> entries) {
            this(source, level, player, procedural, config, entries, null);
        }
        public static final String FROM_CONFIG = "config";
        public static final String STORED = "stored";

        JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("source", source);
            json.addProperty("level", level);
            putUuid(json, "player", player);
            json.addProperty("procedural", procedural);
            putString(json, "config", config);
            if (pending != null) json.add("pending", pending.toJson());
            if (entries != null) {
                JsonArray array = new JsonArray();
                for (LootEntryDto entry : entries) array.add(entry.toJson());
                json.add("entries", array);
            }
            return json;
        }

        static RewardDto fromJson(JsonObject json) {
            String source = requiredString(json, "source");
            String config = string(json, "config");
            JsonArray array = optionalArray(json, "entries");
            List<LootEntryDto> entries = null;
            if (array != null) {
                entries = new ArrayList<>(array.size());
                for (JsonElement element : array) entries.add(LootEntryDto.fromJson(element));
            }
            if (FROM_CONFIG.equals(source)) {
                if (config == null) throw new IllegalArgumentException("config reward without a quest file");
            } else if (!STORED.equals(source)) throw new IllegalArgumentException("unknown reward source " + source);
            return new RewardDto(source, requiredInt(json, "level"), uuid(json, "player"),
                    requiredBoolean(json, "procedural"), config, entries, PendingOffer.fromJson(optionalObject(json, "pending")));
        }
    }

    /**
     * One stored reward entry. {@code kind} "currency" pays {@code currency} coins; {@code kind} "item" gives the
     * item in {@code item}, Bukkit's own YAML item serialization.
     */
    public record LootEntryDto(String kind, double chance, int amount, String permission, int wave, int itemLevel,
                               Integer currency, String item) {
        public static final String CURRENCY = "currency";
        public static final String ITEM = "item";

        JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("kind", kind);
            json.addProperty("chance", chance);
            json.addProperty("amount", amount);
            putString(json, "permission", permission);
            json.addProperty("wave", wave);
            json.addProperty("itemLevel", itemLevel);
            if (currency != null) json.addProperty("currency", currency);
            putString(json, "item", item);
            return json;
        }

        static LootEntryDto fromJson(JsonElement element) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("reward entry is not an object");
            JsonObject json = element.getAsJsonObject();
            String kind = requiredString(json, "kind");
            Integer currency = optionalInt(json, "currency");
            if (CURRENCY.equals(kind)) {
                if (currency == null) throw new IllegalArgumentException("currency entry without an amount");
            } else if (!ITEM.equals(kind)) throw new IllegalArgumentException("unknown reward entry " + kind);
            return new LootEntryDto(kind, requiredDouble(json, "chance"), requiredInt(json, "amount"),
                    string(json, "permission"), requiredInt(json, "wave"), requiredInt(json, "itemLevel"),
                    currency, string(json, "item"));
        }
    }
}
