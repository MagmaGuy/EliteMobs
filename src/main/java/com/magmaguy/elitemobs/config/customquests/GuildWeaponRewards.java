package com.magmaguy.elitemobs.config.customquests;

import java.util.ArrayList;
import java.util.List;

/** The guild's two sets share the same weapon families but have different pick counts. */
public final class GuildWeaponRewards {
    public static final List<String> WEAPONS = List.of("sword", "axe", "bow", "crossbow", "trident",
            "scythe", "mace", "spear", "staff", "wand");

    private GuildWeaponRewards() {}

    public static List<String> welcome(String... included) {
        List<String> rewards = new ArrayList<>(List.of(included));
        for (String weapon : WEAPONS) {
            String id = weapon.equals("sword") ? "magmaguys_toothpick" : "magmaguys_toothpick_" + weapon;
            rewards.add("filename=" + id + ".yml:amount=1:chance=1:choice=true");
        }
        return rewards;
    }

    public static List<String> training() {
        List<String> rewards = new ArrayList<>();
        for (String armor : List.of("helmet", "chestplate", "leggings", "boots"))
            rewards.add("filename=ag_adventurer_" + armor + ".yml:amount=1:chance=1");
        for (String weapon : WEAPONS)
            rewards.add("filename=ag_adventurer_" + weapon + ".yml:amount=1:chance=1:choice=true");
        return rewards;
    }
}
