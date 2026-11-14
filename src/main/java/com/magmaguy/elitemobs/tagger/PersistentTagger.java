package com.magmaguy.elitemobs.tagger;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.npcs.NPCEntity;
import lombok.Getter;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Projectile;
import org.bukkit.plugin.Plugin;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nullable;
import java.util.UUID;

public class PersistentTagger {
    @Getter
    private static final String ELITE_ENTITY = "EliteEntity";
    @Getter
    private static final String NPC_ENTITY = "NPCEntity";
    @Getter
    private static final String VISUAL_EFFECT = "VisualEffect";
    @Getter
    private static final String ELITE_PROJECTILE = "EliteProjectile";

    /**
     * The four tag keys, built once per plugin instance instead of on every lookup. A key depends only on the
     * plugin, so the set is rebuilt whenever {@link MetadataHandler#PLUGIN} points at a different instance.
     */
    private record Keys(Plugin plugin, NamespacedKey eliteEntity, NamespacedKey npcEntity,
                        NamespacedKey visualEffect, NamespacedKey eliteProjectile) {
        private static Keys of(Plugin plugin) {
            return new Keys(plugin,
                    new NamespacedKey(plugin, ELITE_ENTITY),
                    new NamespacedKey(plugin, NPC_ENTITY),
                    new NamespacedKey(plugin, VISUAL_EFFECT),
                    new NamespacedKey(plugin, ELITE_PROJECTILE));
        }
    }

    private static volatile Keys keys;

    private PersistentTagger() {
    }

    private static Keys keys() {
        Plugin plugin = MetadataHandler.PLUGIN;
        Keys current = keys;
        if (current == null || current.plugin() != plugin) keys = current = Keys.of(plugin);
        return current;
    }

    private static NamespacedKey key(String key) {
        if (ELITE_ENTITY.equals(key)) return keys().eliteEntity();
        if (NPC_ENTITY.equals(key)) return keys().npcEntity();
        if (VISUAL_EFFECT.equals(key)) return keys().visualEffect();
        if (ELITE_PROJECTILE.equals(key)) return keys().eliteProjectile();
        return new NamespacedKey(MetadataHandler.PLUGIN, key);
    }

    public static void tag(@NotNull Entity entity, String key, String value) {
        if (entity == null) return;
        entity.getPersistentDataContainer().set(key(key), PersistentDataType.STRING, value);
    }

    public static void tagElite(Entity entity, @NotNull UUID eliteUUID) {
        tag(entity, ELITE_ENTITY, eliteUUID.toString());
    }

    public static boolean isEliteEntity(Entity entity) {
        if (entity == null) return false;
        return entity.getPersistentDataContainer().has(keys().eliteEntity(), PersistentDataType.STRING);
    }

    public static EliteEntity getEliteEntity(Entity entity) {
        UUID uuid = getUUID(entity, ELITE_ENTITY);
        if (uuid == null) return null;
        return EntityTracker.getEliteMobEntities().get(uuid);
    }

    public static void tagNPC(Entity entity, @NotNull UUID npcUUID) {
        tag(entity, NPC_ENTITY, npcUUID.toString());
    }

    public static boolean isNPC(Entity entity) {
        if (entity == null) return false;
        return entity.getPersistentDataContainer().has(keys().npcEntity(), PersistentDataType.STRING);
    }

    public static NPCEntity getNPC(Entity entity) {
        UUID uuid = getUUID(entity, NPC_ENTITY);
        if (uuid == null) return null;
        return EntityTracker.getNpcEntities().get(uuid);
    }

    public static void tagVisualEffect(Entity entity) {
        tag(entity, VISUAL_EFFECT, entity.getType().toString());
    }

    public static boolean isVisualEffect(Entity entity) {
        if (entity == null) return false;
        return entity.getPersistentDataContainer().has(keys().visualEffect(), PersistentDataType.STRING);
    }

    public static void tagEliteProjectile(Projectile projectile) {
        tag(projectile, ELITE_PROJECTILE, "");
    }

    public static boolean isEliteProjectile(Entity entity) {
        if (entity == null) return false;
        return entity.getPersistentDataContainer().has(keys().eliteProjectile(), PersistentDataType.STRING);
    }

    @Nullable
    public static UUID getUUID(Entity entity, String key) {
        if (entity == null) return null;
        String uuidString = entity.getPersistentDataContainer().get(key(key), PersistentDataType.STRING);
        if (uuidString == null) return null;
        return UUID.fromString(uuidString);
    }

}
