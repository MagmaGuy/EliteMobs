package com.magmaguy.elitemobs.config.customspawns.premade;

import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfigFields;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;

public class NighttimeSurfaceSpawn extends CustomSpawnConfigFields {
    public NighttimeSurfaceSpawn() {
        super("nighttime_surface_spawn",
                true);
        setSurfaceSpawn(true);
        setValidWorldEnvironments(new ArrayList<>(new ArrayList<>(List.of(World.Environment.NORMAL, World.Environment.CUSTOM))));
        setEarliestTime(12000);
        setBypassWorldGuard(false);
    }
}
