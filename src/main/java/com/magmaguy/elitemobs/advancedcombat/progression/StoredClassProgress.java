package com.magmaguy.elitemobs.advancedcombat.progression;

import java.util.Objects;
import java.util.UUID;

/**
 * Raw persisted XP for one player and one independently progressing class form.
 * The Module validates identifiers, XP and catalog versions while hydrating the cache.
 */
public record StoredClassProgress(
        UUID playerId,
        String formId,
        long xp,
        int catalogVersion,
        boolean challengeCompleted) {

    public StoredClassProgress(UUID playerId, String formId, long xp, int catalogVersion) {
        this(playerId, formId, xp, catalogVersion, false);
    }

    public StoredClassProgress {
        Objects.requireNonNull(playerId, "playerId");
    }
}
