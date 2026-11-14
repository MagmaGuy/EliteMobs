package com.magmaguy.elitemobs.skills.bonuses;

import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Rolls weapon skill procs.
 */
public final class ProcRoll {

    private ProcRoll() {
    }

    public static boolean rolls(Player player, String skillId, double chance) {
        return ThreadLocalRandom.current().nextDouble() < chance;
    }
}
