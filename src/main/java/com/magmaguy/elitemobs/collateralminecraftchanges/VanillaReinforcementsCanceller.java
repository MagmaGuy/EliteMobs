package com.magmaguy.elitemobs.collateralminecraftchanges;

import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.util.AttributeManager;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;

import java.util.ArrayList;

public class VanillaReinforcementsCanceller implements Listener {
    /**
     * Stops a zombie-family elite from calling vanilla reinforcements. The REINFORCEMENTS spawn event only names the
     * zombie being summoned, never the one calling it, so the caller is disarmed at the source: its
     * spawn-reinforcements chance (base value and modifiers such as the leader-zombie bonus) is set to zero.
     */
    public static void disableReinforcementCalls(LivingEntity livingEntity) {
        if (!(livingEntity instanceof Zombie)) return;
        Attribute attribute = AttributeManager.getAttribute("spawn_reinforcements");
        if (attribute == null) return;
        AttributeInstance instance = livingEntity.getAttribute(attribute);
        if (instance == null) return;
        for (AttributeModifier modifier : new ArrayList<>(instance.getModifiers()))
            instance.removeModifier(modifier);
        instance.setBaseValue(0);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (!event.getSpawnReason().equals(CreatureSpawnEvent.SpawnReason.REINFORCEMENTS)) return;
        EliteEntity eliteEntity = EntityTracker.getEliteMobEntity(event.getEntity());
        if (eliteEntity == null) return;
        event.setCancelled(true);
    }
}
