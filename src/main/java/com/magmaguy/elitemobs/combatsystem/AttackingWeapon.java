package com.magmaguy.elitemobs.combatsystem;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import javax.annotation.Nullable;

/**
 * The item that dealt a player's melee hit.
 * <p>
 * A normal swing always uses the main hand. A spear charge (hold use) hits with the spear being used, which can be
 * in the off-hand, and vanilla applies that spear's own damage and enchantments. A vanilla client cannot swing while
 * it uses an item, so a melee hit that lands while a spear is in use came from that spear. Damage, weapon level and
 * weapon skill XP must all read this item, so one hit credits exactly one weapon.
 */
public final class AttackingWeapon {
    private AttackingWeapon() {
    }

    /** The item behind the player's current melee hit: the spear being charged, otherwise the main hand. */
    public static ItemStack melee(Player player) {
        return select(player.getItemInUse(), player.getInventory().getItemInMainHand());
    }

    /** True when the current melee hit comes from the main hand, so main-hand attributes describe it. */
    public static boolean isMainHand(Player player) {
        return !isChargedSpear(player.getItemInUse());
    }

    static ItemStack select(@Nullable ItemStack inUse, ItemStack mainHand) {
        return isChargedSpear(inUse) ? inUse : mainHand;
    }

    // Spears exist from 1.21.11; matching the name keeps older servers working.
    static boolean isChargedSpear(@Nullable ItemStack inUse) {
        return inUse != null && inUse.getType().name().endsWith("_SPEAR");
    }
}
