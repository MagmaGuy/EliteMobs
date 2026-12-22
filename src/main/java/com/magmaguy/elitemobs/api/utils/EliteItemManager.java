package com.magmaguy.elitemobs.api.utils;

import com.magmaguy.elitemobs.combatsystem.CombatSystem;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.items.EliteItemLore;
import com.magmaguy.elitemobs.items.ItemTagger;
import com.magmaguy.elitemobs.items.customenchantments.SoulbindEnchantment;
import com.magmaguy.magmacore.util.AttributeManager;
import org.bukkit.Material;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nullable;

public class EliteItemManager {
    //This is a utility class for easy and fast interfacing with EliteMobs items! Use it as a shortcut to reading source.
    public static final double DAMAGE_ENCHANTMENT_PERCENT_PER_LEVEL = 0.025;

    /**
     * Calculates the Elite DPS of an item aka EDPS. This is the damage per second dealt to Elites, which may or may not
     * reflect the DPS dealt to other entities.
     *
     * @param itemStack ItemStack to analyze. Should be an {@ItemStack} with a GENERIC_ATTACK_SPEED and GENERIC_ATTACK_DAMAGE {@Attribute} but will handle any {@ItemStack}
     * @return The EDPS of the ItemStack. Defaults to 4 as that is the unarmed DPS!
     */
    public static double getDPS(@Nullable ItemStack itemStack) {
        double attackSpeed = getAttackSpeed(itemStack);
        double flatDamage = getBaseDamage(itemStack) + getEliteMobsSpecificDamage(itemStack);
        return getDPS(attackSpeed, flatDamage * getEliteDamageEnchantmentMultiplier(itemStack));
    }

    /**
     * Calculates the DPS of any item
     *
     * @param attackSpeed Attack speed from item attribute
     * @param damage      Damage from attribute
     * @return DPS value
     */
    public static double getDPS(Double attackSpeed, Double damage) {
        if (attackSpeed == null || damage == null) return 4;
        //Mojang sees attack speed as the number of attacks per 20 ticks (1 second).
        double attackSpeedPerSecond = 1 / attackSpeed;
        return damage / attackSpeedPerSecond;
    }

    /**
     * Gets either the "real" damage of an {@ItemStack} based on the material attributes and further attribute modifications.
     *
     * @param itemStack {@ItemStack} to check the damage on.
     * @return Damage attribute or calculated stored damage. Defaults to 1.
     */
    public static double getBaseDamage(ItemStack itemStack) {
        //Default as per Minecraft defaults. This is the same as being unarmed.
        double defaultDamage = 1.0;
        if (itemStack == null) return defaultDamage;
        //Ranged damage works differently. 6.0 damage is the best case scenario for the average arrow so that is the value used.
        if (itemStack.getType() == Material.BOW) return 6.0;
        if (itemStack.getType() == Material.CROSSBOW) return 7.0;
        org.bukkit.attribute.Attribute attackDamageAttribute;
        //Check the default modifiers - these are usually the only modifiers
        try {
            attackDamageAttribute = AttributeManager.getAttribute("generic_attack_damage");
            for (AttributeModifier attributeModifier : itemStack.getType().getDefaultAttributeModifiers(EquipmentSlot.HAND).get(attackDamageAttribute))
                defaultDamage = attributeCrawler(defaultDamage, attributeModifier);
        } catch (NoSuchMethodError e) {
            //If you're on an ancient version the damage will not work that well for the default materials.
            return 1.0;
        }
        //Check custom modifiers - this should only happen when third party plugins step in
        //getItemMeta() returns a fresh copy each call, so it is read once
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta != null &&
                itemMeta.getAttributeModifiers() != null &&
                itemMeta.getAttributeModifiers(EquipmentSlot.HAND).containsKey(attackDamageAttribute))
            for (AttributeModifier attributeModifier : itemMeta.getAttributeModifiers().get(attackDamageAttribute))
                defaultDamage = attributeCrawler(defaultDamage, attributeModifier);
        return defaultDamage;
    }

    /**
     * Gets the GENERIC_ATTACK_SPEED {@Attribute} from any item - for players assuming a default {@Player} attack speed!
     *
     * @param itemStack ItemStack to analyze
     * @return Attack speed value
     */
    public static double getAttackSpeed(@Nullable ItemStack itemStack) {
        //Default as per Minecraft defaults. This is 1/default for the dps
        double defaultAttackSpeed = 4.0;
        if (itemStack == null) return defaultAttackSpeed;
        //Ranged damage works differently. Bows take 1s to draw and crossbows take 1.25s to draw.
        if (itemStack.getType() == Material.BOW) return 1.0;
        else if (itemStack.getType() == Material.CROSSBOW) return 0.8;

        //Meta and attribute fetched once. getItemMeta() hands back a fresh copy of the item's meta
        //on every call, so asking for it five times in this method meant five copies of an item
        //that is not changing in between. That is paid for every item whose lore gets written,
        //which at startup is every custom item in the pack.
        ItemMeta itemMeta = itemStack.getItemMeta();
        var attackSpeedAttribute = AttributeManager.getAttribute("generic_attack_speed");

        //Check custom modifiers - this should only happen when third party plugins step in
        //Also weirdly enough if they are present the defaults go out of the window, they're not stacking
        var handModifiers = itemMeta == null ? null : itemMeta.getAttributeModifiers(EquipmentSlot.HAND);
        if (handModifiers != null && attackSpeedAttribute != null && handModifiers.containsKey(attackSpeedAttribute))
            for (AttributeModifier attributeModifier : handModifiers.get(attackSpeedAttribute))
                defaultAttackSpeed = attributeCrawler(defaultAttackSpeed, attributeModifier);
        else
            //Check the default modifiers - these are usually the only modifiers
            try {
                for (AttributeModifier attributeModifier : itemStack.getType().getDefaultAttributeModifiers(EquipmentSlot.HAND).get(attackSpeedAttribute))
                    defaultAttackSpeed = attributeCrawler(defaultAttackSpeed, attributeModifier);
            } catch (NoSuchMethodError e) {
                //If you're on an ancient version you just get the default sword speed.
                defaultAttackSpeed = 4.0;
            }
        return defaultAttackSpeed;
    }

    /**
     * This goes through the attribute modifiers and applies them to a base value
     *
     * @param baseValue         Default value. For damage, it's 1. For attack speed, it's 4, as set by Minecraft.
     * @param attributeModifier Modifier to check against.
     * @return Value after being appropriately modified.
     */
    private static double attributeCrawler(double baseValue, AttributeModifier attributeModifier) {
        switch (attributeModifier.getOperation()) {
            case ADD_NUMBER:
                baseValue += attributeModifier.getAmount();
                break;
            case MULTIPLY_SCALAR_1:
            case ADD_SCALAR:
                //Yes, these two do the same thing. No, they shouldn't. This is a spigot thing.
                baseValue += baseValue * attributeModifier.getAmount();
                break;
        }
        return baseValue;
    }

    /**
     * Calculates the item level of a weapon.
     *
     * @param itemStack ItemStack to analyze.
     * @return Item level. Can't be lower than 0.
     */
    public static double getWeaponLevel(@Nullable ItemStack itemStack) {
        //The weapon level takes the base stats of the item and the elite damage attribute into account. Elite sharpness
        //is a part of the rarity, so it does not figure into the level math
        double attackSpeed = getAttackSpeed(itemStack);
        return Math.max(Math.round(
                (getDPS(attackSpeed, getBaseDamage(itemStack)) +
                        getDPS(attackSpeed, ItemTagger.getEliteDamageAttribute(itemStack)))
                        / CombatSystem.DPS_PER_LEVEL
        ), 0);
    }

    public static double getEliteDamageFromEliteAttributes(@Nullable ItemStack itemStack) {
        return ItemTagger.getEliteDamageAttribute(itemStack);
    }

    /**
     * Calculates the EliteMobs Sharpness/Power damage bonus. The returned value is a bonus amount
     * (0.15 means +15% damage), not flat damage. Elite enchantment lore can split high levels into
     * vanilla + elite display portions, but combat uses the total stored level so crossing the
     * vanilla max level never reduces damage.
     *
     * @return The bonus damage amount, where 0.15 means +15%
     */
    public static double getEliteDamageFromEnchantments(@Nullable ItemStack itemStack) {
        if (itemStack == null) return 0;
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) return 0;

        // Note: this means Sharpness works on bows and Power works on weapons.
        // By default, this state is not reachable, so it doesn't really matter.
        return calculateDamageEnchantmentBonus(getDamageEnchantmentLevels(itemStack));
    }

    /** Sharpness plus Power levels on one item, stored elite level first, vanilla as fallback. */
    public static int getDamageEnchantmentLevels(@Nullable ItemStack itemStack) {
        if (itemStack == null) return 0;
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) return 0;
        return ItemTagger.getEnchantment(itemMeta, Enchantment.SHARPNESS.getKey()) +
                ItemTagger.getEnchantment(itemMeta, Enchantment.POWER.getKey());
    }

    public static double getEliteDamageEnchantmentMultiplier(@Nullable ItemStack itemStack) {
        return 1.0 + getEliteDamageFromEnchantments(itemStack);
    }

    static double calculateDamageEnchantmentBonus(int enchantmentLevel) {
        if (enchantmentLevel < 1) return 0;
        return enchantmentLevel * DAMAGE_ENCHANTMENT_PERCENT_PER_LEVEL;
    }

    public static double getEliteMobsSpecificDamage(@Nullable ItemStack itemStack) {
        return getEliteDamageFromEliteAttributes(itemStack);
    }

    /**
     * Calculates how much DPS the elite damage adds. The base damage of the item is not included.
     *
     * @param itemStack ItemStack to scan
     * @return Bonus DPS above the item's base DPS, 0 if there is none
     */
    public static double getTotalDPS(@Nullable ItemStack itemStack) {
        if (itemStack == null) return 0;
        double attackSpeed = getAttackSpeed(itemStack);
        double baseDPS = getDPS(attackSpeed, getBaseDamage(itemStack));
        double totalDPS = getDPS(itemStack);
        return Math.max(totalDPS - baseDPS, 0);
    }

    /**
     * Calculates the elite protection value. This value is completely divorced from vanilla Minecraft as the vanilla method does not scale well for MMORPG-like progression.
     *
     * @param itemStack ItemStack to analyze
     * @return Elite protection value
     */
    public static double getEliteDefense(@Nullable ItemStack itemStack) {
        if (itemStack == null) return 0D;
        return getEliteDefense(itemStack, itemStack.getItemMeta());
    }

    /** Same as {@link #getEliteDefense(ItemStack)} for a meta the caller already read from the item. */
    public static double getEliteDefense(@Nullable ItemStack itemStack, @Nullable ItemMeta itemMeta) {
        if (itemStack == null || itemMeta == null) return 0D;
        //Since there are 4 pieces of armor, this gets divided by 4
        double materialValue = CombatSystem.getMaterialTier(itemStack.getType()) / 4D;
        double defenseAttribute = ItemTagger.getEliteDefenseAttribute(itemMeta);
        return materialValue + defenseAttribute;
    }

    public static double getArmorLevel(@Nullable ItemStack itemStack) {
        if (itemStack == null) return 0D;
        return getArmorLevel(itemStack, itemStack.getItemMeta());
    }

    /** Same as {@link #getArmorLevel(ItemStack)} for a meta the caller already read from the item. */
    public static double getArmorLevel(@Nullable ItemStack itemStack, @Nullable ItemMeta itemMeta) {
        if (itemStack == null || itemMeta == null) return 0D;
        //Each piece of armor lowers damage by .25, and .25 damage represents 1 level, so the level is the protection * 4
        return getEliteDefense(itemStack, itemMeta) * 4D;
    }

    public static double getBonusEliteDefense(@Nullable ItemStack itemStack) {
        if (itemStack == null || itemStack.getItemMeta() == null) return 0D;
        int enchantmentLevel = 0;
        enchantmentLevel = ItemTagger.getEnchantment(itemStack.getItemMeta(), Enchantment.PROTECTION.getKey());
        return enchantmentLevel * .25;
    }

    /**
     * Gets the item level of any given {@ItemStack}. First checks for stored level,
     * then falls back to calculation if not stored.
     *
     * @param itemStack ItemStack to analyze
     * @return Item level
     */
    public static double getItemLevel(@Nullable ItemStack itemStack) {
        int storedLevel = ItemTagger.getStoredItemLevel(itemStack);
        if (storedLevel >= 0) return storedLevel;
        double value = getWeaponLevel(itemStack);
        if (value > 3.0) return value;
        return getArmorLevel(itemStack);
    }

    /**
     * Calculates the item level of any given {@ItemStack} based on stats.
     * This ignores any stored level and always calculates from item attributes.
     *
     * @param itemStack ItemStack to analyze
     * @return Calculated item level
     */
    public static double calculateItemLevel(@Nullable ItemStack itemStack) {
        double value = getWeaponLevel(itemStack);
        if (value > 3.0) return value;
        return getArmorLevel(itemStack);
    }

    public static int getRoundedItemLevel(@Nullable ItemStack itemStack) {
        return (int) Math.round(getItemLevel(itemStack));
    }

    public static boolean isWeapon(@Nullable ItemStack itemStack) {
        return isWeapon(itemStack, com.magmaguy.elitemobs.skills.WeaponIdentityResolver.isMagicWeapon(itemStack));
    }

    public static boolean isWeapon(@Nullable ItemStack itemStack, boolean magicWeapon) {
        if (magicWeapon) return true;
        if (itemStack == null) return false;
        //Wooden axe stats are so bad they can't even get detected properly
        if (itemStack.getType().equals(Material.WOODEN_AXE) || itemStack.getType().equals(Material.CROSSBOW))
            return true;
        if (ItemSettingsConfig.isUseHoesAsWeapons() &&
                (itemStack.getType().equals(Material.WOODEN_HOE) ||
                        itemStack.getType().equals(Material.GOLDEN_HOE) ||
                        itemStack.getType().equals(Material.STONE_HOE) ||
                        itemStack.getType().equals(Material.IRON_HOE) ||
                        itemStack.getType().equals(Material.DIAMOND_HOE) ||
                        itemStack.getType().equals(Material.NETHERITE_HOE)))
            return true;
        // Mace has slow attack speed (0.6) - needs special handling like wooden axe
        try {
            if (itemStack.getType().equals(Material.MACE))
                return true;
        } catch (NoSuchFieldError ignored) {
            // MACE doesn't exist pre-1.21
        }
        // Spears have variable attack speeds - check by name pattern
        String materialName = itemStack.getType().name();
        if (materialName.endsWith("_SPEAR"))
            return true;
        return getWeaponLevel(itemStack) > 3.0;
    }

    public static boolean isArmor(@Nullable ItemStack itemStack) {
        return getArmorLevel(itemStack) > 0;
    }

    /**
     * Returns true if the ItemStack is an elite item that is one durability point
     * away from breaking. Used by the broken-state UI and to gate combat actions
     * (cancel bow shots, cancel melee damage) when the elite weapon is "broken".
     *
     * <p>Returns false for null, non-elite, non-damageable, or zero-max-durability
     * items so callers can pass arbitrary ItemStacks safely.
     */
    public static boolean isOnLastDamage(@Nullable ItemStack itemStack) {
        if (itemStack == null) return false;
        if (!itemStack.hasItemMeta()) return false;
        if (!ItemTagger.isEliteItem(itemStack)) return false;
        if (!(itemStack.getItemMeta() instanceof Damageable damageable)) return false;
        if (com.magmaguy.elitemobs.items.ItemDurability.maximum(itemStack) == 0) return false;
        return damageable.getDamage() + 1 >= com.magmaguy.elitemobs.items.ItemDurability.maximum(itemStack);
    }

    public static void setEliteLevel(@Nullable ItemStack itemStack, int level) {
        if (itemStack == null) return;
        initializeEliteLevel(itemStack, level);
        new EliteItemLore(itemStack, false);
    }

    /** Sets level metadata during construction; the caller renders lore after completing the item. */
    public static void initializeEliteLevel(@Nullable ItemStack itemStack, int level) {
        if (itemStack == null) return;
        registerEliteItem(itemStack);
        ItemTagger.setItemLevel(itemStack, level);
        if (isWeapon(itemStack)) {
            double damage = calculateEliteBonus(itemStack, level);
            if (damage > 0)
                ItemTagger.setEliteDamageAttribute(itemStack, damage);
        } else if (isArmor(itemStack)) {
            double defense = calculateEliteBonus(itemStack, level);
            if (defense > 0)
                ItemTagger.setEliteDefenseAttribute(itemStack, defense);
        }
    }

    public static void setEliteLevel(@Nullable ItemStack itemStack, int level, boolean onlyArmorOrWeapons) {
        if (itemStack == null) return;
        if (isWeapon(itemStack)) {
            ItemTagger.setItemLevel(itemStack, level);
            double damage = calculateEliteBonus(itemStack, level);
            if (damage > 0)
                ItemTagger.setEliteDamageAttribute(itemStack, damage);
        } else if (isArmor(itemStack)) {
            ItemTagger.setItemLevel(itemStack, level);
            double defense = calculateEliteBonus(itemStack, level);
            if (defense > 0)
                ItemTagger.setEliteDefenseAttribute(itemStack, defense);
        } else if (onlyArmorOrWeapons) {
            return;
        } else {
            ItemTagger.setItemLevel(itemStack, level);
        }
        if (!isEliteMobsItem(itemStack)) {
            registerEliteItem(itemStack);
            new EliteItemLore(itemStack, false,true);
        } else {
            new EliteItemLore(itemStack, false,false);
        }
    }

    /**
     * This returns how much elite damage an item would give, based on a level. This should be used when a level wants to
     * be calculated instead of read, which should only be true when you're doing something tricky like temporarily limiting
     * the level of items for instanced dungeons
     *
     * @param itemStack ItemStack to check the level of
     * @param level     Level to calculate
     * @return Amount of damage an elite weapon of that level would deal
     */
    public static double calculateEliteBonus(ItemStack itemStack, int level) {
        if (isWeapon(itemStack)) {
            return level * CombatSystem.DPS_PER_LEVEL / 1 / getAttackSpeed(itemStack) - getBaseDamage(itemStack);
        } else if (isArmor(itemStack)) {
            return (level - CombatSystem.getMaterialTier(itemStack.getType())) / 4D;
        }
        return 0;
    }

    public static void tagArrow(@Nullable Projectile projectile) {
        if (projectile == null) return;
        if (!(projectile.getShooter() instanceof Player)) return;
        tagArrow(projectile, ((Player) projectile.getShooter()).getInventory().getItemInMainHand());
    }

    /** Tags a projectile from the exact weapon snapshot that launched it. */
    public static void tagArrow(@Nullable Projectile projectile, @Nullable ItemStack weapon) {
        if (projectile == null || !(projectile.getShooter() instanceof Player)) return;
        ItemTagger.setEliteDamageAttribute(projectile, getEliteMobsSpecificDamage(weapon));
    }

    public static double getArrowEliteDamage(@Nullable Projectile projectile) {
        return ItemTagger.getEliteDamageAttribute(projectile);
    }

    /**
     * Checks if an item is an EliteMobs item
     *
     * @param itemStack Item to analyze
     * @return If the item is an elite item
     */
    public static boolean isEliteMobsItem(ItemStack itemStack) {
        return ItemTagger.isEliteItem(itemStack);
    }

    public static void registerEliteItem(@Nullable ItemStack itemStack) {
        if (itemStack == null || itemStack.getItemMeta() == null) return;
        ItemMeta itemMeta = itemStack.getItemMeta();
        ItemTagger.registerEliteItem(itemMeta);
        itemStack.setItemMeta(itemMeta);
    }

    /**
     * Returns whether an item meta has the soulbind enchantment
     *
     * @param itemMeta Item meta to be evaluated
     * @return Whether the item has the soulbind meta
     */
    @Nullable
    public static boolean hasSoulbindEnchantment(@NotNull ItemMeta itemMeta) {
        return SoulbindEnchantment.itemHasSoulbindEnchantment(itemMeta);
    }

    /**
     * Gets the {@link Player} to whom the item meta is linked.
     *
     * @param itemMeta Item meta to be evaluated.
     * @return Player to whom the meta is linked. Returns null if no player is linked, or if the player linked is not online.
     */
    @Nullable
    public static Player getSoulboundPlayer(@NotNull ItemMeta itemMeta) {
        return SoulbindEnchantment.getSoulboundPlayer(itemMeta);
    }

}
