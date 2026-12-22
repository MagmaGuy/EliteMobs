package com.magmaguy.elitemobs.commands.admin;

import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity;
import com.magmaguy.elitemobs.config.mobproperties.MobPropertiesConfig;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;

public class KillHandler {

    /**
     * The command gives no death event, which is all a dungeon run counts. Its bosses return when their chunk reloads,
     * as one that never did would leave the run without an end.
     */
    private static void kill(EliteEntity eliteEntity) {
        eliteEntity.remove(eliteEntity instanceof InstancedBossEntity ? RemovalReason.OTHER : RemovalReason.KILL_COMMAND);
    }

    public static void killAggressiveMobs(CommandSender commandSender) {
        int counter = 0;
        for (EliteEntity eliteEntity : new ArrayList<>(EntityTracker.getEliteMobEntities().values())) {
            // World Bosses stay tracked while they wait to respawn or for their chunk to load. Those aren't alive.
            if (eliteEntity.getLivingEntity() == null) continue;
            kill(eliteEntity);
            counter++;
        }
        commandSender.sendMessage(CommandMessagesConfig.getKilledElitesMessage().replace("$count", String.valueOf(counter)));
    }

    public static void killEntityType(CommandSender commandSender, EntityType entityType) {
        if (MobPropertiesConfig.isEligible(entityType)) {
            int counter = 0;
            for (EliteEntity eliteEntity : new ArrayList<>(EntityTracker.getEliteMobEntities().values())) {
                if (eliteEntity.getLivingEntity() == null || !eliteEntity.getLivingEntity().getType().equals(entityType)) continue;
                kill(eliteEntity);
                counter++;
            }
            commandSender.sendMessage(CommandMessagesConfig.getKilledEliteTypeMessage().replace("$count", String.valueOf(counter)).replace("$type", entityType.toString()));
        } else
            commandSender.sendMessage(CommandMessagesConfig.getInvalidEliteTypeMessage());
    }

    public static void radiusKillAggressiveMobs(Player player, int radius) {
        int counter = 0;
        for (Entity entity : player.getNearbyEntities(radius, radius, radius)) {
            EliteEntity eliteEntity = EntityTracker.getEliteMobEntity(entity);
            if (eliteEntity != null) {
                kill(eliteEntity);
                counter++;
            }
        }
        player.sendMessage(CommandMessagesConfig.getKilledElitesMessage().replace("$count", String.valueOf(counter)));
    }

    public static void radiusKillSpecificMobs(Player player, EntityType entityType, int radius) {
        int counter = 0;
        for (Entity entity : player.getNearbyEntities(radius, radius, radius)) {
            if (!entity.getType().equals(entityType)) continue;
            EliteEntity eliteEntity = EntityTracker.getEliteMobEntity(entity);
            if (eliteEntity != null) {
                kill(eliteEntity);
                counter++;
            }
        }
        player.sendMessage(CommandMessagesConfig.getKilledElitesMessage().replace("$count", String.valueOf(counter)));
    }

}
