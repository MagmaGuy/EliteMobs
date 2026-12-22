package com.magmaguy.elitemobs.thirdparty.worldguard;

import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.utils.EntityFinder;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;

public class WorldGuardExplosionBlockDamageFlag implements Listener {
    @EventHandler(priority = EventPriority.LOWEST)
    public void WorldGuardExplosionBlockDamageFlag(EntityExplodeEvent event) {
        // Ownership tags are cheap; most explosions (TNT, creepers, beds) are not EliteMobs' and skip the region query.
        // The ordinary fireballs and skulls of elite Ghasts and Withers carry no tag of their own, so their shooter counts too.
        if (!EntityTracker.isProjectileEntity(event.getEntity()) && !EntityTracker.isEliteMob(event.getEntity())
                && !EntityTracker.isEliteMob(EntityFinder.filterRangedDamagers(event.getEntity()))
                && !com.magmaguy.magmacore.scripting.ScriptNativeProjectiles.isProtectionAware(event.getEntity()))
            return;
        if (WorldGuardFlagChecker.checkFlag(event.getLocation(), WorldGuardCompatibility.getELITEMOBS_EXPLOSION_BLOCK_DAMAGE()))
            return;
        event.blockList().clear();
    }
}
