package com.magmaguy.elitemobs.dungeons;

import com.magmaguy.elitemobs.combatsystem.combattag.DungeonCombatRuntime;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

/**
 * The {@code keepInventoryInEliteMobsWorlds} setting: a player who dies in EliteMobs content keeps their inventory
 * and experience, as under the vanilla keepInventory gamerule.
 *
 * <p>The world is looked up at each death, so worlds and dungeon instances loaded later are covered and no gamerule
 * is written into any world. Participants of a running match never reach this event: the match core cancels their
 * lethal damage. It still matters inside instances and arenas for deaths that are not damage (a kill command, or
 * another plugin setting health to zero) and for players who are in the world without being participants.</p>
 */
public final class EliteMobsWorldKeepInventory implements Listener {

    // LOWEST, so later listeners (grave and death-chest plugins among them) see what the gamerule would show them.
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!DungeonCombatRuntime.isInManagedCombatWorld(event.getEntity())) return;
        event.setKeepInventory(true);
        // Bukkit leaves the collected drops in place when keepInventory is set by a plugin.
        event.getDrops().clear();
        event.setKeepLevel(true);
        event.setDroppedExp(0);
    }
}
