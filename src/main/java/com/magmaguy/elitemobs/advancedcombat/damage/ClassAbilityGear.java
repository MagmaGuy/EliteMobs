package com.magmaguy.elitemobs.advancedcombat.damage;

import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.combatsystem.WeaponOffenseCalculator;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.skills.WeaponIdentityResolver;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * The caster's gear as it stood when a class ability was cast. Every hit of that cast, including
 * zone ticks, volleys, delayed payloads, addon tasks and the hits of minions it summoned, scales
 * with this snapshot instead of whatever the player holds when the hit lands.
 *
 * @param weaponLevel             item level of the main-hand weapon, 0 with no weapon
 * @param damageEnchantmentLevels Sharpness plus Power levels over the six equipment slots
 * @param affinityMultiplier      class weapon affinity: 1.1 class weapon, 0.8 off-class, 1.0 none
 */
public record ClassAbilityGear(double weaponLevel, int damageEnchantmentLevels, double affinityMultiplier) {

    /** Enchantment bonus per square root of the six-slot Sharpness and Power total. */
    static final double ENCHANTMENT_BONUS_PER_ROOT_LEVEL = 0.06D;

    /**
     * Gear that leaves ability damage at its authored value: a weapon at the target's level, no
     * damage enchantments and no affinity. Only for callers that have no caster, such as tests.
     */
    public static ClassAbilityGear matched(int level) {
        return new ClassAbilityGear(level, 0, 1D);
    }

    public ClassAbilityGear {
        if (!Double.isFinite(weaponLevel) || weaponLevel < 0D) weaponLevel = 0D;
        if (damageEnchantmentLevels < 0) damageEnchantmentLevels = 0;
        if (!Double.isFinite(affinityMultiplier) || affinityMultiplier < 0D) affinityMultiplier = 1D;
    }

    /** {@code 1 + 0.06 x sqrt(levels)}: 0 gives 1.00, 4 gives 1.12, 25 gives 1.30, 100 gives 1.60. */
    public double enchantmentMultiplier() {
        return 1D + enchantmentBonus(damageEnchantmentLevels);
    }

    static double enchantmentBonus(double totalLevels) {
        if (!Double.isFinite(totalLevels) || totalLevels <= 0D) return 0D;
        return ENCHANTMENT_BONUS_PER_ROOT_LEVEL * Math.sqrt(totalLevels);
    }

    /** Weapon curve against the hit's formula level, times the enchantment curve and the affinity. */
    public double multiplier(int formulaLevel) {
        return WeaponOffenseCalculator.getWeaponAdjustment(weaponLevel, formulaLevel)
                * enchantmentMultiplier()
                * affinityMultiplier;
    }

    /**
     * Reads the caster's gear now. The main hand counts only when it holds a weapon, so a held
     * chestplate is level 0, and an item on its last durability point counts as empty, as it does
     * for weapon hits. Dungeon level sync caps the weapon level.
     */
    public static ClassAbilityGear capture(Player player, double affinityMultiplier) {
        ItemStack mainHand = player.getInventory().getItemInMainHand();
        boolean weapon = WeaponIdentityResolver.progressionSkill(mainHand) != null;
        double weaponLevel = castWeaponLevel(
                weapon,
                weapon && EliteItemManager.isOnLastDamage(mainHand),
                weapon ? WeaponOffenseCalculator.getEffectiveWeaponLevel(mainHand) : 0D,
                PlayerData.getMatchInstance(player) instanceof DungeonInstance dungeon ? dungeon.getLevelSync() : 0);
        ElitePlayerInventory inventory = ElitePlayerInventory.getPlayer(player);
        int enchantmentLevels = inventory == null ? 0 : inventory.getDamageEnchantmentLevels(true);
        return new ClassAbilityGear(weaponLevel, enchantmentLevels, affinityMultiplier);
    }

    static double castWeaponLevel(boolean weaponIdentity, boolean onLastDurability, double itemLevel, int dungeonLevelSync) {
        if (!weaponIdentity || onLastDurability || !Double.isFinite(itemLevel) || itemLevel < 0D) return 0D;
        return dungeonLevelSync > 0 ? Math.min(itemLevel, dungeonLevelSync) : itemLevel;
    }
}
