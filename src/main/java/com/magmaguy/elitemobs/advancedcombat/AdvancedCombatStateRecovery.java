package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.combatsystem.combattag.DungeonCombatRuntime;
import com.magmaguy.elitemobs.config.AdvancedCombatSystemConfig;
import com.magmaguy.elitemobs.advancedcombat.passives.ClassPassiveRuntime;
import com.magmaguy.elitemobs.skills.ArmorSkillHealthBonus;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;

/**
 * Restores persistent state left behind by interrupted combat sessions.
 *
 * <p>Normal exits are restored from the live runtime baseline. This listener is intentionally
 * registered even while [Beta] Advanced Combat System is disabled, because a disabled build must still be
 * able to recover a player saved by an earlier enabled build.</p>
 */
public final class AdvancedCombatStateRecovery implements Listener {
    public static void reconcile(Player player) {
        if (AdvancedCombatSystemConfig.isEnabled()
                && !DungeonCombatRuntime.isInManagedCombatWorld(player))
            ArmorSkillHealthBonus.applyHealthBonus(player);
        if (AdvancedCombatRuntime.isActive(player)) return;
        if (AdvancedCombatSystemConfig.isEnabled() && AdvancedCombatScope.covers(player)) return;
        clearOwnedState(player);
    }

    /** Clears reload-preserved state if initialization fails before a replacement runtime starts. */
    public static void clearAllOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) clearOwnedState(player);
    }

    private static void clearOwnedState(Player player) {
        AdvancedFoodItems.restorePlayerInventory(player);
        AdvancedCombatRuntime.clearPersistedState(player);
        ClassPassiveRuntime.clearPersistedState(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            if (player.isOnline()) reconcile(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        // Also recover stale item/attribute state when the runtime is disabled.
        reconcile(event.getPlayer());
    }

}
