package com.magmaguy.elitemobs.config.customspawns.premade;

import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfigFields;
import com.magmaguy.elitemobs.events.MoonPhaseDetector;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;

public class DeadMoonSpawn extends CustomSpawnConfigFields {
    public DeadMoonSpawn() {
        super("dead_moon_spawn", true);
        setSurfaceSpawn(true);
        setValidWorldEnvironments(new ArrayList<>(new ArrayList<>(List.of(World.Environment.NORMAL, World.Environment.CUSTOM))));
        setEarliestTime(12000);
        setMoonPhase(MoonPhaseDetector.MoonPhase.NEW_MOON);
    }
}
