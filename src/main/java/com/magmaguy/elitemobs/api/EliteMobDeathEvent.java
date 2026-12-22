package com.magmaguy.elitemobs.api;

import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.utils.EventCaller;
import org.bukkit.entity.Entity;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;

public class EliteMobDeathEvent extends Event {

    private static final HandlerList handlers = new HandlerList();
    private final Entity entity;
    private final EliteEntity eliteEntity;
    private EntityDeathEvent entityDeathEvent = null;

    public EliteMobDeathEvent(EliteEntity eliteEntity, EntityDeathEvent entityDeathEvent) {
        this.entity = eliteEntity.getUnsyncedLivingEntity();
        this.eliteEntity = eliteEntity;
        this.entityDeathEvent = entityDeathEvent;
    }

    /**
     * This is necessary for End Dragons
     *
     * @param eliteEntity
     */
    public EliteMobDeathEvent(EliteEntity eliteEntity) {
        this.entity = eliteEntity.getUnsyncedLivingEntity();
        this.eliteEntity = eliteEntity;
    }

    public static void callAndRemove(EliteEntity eliteEntity, EntityDeathEvent entityDeathEvent) {
        if (eliteEntity.isBeingRemoved()) return;
        // A death callback may try to remove the same boss. Mark death before dispatch, including
        // the dragon path that already set dying while waiting for its death animation.
        boolean wasDying = eliteEntity.isDying();
        eliteEntity.setDying(true);
        try {
            // An interrupt or root ends with the boss, so its death powers still run.
            eliteEntity.getPowerSuppression().close();
            new EventCaller(new EliteMobDeathEvent(eliteEntity, entityDeathEvent));
            eliteEntity.remove(RemovalReason.DEATH);
        } finally {
            eliteEntity.setDying(wasDying);
        }
    }

    public static void callAndRemove(EliteEntity eliteEntity) {
        callAndRemove(eliteEntity, null);
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    public Entity getEntity() {
        return this.entity;
    }

    public EliteEntity getEliteEntity() {
        return this.eliteEntity;
    }

    public EntityDeathEvent getEntityDeathEvent() {
        return this.entityDeathEvent;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

    public static class EliteMobDeathEventFilter implements Listener {
        @EventHandler
        public void onMobDeath(EntityDeathEvent event) {
            EliteEntity eliteEntity = EntityTracker.getEliteMobEntity(event.getEntity());
            if (eliteEntity == null) return;
            EliteMobDeathEvent.callAndRemove(eliteEntity, event);
        }
    }

}
