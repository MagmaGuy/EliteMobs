package com.magmaguy.elitemobs.announcements;

import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Who hears the chat lines of a boss inside a dungeon instance: that instance's players, never the server.
 * Nobody outside a private instance can reach or track its bosses, so a server-wide line is only noise there.
 */
public final class InstancedBossAudience {
    private InstancedBossAudience() {
    }

    /**
     * The players of the dungeon instance the boss is in, or null when the boss is not inside one. Bosses of
     * events, open worlds, persistent dungeon worlds and arenas return null and keep their usual audience.
     */
    @Nullable
    public static Collection<Player> of(CustomBossEntity boss) {
        Location location = boss.getLocation();
        World world = location == null ? null : location.getWorld();
        DungeonInstance instance = world == null ? null : DungeonInstance.forWorld(world.getUID());
        // Phase, reinforcement and script-summoned bosses carry no instance of their own; the world they stand in
        // names it. The boss's own instance covers a dead boss whose location no longer resolves to a world.
        if (instance == null && boss instanceof InstancedBossEntity instanced) instance = instanced.getDungeonInstance();
        if (instance == null) return null;
        // Participants are registered at admission, one tick before their entry teleport, and stay registered
        // while spectating; reading only the world's players would miss a participant who is not inside yet.
        // The world's players are added so staff standing in the instance keep seeing its lines.
        Set<Player> audience = new LinkedHashSet<>(instance.getParticipants());
        World instanceWorld = instance.getWorld() == null ? world : instance.getWorld();
        if (instanceWorld != null) audience.addAll(instanceWorld.getPlayers());
        return audience;
    }

    /** Sends a public boss line: to the instance's players for an instanced boss, otherwise through {@code server}. */
    public static void send(CustomBossEntity boss, String convertedMessage, Runnable server) {
        Collection<Player> audience = of(boss);
        if (audience == null) server.run();
        else for (Player player : audience) player.sendMessage(convertedMessage);
    }
}
