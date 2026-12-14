package com.magmaguy.elitemobs.collateralminecraftchanges;

import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import org.bukkit.entity.Witch;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.potion.PotionEffectType;

/** Leave the witch's attacks, defensive potions and healing from other sources intact. */
public final class PreventEliteWitchSelfHealing implements Listener {
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWitchDrink(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Witch witch)) return;
        // CraftBukkit labels a witch's own drink ATTACK. By the time the MAGIC heal fires,
        // it cannot be distinguished from an incoming splash potion.
        if (event.getCause() != EntityPotionEffectEvent.Cause.ATTACK
                && event.getCause() != EntityPotionEffectEvent.Cause.POTION_DRINK) return;
        if (event.getNewEffect() == null || !PotionEffectType.INSTANT_HEALTH.equals(event.getNewEffect().getType())) return;

        EliteEntity elite = EntityTracker.getEliteMobEntity(witch);
        if (elite == null || elite.getLivingEntity() != witch) return;
        if (elite instanceof CustomBossEntity boss && !boss.getCustomBossesConfigFields().isPreventWitchSelfHealing()) return;
        event.setCancelled(true);
    }
}
