package com.magmaguy.elitemobs.advancedcombat.addon;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.classability.EliteClassAbilityService;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.Bukkit;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.ServicePriority;

/** Internal lifecycle owner for the addon class ability service. */
public final class EliteClassAbilityServiceModule {
    private static EliteClassAbilityServiceImpl implementation;

    private EliteClassAbilityServiceModule() {
    }

    public static void initialize() {
        if (implementation != null) return;
        EliteClassAbilityServiceImpl candidate = new EliteClassAbilityServiceImpl();
        try {
            Bukkit.getPluginManager().registerEvents(candidate, MetadataHandler.PLUGIN);
            Bukkit.getServicesManager().register(
                    EliteClassAbilityService.class,
                    candidate,
                    MetadataHandler.PLUGIN,
                    ServicePriority.Normal);
            implementation = candidate;
        } catch (RuntimeException | Error failure) {
            try {
                Bukkit.getServicesManager().unregister(EliteClassAbilityService.class, candidate);
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            try {
                HandlerList.unregisterAll(candidate);
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            candidate.shutdown();
            throw failure;
        }
    }

    public static void shutdown() {
        EliteClassAbilityServiceImpl current = implementation;
        if (current == null) return;
        implementation = null;
        try {
            Bukkit.getServicesManager().unregister(EliteClassAbilityService.class, current);
        } catch (RuntimeException exception) {
            Logger.warn("Failed to unregister the EliteMobs class ability service: "
                    + exception.getMessage());
        }
        try {
            HandlerList.unregisterAll(current);
        } catch (RuntimeException exception) {
            Logger.warn("Failed to unregister EliteMobs class ability listeners: "
                    + exception.getMessage());
        }
        try {
            current.shutdown();
        } catch (RuntimeException exception) {
            Logger.warn("Failed to finish EliteMobs class ability service shutdown: "
                    + exception.getMessage());
        }
    }
}
