package com.magmaguy.elitemobs.playerdata.database.storage;

import com.magmaguy.elitemobs.dungeons.DungeonBossLockout;
import com.magmaguy.elitemobs.quests.QuestLockout;

import java.util.LinkedHashMap;
import java.util.Map;

/** Maps {@link DungeonBossLockout} and {@link QuestLockout} to the {@link LockoutsDto} document and back. */
public final class LockoutCodec {
    private LockoutCodec() {
    }

    public static String encode(Map<String, Long> lockouts) {
        return new LockoutsDto(lockouts == null ? Map.of() : new LinkedHashMap<>(lockouts)).toJson();
    }

    public static DungeonBossLockout decodeDungeonBossLockout(String json) throws StoredValueException {
        DungeonBossLockout lockout = new DungeonBossLockout();
        lockout.getLockouts().putAll(LockoutsDto.fromJson(json).lockouts());
        return lockout;
    }

    public static QuestLockout decodeQuestLockout(String json) throws StoredValueException {
        QuestLockout lockout = new QuestLockout();
        lockout.getLockouts().putAll(LockoutsDto.fromJson(json).lockouts());
        return lockout;
    }

    public static String fromLegacyDungeonBossLockout(Object legacy) throws StoredValueException {
        if (legacy == null) return encode(null);
        if (!(legacy instanceof DungeonBossLockout lockout))
            throw new StoredValueException("holds a " + legacy.getClass().getName() + " instead of dungeon boss lockouts");
        return encode(lockout.getLockouts());
    }

    public static String fromLegacyQuestLockout(Object legacy) throws StoredValueException {
        if (legacy == null) return encode(null);
        if (!(legacy instanceof QuestLockout lockout))
            throw new StoredValueException("holds a " + legacy.getClass().getName() + " instead of quest lockouts");
        return encode(lockout.getLockouts());
    }
}
