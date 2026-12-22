package com.magmaguy.elitemobs.api;

import com.magmaguy.elitemobs.EliteMobs;
import com.magmaguy.elitemobs.dungeons.EliteMobsWorld;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.thirdparty.worldguard.WorldGuardCompatibility;
import com.magmaguy.elitemobs.thirdparty.worldguard.WorldGuardFlagChecker;
import com.magmaguy.elitemobs.utils.EventCaller;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.ArrayList;
import java.util.List;

public class EliteMobDamagedEvent extends EliteDamageEvent {

    private static final HandlerList handlers = new HandlerList();
    @Getter
    private final Entity entity;
    @Getter
    private final EliteEntity eliteEntity;
    @Getter
    private final EntityDamageEvent entityDamageEvent;

    public EliteMobDamagedEvent(EliteEntity eliteEntity, EntityDamageEvent event, double damage) {
        super(damage, event);
        this.entity = eliteEntity.getLivingEntity();
        this.eliteEntity = eliteEntity;
        this.entityDamageEvent = event;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

    public static class EliteMobDamageEventFilter implements Listener {

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onEntityDamagedEvent(EntityDamageEvent event) {

            EliteEntity eliteEntity = EntityTracker.getEliteMobEntity(event.getEntity());
            if (eliteEntity == null) return;

            double damage = event.getDamage();
            EliteMobDamagedEvent eliteMobDamagedEvent = new EliteMobDamagedEvent(eliteEntity, event, damage);
            new EventCaller(eliteMobDamagedEvent);
            if (eliteMobDamagedEvent.isCancelled()) {
                eliteMobDamagedEvent.setCancelled(true);
                return;
            }
            //Listeners that changed the Bukkit event themselves keep their value. A result that isn't a number would leave
            //the elite with such a health, and nothing could kill it
            if (eliteMobDamagedEvent.getDamage() != damage && Double.isFinite(eliteMobDamagedEvent.getDamage()))
                applyDamage(event, Math.max(0, eliteMobDamagedEvent.getDamage()));

            //happens if it dies
            if (!eliteEntity.isValid()) return;
            if (eliteEntity.isEnderDragon()) return;

            if (EliteMobsWorld.isEliteMobsWorld(event.getEntity().getWorld().getUID())) return;

            if (EliteMobs.worldGuardIsEnabled && !WorldGuardFlagChecker.checkFlag(eliteEntity.getLivingEntity().getLocation(),
                    WorldGuardCompatibility.getELITEMOBS_ANTIEXPLOIT()))
                return;

            Bukkit.getServer().getPluginManager().callEvent(new GenericAntiExploitEvent(eliteEntity, event));

        }

        /**
         * Vanilla reductions scale with the damage. The ones already taken off this hit stay off: player hits ignore
         * an elite's armor, and raising the total alone would bring part of it back.
         */
        private static void applyDamage(EntityDamageEvent event, double damage) {
            List<EntityDamageEvent.DamageModifier> withoutEffect = new ArrayList<>();
            for (EntityDamageEvent.DamageModifier modifier : EntityDamageEvent.DamageModifier.values())
                if (modifier != EntityDamageEvent.DamageModifier.BASE && event.isApplicable(modifier) && event.getDamage(modifier) == 0)
                    withoutEffect.add(modifier);
            event.setDamage(damage);
            for (EntityDamageEvent.DamageModifier modifier : withoutEffect)
                event.setDamage(modifier, 0);
        }

    }

}
