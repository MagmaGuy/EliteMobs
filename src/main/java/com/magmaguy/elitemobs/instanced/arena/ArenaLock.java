package com.magmaguy.elitemobs.instanced.arena;

import com.magmaguy.elitemobs.instanced.MatchInstance;
import org.bukkit.Bukkit;

import java.util.Objects;

/**
 * Exclusive occupancy shared by every arena run that may not run at the same time. Runs of one
 * container share it, and so does any arena that joins the container's lock through
 * {@code lockContainer} while keeping its own bounds.
 */
public final class ArenaLock {
    private MatchInstance occupant;

    public boolean availableTo(MatchInstance run) { return occupant == null || occupant == run; }

    public boolean occupied() { return occupant != null; }

    public boolean acquire(MatchInstance run) {
        requireMainThread();
        if (!availableTo(run)) return false;
        occupant = Objects.requireNonNull(run);
        return true;
    }

    public void release(MatchInstance run) {
        requireMainThread();
        if (occupant == run) occupant = null;
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Arena admission requires the server thread");
    }
}
