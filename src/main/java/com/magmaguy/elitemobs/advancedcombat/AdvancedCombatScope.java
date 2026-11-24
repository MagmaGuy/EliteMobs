package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.combatsystem.combattag.DungeonCombatRuntime;
import com.magmaguy.elitemobs.config.AdvancedCombatSystemConfig;
import org.bukkit.entity.Player;

/**
 * Where the [Alpha] Advanced Combat System mode runs: EliteMobs combat content (dungeon instances and EliteMobs
 * worlds), or every world while {@code enableInAllWorlds} is on.
 *
 * <p>This is the scope of the combat mode alone: its health pool, fixed hunger, out-of-combat regeneration, combat
 * clock, HUD, class controls and class XP. Rules that belong to content worlds themselves (world protection,
 * anti-exploit exemptions, event and spawn restrictions, run locks) keep asking {@code EliteMobsWorld} and the
 * player's match, and are not widened by the setting.</p>
 */
public final class AdvancedCombatScope {

    private AdvancedCombatScope() {
    }

    /** Whether the setting that runs the mode in every world is in effect. */
    public static boolean everywhere() {
        return AdvancedCombatSystemConfig.isEnabled() && AdvancedCombatSystemConfig.isEnableInAllWorlds();
    }

    /** Whether the mode runs for this player now: online, alive and in a world the mode covers. */
    public static boolean covers(Player player) {
        if (everywhere()) return player.isOnline() && !player.isDead();
        return DungeonCombatRuntime.isEligiblePlayer(player);
    }

    /** Whether the mode covers the world this player is in, alive or dead. */
    public static boolean coversWorldOf(Player player) {
        return everywhere() || DungeonCombatRuntime.isInManagedCombatWorld(player);
    }
}
