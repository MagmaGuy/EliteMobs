package com.magmaguy.elitemobs.instanced;

import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.match.MatchCore;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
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
     * A content script (a Lua power or EliteScript) moves or turns an entity. A player in a match
     * goes through {@link #teleportWithinWorld}, so the move is accepted only while they are an
     * active participant and both ends lie inside their own match's region, and only when the
     * script's elite may affect them. When that path refuses, the plain teleport runs exactly as
     * it did before this path existed, and the teleport guard decides it as it always has (its
     * staff exception included). Everyone and everything else gets the plain teleport.
     *
     * @return whether the entity was moved
     */
    public static boolean teleportFromScript(EliteEntity source, Entity target, Location destination) {
        if (target == null || destination == null || destination.getWorld() == null) return false;
        if (target instanceof Player player && MatchCore.matchOf(player) != null
                && InstanceEffectPolicy.canAffect(source, (LivingEntity) player)
                && teleportWithinWorld(player, destination, PlayerTeleportEvent.TeleportCause.PLUGIN))
            return true;
        return target.teleport(destination);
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
