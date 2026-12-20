package com.magmaguy.elitemobs.thirdparty.libsdisguises;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.npcs.ClassTrainerConfig;
import com.magmaguy.magmacore.util.Logger;
import me.libraryaddict.disguise.DisguiseAPI;
import me.libraryaddict.disguise.disguisetypes.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;

public class DisguiseEntity {

    /**
     * This method disguises the entity based on a config entry. It should be invoked after checking if libsdisguises
     * is in the server.
     *
     * @param disguiseName Raw name following config format
     */
    public static void disguise(String disguiseName, Entity entity, String customDisguiseData, String filename) {
        Disguise disguise = buildDisguise(disguiseName, customDisguiseData, filename, entity.getCustomName());
        if (disguise != null)
            scheduleDisguise(disguise, entity);
    }

    public static boolean disguiseNext(String disguiseName, String displayName, boolean nameVisible, String customDisguiseData, String filename) {
        Disguise disguise = buildDisguise(disguiseName, customDisguiseData, filename, displayName);
        if (disguise == null) return false;
        configureDisguiseName(disguise, displayName, nameVisible);
        try {
            DisguiseAPI.disguiseNextEntity(disguise);
            return true;
        } catch (Throwable throwable) {
            Logger.warn("Failed to queue LibsDisguises disguise for " + filename + " !");
            Logger.warn("Does the installed LibsDisguises version support disguiseNextEntity?");
            return false;
        }
    }

    private static Disguise buildDisguise(String disguiseName, String customDisguiseData, String filename, String entityName) {
        if (disguiseName == null) return null;
        if (disguiseName.contains("player:"))
            return new PlayerDisguise(disguiseName.replace("player:", ""));

        if (disguiseName.contains("custom"))
            return customDisguise(disguiseName.replace("custom:", ""), customDisguiseData, filename);

        boolean baby = false;
        if (disguiseName.contains(":baby")) {
            disguiseName = disguiseName.replace(":baby", "");
            baby = true;
        }

        DisguiseType disguiseType;

        try {
            disguiseType = DisguiseType.valueOf(disguiseName);
        } catch (Exception ex) {
            Logger.warn("Disguise " + disguiseName + " is not a valid disguise name! Entity " + entityName + " will not have a disguise.");
            return null;
        }

        if (disguiseType.isMob())
            return new MobDisguise(disguiseType, !baby);
        else if (disguiseType.isMisc())
            return new MiscDisguise(disguiseType);
        else
            Logger.warn("Disguise " + disguiseName + " is not a valid disguise name! Entity " + entityName + " will not have a disguise.");
        return null;
    }

    /** LibsDisguises persists aliases across restarts and prefers them over the data in the NPC file. */
    public static void migrateTrainerSkin(ClassTrainerConfig trainer) {
        String legacy = trainer.legacySkinToReplace();
        if (legacy == null) return;
        String alias = trainer.getDisguise().substring("custom:".length());
        try {
            if (legacy.equals(DisguiseAPI.getRawCustomDisguise(alias)))
                DisguiseAPI.addCustomDisguise(alias, trainer.getCustomDisguiseData());
        } catch (Exception | LinkageError failure) {
            Logger.warn("Could not update the LibsDisguises skin for " + alias + ": " + failure.getMessage());
        }
    }

    private static Disguise customDisguise(String customDisguise, String customDisguiseData, String filename) {
        Disguise disguise = DisguiseAPI.getCustomDisguise(customDisguise);
        try {
            if (disguise == null)
                if (customDisguiseData != null) {
                    DisguiseAPI.addCustomDisguise(customDisguise, customDisguiseData);
                    disguise = DisguiseAPI.getCustomDisguise(customDisguise);
                }
            if (disguise == null)
                throw new NullPointerException();
            return disguise;
        } catch (Exception ex) {
            Logger.warn("Failed to set custom disguise for " + filename + " !");
            Logger.warn("Does the disguise exist? Is LibsDisguises up-to-date?");
            return null;
        }
    }

    private static void scheduleDisguise(Disguise disguise, Entity entity) {
        applyDisguise(disguise, entity);
        Bukkit.getScheduler().runTaskLater(MetadataHandler.PLUGIN, () -> {
            //The boss can die or be torn down inside this window; re-applying then would
            //re-register the disguise after removal already cleaned it up, leaving a
            //permanent registry entry that pins the entity (and its world) in memory.
            if (!entity.isValid()) return;
            applyDisguise(disguise, entity);
        }, 20);
    }

    private static void applyDisguise(Disguise disguise, Entity entity) {
        disguise.setEntity(entity);
        configureDisguiseName(disguise, entity.getCustomName(), DefaultConfig.isAlwaysShowNametags()
                || entity.isCustomNameVisible() || entity.getType().equals(EntityType.VILLAGER));
        disguise.startDisguise();
    }

    private static void configureDisguiseName(Disguise disguise, String displayName, boolean nameVisible) {
        disguise.setDisguiseName(displayName);
        disguise.setDynamicName(true);
        if (disguise instanceof PlayerDisguise)
            ((PlayerDisguise) disguise).setNameVisible(nameVisible);
    }

    /**
     * Removes any active disguise when an entity is discarded. LibsDisguises keeps
     * every active disguise in a static registry that holds a hard reference to the
     * entity, and its world-unload handler saves disguises instead of removing them —
     * without this call every disguised boss in an instanced world can pin that
     * world's ServerLevel in memory after the world is unloaded.
     */
    public static void undisguise(Entity entity) {
        if (entity == null) return;
        try {
            if (!DisguiseAPI.isDisguised(entity)) return;
            DisguiseAPI.undisguiseToAll(entity);
            //LibsDisguises' removal is not exception-safe on its side either: once its internal
            //in-use flag clears mid-failure, the registry entry becomes unremovable through the
            //API and silently pins the entity. Verifying makes that visible instead of silent.
            if (DisguiseAPI.isDisguised(entity)) warnUndisguiseFailure(entity, null);
        } catch (Throwable throwable) {
            //Soft dependency: a LibsDisguises API difference must never break entity removal,
            //but each failure here is one entity LibsDisguises keeps in memory forever.
            warnUndisguiseFailure(entity, throwable);
        }
    }

    private static int undisguiseFailureCount = 0;

    private static void warnUndisguiseFailure(Entity entity, Throwable throwable) {
        undisguiseFailureCount++;
        if (undisguiseFailureCount > 3 && undisguiseFailureCount % 100 != 0) return;
        Logger.warn("Failed to remove a LibsDisguises disguise from " + entity.getType()
                + " (failure #" + undisguiseFailureCount + "). LibsDisguises keeps a hard reference to every"
                + " disguised entity, so repeated failures leak memory - and can keep whole unloaded worlds"
                + " in RAM. Cause: " + (throwable != null
                ? throwable
                : "LibsDisguises still reports the entity as disguised after undisguiseToAll (is another"
                + " plugin cancelling UndisguiseEvent?)"));
    }

    /**
     * Call only while LibsDisguises is enabled: this class cannot load without it. False when its API fails, so
     * callers can treat the entity as itself.
     */
    public static boolean isDisguised(Entity entity) {
        if (entity == null) return false;
        try {
            return DisguiseAPI.isDisguised(entity);
        } catch (Throwable throwable) {
            return false;
        }
    }

    public static void setDisguiseNameVisibility(boolean disguiseNameVisibility, Entity entity, String name) {
        if (!Bukkit.getPluginManager().isPluginEnabled("LibsDisguises")) return;
        Disguise disguise = DisguiseAPI.getDisguise(entity);
        if (disguise == null) return;
        if (disguise instanceof PlayerDisguise) {
            ((PlayerDisguise) disguise).setNameVisible(disguiseNameVisibility);
        }
    }

    /** Height of the visible disguise at the NPC's configured entity scale. */
    public static double getDisguiseHeight(Entity entity, double scale) {
        Disguise disguise = DisguiseAPI.getDisguise(entity);
        if (disguise == null) return entity.getHeight();
        double height = disguise.getHeight();
        return Double.isFinite(height) && height > 0 ? height * scale : entity.getHeight();
    }
}
