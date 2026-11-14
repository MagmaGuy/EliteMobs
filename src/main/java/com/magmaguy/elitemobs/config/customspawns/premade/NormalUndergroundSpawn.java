package com.magmaguy.elitemobs.config.customspawns.premade;

import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfigFields;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;

public class NormalUndergroundSpawn extends CustomSpawnConfigFields {
    public NormalUndergroundSpawn() {
        super("normal_underground_spawn",
                true);
        setSurfaceSpawn(false);
        setCanSpawnInLight(false);
        setValidWorldEnvironments(new ArrayList<>(new ArrayList<>(List.of(World.Environment.NORMAL, World.Environment.CUSTOM))));
        setBypassWorldGuard(false);
    }
}
