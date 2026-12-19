package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.thirdparty.discordsrv.DiscordSRVAnnouncement;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

public class CustomBossEscapeMechanism {

    public static Integer startEscapeTicks(int timeout, CustomBossEntity customBossEntity) {
        if (timeout < 1) return null;
        return Bukkit.getScheduler().scheduleSyncDelayedTask(MetadataHandler.PLUGIN, () -> {
            doEscapeMessage(customBossEntity);
        }, timeout);
    }

    public static Integer startEscape(int timeout, CustomBossEntity customBossEntity) {
        if (timeout < 1) return null;
        return Bukkit.getScheduler().scheduleSyncDelayedTask(MetadataHandler.PLUGIN, () -> {
            doEscapeMessage(customBossEntity);
        }, 20L * 60L * timeout);
    }

    /** Removes the boss as timed out and announces its escapeMessage, for its own timeout or the end of its event. */
    public static void doEscapeMessage(CustomBossEntity customBossEntity) {
        // Read the world first: once removed, a boss without a persistent location has none.
        Location location = customBossEntity.getLocation();
        World world = location == null ? null : location.getWorld();
        customBossEntity.remove(RemovalReason.BOSS_TIMEOUT);
        String escapeMessage = customBossEntity.customBossesConfigFields.getEscapeMessage();
        if (escapeMessage == null || escapeMessage.isBlank()) return;
        if (customBossEntity.customBossesConfigFields.getAnnouncementPriority() < 1) return;
        String message = ChatColorConverter.convert(escapeMessage);
        if (world != null)
            for (Player player : Bukkit.getOnlinePlayers())
                if (player.getWorld().equals(world))
                    player.sendMessage(message);
        if (customBossEntity.customBossesConfigFields.getAnnouncementPriority() < 3) return;
        new DiscordSRVAnnouncement(message);
    }
}
