package com.magmaguy.elitemobs.instanced;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.powers.lua.LuaElitePower;
import com.magmaguy.elitemobs.powers.meta.ElitePower;
import com.magmaguy.elitemobs.powers.scripts.EliteScript;
import com.magmaguy.magmacore.match.MatchCore;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Objects;

/**
 * Player movement that instance escape protection accepts, kept for existing callers. Each
 * move carries an authorization bound to one player and one exact destination for the duration
 * of the call, issued by MagmaCore's match core.
 */
public final class InstancePlayerMovement {
    private InstancePlayerMovement() {
    }

    /**
     * Moves a player without weakening instance escape protection. When the player belongs to an
     * instance, both endpoints must remain in that same instance and the player must be an
     * active participant playing or waiting to start. Other listeners may still cancel it.
     */
    public static boolean teleportWithinWorld(Player player, Location destination,
                                              PlayerTeleportEvent.TeleportCause cause) {
        return MatchCore.moveWithin(player, destination, cause);
    }

    /**
     * Explicit match-only script actions. Check the current body, power and participant at execution
     * time: a delayed action may outlive its wave, the player's membership or the script itself.
     * A refusal or a cancelled event is final, even for staff.
     */
    public static boolean teleportFromScript(ElitePower script, Player player, Location destination) {
        if (!Bukkit.isPrimaryThread() || MetadataHandler.shutdownRequested || player == null
                || !player.isOnline() || !player.isValid() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR
                || destination == null || destination.getWorld() == null
                || !Double.isFinite(destination.getX()) || !Double.isFinite(destination.getY())
                || !Double.isFinite(destination.getZ()) || !Float.isFinite(destination.getYaw())
                || !Float.isFinite(destination.getPitch())) return false;
        if (!(script instanceof LuaElitePower lua && lua.isActiveContentPower())
                && !(script instanceof EliteScript yaml && yaml.isActiveContentPower())) return false;
        EliteEntity source = script.getOwnerEntity();
        if (source == null || source.isBeingRemoved() || source.isDying() || !source.isValid()
                || source.getLivingEntity() == null || source.getLivingEntity().isDead()
                || source.getPowerSuppression().isSuppressed() || !source.getElitePowers().contains(script)) return false;
        if (!(MatchCore.matchOf(player) instanceof MatchInstance match) || match.isDefunct()
                || match.isSpectator(player) || !match.ownsScriptBoss(source)
                || !match.authorizesCombatTarget(player, source.getLocation())
                || !InstanceEffectPolicy.canAffect(source, player)) return false;
        return teleportWithinWorld(player, destination, PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    /** An explicit exit counts as quitting only after Bukkit accepts and completes the teleport. */
    public static boolean teleportLeavingInstance(Player player, Location destination,
                                                  PlayerTeleportEvent.TeleportCause cause) {
        return MatchCore.moveOut(player, destination, cause);
    }

    /** The existing match owner admits, rescues, spectates or evacuates one player synchronously. */
    public static boolean teleportForMatch(Player player, Location destination, MatchInstance match,
                                           boolean notifyEliteMobs) {
        Objects.requireNonNull(player, "player");
        if (match == null) return false;
        return match.moveParticipant(player, destination);
    }
}
