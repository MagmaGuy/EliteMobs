package com.magmaguy.elitemobs.collateralminecraftchanges;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.magmacore.util.AttributeManager;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public class KeepNeutralsAngry {
    private static final Map<UUID, BukkitTask> angryMobTasks = new HashMap<>();

    private KeepNeutralsAngry() {
    }

    public static void shutdown() {
        for (BukkitTask task : angryMobTasks.values()) {
            if (task != null && !task.isCancelled()) {
                task.cancel();
            }
        }
        angryMobTasks.clear();
    }

    public static void release(UUID bodyId) {
        BukkitTask task = angryMobTasks.remove(bodyId);
        if (task != null) task.cancel();
    }

    public static void showMeYouWarFace(EliteEntity eliteEntity) {
        //might already contain
        EntityType entityType = eliteEntity.getLivingEntity().getType();
        UUID entityUUID = eliteEntity.getLivingEntity().getUniqueId();
        if (angryMobTasks.containsKey(entityUUID)) return;
        BukkitTask task = new BukkitRunnable() {
            @Override
            public void run() {
                //It is possible for entities to change type during combat, in which case they need to be wiped
                if (!eliteEntity.isValid() ||
                        !entityUUID.equals(eliteEntity.getLivingEntity().getUniqueId()) ||
                        !entityType.equals(eliteEntity.getLivingEntity().getType()) ||
                        entityType.equals(EntityType.WOLF) && ((Wolf) eliteEntity.getLivingEntity()).isTamed()) {
                    cancel();
                    angryMobTasks.remove(entityUUID);
                    return;
                }
                if (eliteEntity instanceof CustomBossEntity customBossEntity && customBossEntity.getCustomBossesConfigFields().isNeutral())
                    return;

                if (!eliteEntity.getLivingEntity().getType().equals(EntityType.LLAMA) && !eliteEntity.getLivingEntity().getType().equals(EntityType.RABBIT) &&
                        ((Mob) eliteEntity.getLivingEntity()).getTarget() != null)
                    return;

                //The elite's location and follow range do not change during this loop, so each is read at most once
                Location eliteLocation = null;
                double followRangeSquared = Double.NaN;
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player.getGameMode().equals(GameMode.SPECTATOR) || player.getGameMode().equals(GameMode.CREATIVE))
                        continue;
                    if (eliteLocation == null) eliteLocation = eliteEntity.getLocation();
                    if (!Objects.equals(player.getLocation().getWorld(), eliteLocation.getWorld())) continue;
                    if (Double.isNaN(followRangeSquared))
                        followRangeSquared = Math.pow(AttributeManager.getAttributeBaseValue(eliteEntity.getLivingEntity(), "generic_follow_range"), 2);
                    if (player.getLocation().distanceSquared(eliteLocation) < followRangeSquared) {
                        ((Mob) eliteEntity.getLivingEntity()).setTarget(player);
                        return;
                    }
                }

                ((Mob) eliteEntity.getLivingEntity()).setTarget(null);

            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 0, 20);
        angryMobTasks.put(entityUUID, task);
    }
}
