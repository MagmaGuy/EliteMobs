package com.magmaguy.elitemobs.commands.guild;

import com.magmaguy.elitemobs.api.PlayerPreTeleportEvent;
import com.magmaguy.elitemobs.api.PlayerTeleportEvent;
import com.magmaguy.elitemobs.config.AdventurersGuildConfig;
import com.magmaguy.elitemobs.config.CombatTagConfig;
import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.dungeons.EMPackage;
import com.magmaguy.elitemobs.menus.SkillBonusMenu;
import com.magmaguy.elitemobs.utils.EventCaller;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public class AdventurersGuildCommand {

    public static void adventurersGuildCommand(Player player) {
        if (adventurersGuildTeleport(player)) return;
        if (player.hasPermission("elitemobs.adventurersguild.command"))
            SkillBonusMenu.openWeaponSelectMenu(player);
        else
            player.sendMessage(CommandMessagesConfig.getMissingPermissionMessage());
    }

    public static Location guildDestination(Player player) {
        if (!player.hasPermission("elitemobs.adventurersguild.teleport") || !AdventurersGuildConfig.isAgTeleport())
            return null;
        EMPackage emPackage = EMPackage.getEmPackages().get("adventurers_guild_hub.yml");
        if (emPackage == null || !emPackage.isInstalled()) return null;
        var location = emPackage.getContentPackagesConfigFields().getTeleportLocation();
        return location != null && location.isWorldLoaded() ? location : null;
    }

    public static boolean adventurersGuildTeleport(Player player) {
        var location = guildDestination(player);
        if (location == null) return false;

        if (CombatTagConfig.isEnableTeleportTimer())
            new EventCaller(new PlayerPreTeleportEvent(player, location,
                    PlayerTeleportEvent.Purpose.LEAVE_INSTANCE));
        else
            new EventCaller(new PlayerTeleportEvent(player, location,
                    PlayerTeleportEvent.Purpose.LEAVE_INSTANCE));

        return true;
    }

}
