package com.magmaguy.elitemobs.playerdata.database.storage;

import com.magmaguy.elitemobs.quests.playercooldowns.PlayerQuestCooldowns;
import com.magmaguy.elitemobs.quests.playercooldowns.QuestCooldown;

import java.util.ArrayList;
import java.util.List;

/** Maps {@link PlayerQuestCooldowns} to the {@link CooldownsDto} document and back. */
public final class CooldownCodec {
    private CooldownCodec() {
    }

    public static CooldownsDto toDto(PlayerQuestCooldowns cooldowns) {
        List<CooldownsDto.CooldownDto> stored = new ArrayList<>();
        if (cooldowns.getQuestCooldowns() != null)
            for (QuestCooldown cooldown : cooldowns.getQuestCooldowns()) {
                if (cooldown == null) throw new IllegalArgumentException("null quest cooldown");
                stored.add(new CooldownsDto.CooldownDto(cooldown.getPermission(), cooldown.isPermanent(),
                        cooldown.getTargetUnixTime()));
            }
        return new CooldownsDto(stored);
    }

    public static PlayerQuestCooldowns toRuntime(CooldownsDto dto) {
        PlayerQuestCooldowns cooldowns = PlayerQuestCooldowns.initializePlayer();
        for (CooldownsDto.CooldownDto cooldown : dto.cooldowns())
            cooldowns.getQuestCooldowns().add(QuestCooldown.restore(cooldown.permission(), cooldown.permanent(),
                    cooldown.expiresAt()));
        return cooldowns;
    }

    public static String encode(PlayerQuestCooldowns cooldowns) {
        return toDto(cooldowns).toJson();
    }

    public static PlayerQuestCooldowns decode(String json) throws StoredValueException {
        return toRuntime(CooldownsDto.fromJson(json));
    }

    public static String fromLegacy(Object legacy) throws StoredValueException {
        if (legacy == null) return new CooldownsDto(List.of()).toJson();
        if (!(legacy instanceof PlayerQuestCooldowns cooldowns))
            throw new StoredValueException("holds a " + legacy.getClass().getName() + " instead of quest cooldowns");
        try {
            return encode(cooldowns);
        } catch (RuntimeException failure) {
            throw new StoredValueException("holds cooldowns that cannot be converted (" + failure.getMessage() + ")", failure);
        }
    }
}
