package com.magmaguy.elitemobs.playerdata.database.storage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.util.Base64;
import java.util.Set;

/**
 * Reads the Base64 Java-serialized values EliteMobs 10.9.14 and earlier stored, only to migrate them to JSON.
 * The stream accepts exactly the classes those values are made of and rejects everything else.
 */
public final class LegacyObjectReader {
    /** Every class that can appear in a stored quest list, cooldown list or lockout map. */
    public static final Set<String> ALLOWED_CLASSES = Set.of(
            // Quests and objectives
            "com.magmaguy.elitemobs.quests.Quest",
            "com.magmaguy.elitemobs.quests.CustomQuest",
            "com.magmaguy.elitemobs.quests.DynamicQuest",
            "com.magmaguy.elitemobs.quests.objectives.QuestObjectives",
            "com.magmaguy.elitemobs.quests.objectives.Objective",
            "com.magmaguy.elitemobs.quests.objectives.KillObjective",
            "com.magmaguy.elitemobs.quests.objectives.CustomKillObjective",
            "com.magmaguy.elitemobs.quests.objectives.DynamicKillObjective",
            "com.magmaguy.elitemobs.quests.objectives.CustomFetchObjective",
            "com.magmaguy.elitemobs.quests.objectives.DialogObjective",
            "com.magmaguy.elitemobs.quests.objectives.ArenaObjective",
            "com.magmaguy.elitemobs.quests.objectives.ClassUnlockObjective",
            // Rewards and their loot tables
            "com.magmaguy.elitemobs.quests.rewards.QuestReward",
            "com.magmaguy.elitemobs.items.customloottable.CustomLootTable",
            "com.magmaguy.elitemobs.items.customloottable.CustomLootEntry",
            "com.magmaguy.elitemobs.items.customloottable.CurrencyCustomLootEntry",
            "com.magmaguy.elitemobs.items.customloottable.EliteCustomLootEntry",
            "com.magmaguy.elitemobs.items.customloottable.VanillaCustomLootEntry",
            "com.magmaguy.elitemobs.items.customloottable.CommandLootTable",
            "com.magmaguy.elitemobs.items.customloottable.ItemStackCustomLootEntry",
            // Cooldowns and lockouts
            "com.magmaguy.elitemobs.quests.playercooldowns.PlayerQuestCooldowns",
            "com.magmaguy.elitemobs.quests.playercooldowns.QuestCooldown",
            "com.magmaguy.elitemobs.quests.QuestLockout",
            "com.magmaguy.elitemobs.dungeons.DungeonBossLockout",
            // Bukkit enums held by objectives and loot entries
            "org.bukkit.entity.EntityType",
            "org.bukkit.Material",
            // JDK values and the collections those fields were filled with
            "java.lang.String",
            "java.lang.Enum",
            "java.lang.Number",
            "java.lang.Integer",
            "java.lang.Long",
            "java.lang.Double",
            "java.lang.Boolean",
            "java.util.UUID",
            "java.util.ArrayList",
            "java.util.LinkedList",
            "java.util.Arrays$ArrayList",
            "java.util.CollSer",
            // What CollSer resolves to: List.of and Map.of values; the stream checks the resolved class too
            "java.util.ImmutableCollections$List12",
            "java.util.ImmutableCollections$ListN",
            "java.util.ImmutableCollections$Map1",
            "java.util.ImmutableCollections$MapN",
            "java.util.Collections$EmptyList",
            "java.util.Collections$SingletonList",
            "java.util.Collections$UnmodifiableCollection",
            "java.util.Collections$UnmodifiableList",
            "java.util.Collections$UnmodifiableRandomAccessList",
            "java.util.HashMap",
            "java.util.LinkedHashMap",
            "java.util.Collections$EmptyMap",
            "java.util.Collections$UnmodifiableMap");
    /**
     * Arrays the allowed collections check while reading themselves: ArrayList and the immutable lists size an
     * {@code Object[]}, HashMap a {@code Map.Entry[]}. Their elements are still checked one by one.
     */
    public static final Set<String> ALLOWED_ARRAYS = Set.of(
            "[Ljava.lang.Object;",
            "[Ljava.util.Map$Entry;");
    private static final long MAX_DEPTH = 64;
    private static final long MAX_REFERENCES = 1_000_000;
    private static final long MAX_ARRAY_LENGTH = 1_000_000;

    private LegacyObjectReader() {
    }

    public static Object read(String base64) throws StoredValueException {
        byte[] data;
        try {
            data = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException failure) {
            throw new StoredValueException("is not valid Base64 (" + failure.getMessage() + ")", failure);
        }
        AllowListFilter filter = new AllowListFilter();
        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(data))) {
            input.setObjectInputFilter(filter);
            return input.readObject();
        } catch (IOException | ClassNotFoundException | RuntimeException | LinkageError failure) {
            if (filter.rejected != null)
                throw new StoredValueException("holds class " + filter.rejected + ", which is not allowed", failure);
            throw new StoredValueException("is not readable (" + failure + ")", failure);
        }
    }

    private static final class AllowListFilter implements ObjectInputFilter {
        private String rejected;

        @Override
        public Status checkInput(FilterInfo info) {
            if (info.depth() > MAX_DEPTH || info.references() > MAX_REFERENCES || info.arrayLength() > MAX_ARRAY_LENGTH)
                return Status.REJECTED;
            Class<?> type = info.serialClass();
            if (type == null) return Status.UNDECIDED;
            if (ALLOWED_ARRAYS.contains(type.getName())) return Status.ALLOWED;
            Class<?> component = type;
            while (component.isArray()) component = component.getComponentType();
            if (component.isPrimitive() || ALLOWED_CLASSES.contains(component.getName())) return Status.ALLOWED;
            if (rejected == null) rejected = type.getName();
            return Status.REJECTED;
        }
    }
}
