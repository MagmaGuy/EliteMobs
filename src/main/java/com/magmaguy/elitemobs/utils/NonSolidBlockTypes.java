package com.magmaguy.elitemobs.utils;

import org.bukkit.Material;

public class NonSolidBlockTypes {

    public static boolean isPassthrough(Material material) {
        return !material.isSolid();
    }

}
