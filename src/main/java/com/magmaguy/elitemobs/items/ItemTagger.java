package com.magmaguy.elitemobs.items;

import org.bukkit.Material;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfigFields;
import com.magmaguy.elitemobs.items.potioneffects.ElitePotionEffect;
import com.magmaguy.elitemobs.items.potioneffects.ElitePotionEffectContainer;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.utils.PersistentVanillaData;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.tags.ItemTagType;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import javax.annotation.Nullable;
import java.util.*;

public class ItemTagger {

    public static final NamespacedKey eliteMobsItemNamespacedKey = new NamespacedKey(MetadataHandler.PLUGIN, "EliteMobsItem");
    public static final NamespacedKey customLore = new NamespacedKey(MetadataHandler.PLUGIN, "CustomLore");
    @Getter
    private static final NamespacedKey ELITE_DAMAGE = new NamespacedKey(MetadataHandler.PLUGIN, "eliteDamage");
    @Getter
    private static final NamespacedKey ELITE_DEFENSE = new NamespacedKey(MetadataHandler.PLUGIN, "eliteDefense");
    @Getter
    private static final NamespacedKey ELITE_LEVEL = new NamespacedKey(MetadataHandler.PLUGIN, "eliteLevel");
    private static final NamespacedKey CUSTOM_ITEM_ID =
            new NamespacedKey(MetadataHandler.PLUGIN, "custom_item_id");

    // Arrow combat data — stored at launch time for accurate ranged damage calculation
    private static final NamespacedKey ARROW_WEAPON_LEVEL = new NamespacedKey(MetadataHandler.PLUGIN, "arrowWeaponLevel");
    private static final NamespacedKey ARROW_WEAPON_MATERIAL = new NamespacedKey(MetadataHandler.PLUGIN, "arrowWeaponMaterial");
    private static final NamespacedKey ARROW_SKILL_TYPE = new NamespacedKey(MetadataHandler.PLUGIN, "arrowSkillType");
    private static final NamespacedKey ARROW_SKILL_LEVEL = new NamespacedKey(MetadataHandler.PLUGIN, "arrowSkillLevel");
    private static final NamespacedKey ARROW_DAMAGE_MULTIPLIER = new NamespacedKey(MetadataHandler.PLUGIN, "arrowDamageMultiplier");
    private static final NamespacedKey ARROW_LAUNCH_VELOCITY = new NamespacedKey(MetadataHandler.PLUGIN, "arrowLaunchVelocity");
    private static final NamespacedKey ARROW_CRITICAL = new NamespacedKey(MetadataHandler.PLUGIN, "arrowCritical");
    private static final NamespacedKey ARROW_LOUD_STRIKES = new NamespacedKey(MetadataHandler.PLUGIN, "arrowLoudStrikes");
    private static final NamespacedKey ARROW_SECONDARY = new NamespacedKey(MetadataHandler.PLUGIN, "arrowSecondary");
    private static final NamespacedKey ARROW_DRAW_MILLIS = new NamespacedKey(MetadataHandler.PLUGIN, "arrowDrawMillis");

    public static String itemValue = "ItemValue";

    public static NamespacedKey onHitPotionEffectKey = new NamespacedKey(MetadataHandler.PLUGIN, "onHitPotionEffect");
    public static NamespacedKey continuousPotionEffectKey = new NamespacedKey(MetadataHandler.PLUGIN, "continuousPotionEffect");
    public static NamespacedKey itemSource = new NamespacedKey(MetadataHandler.PLUGIN, "itemSource");

    public static void registerEliteItem(ItemMeta itemMeta) {
        itemMeta.getPersistentDataContainer().set(eliteMobsItemNamespacedKey, PersistentDataType.BYTE, (byte) 1);
    }

    public static void registerEliteItem(ItemStack itemStack) {
        if (itemStack == null || itemStack.getItemMeta() == null) return;
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.getPersistentDataContainer().set(eliteMobsItemNamespacedKey, PersistentDataType.BYTE, (byte) 1);
        itemStack.setItemMeta(itemMeta);
        new EliteItemLore(itemStack, false);
        return;
    }

    /**
     * Stores the stable content identity independently from the historical filename-as-key tag.
     * Runtime systems should use this value when distinct custom items share one vanilla material.
     */
    public static void registerCustomItemId(ItemMeta itemMeta, String itemId) {
        if (itemMeta == null || itemId == null || itemId.isBlank()) return;
        itemMeta.getPersistentDataContainer().set(CUSTOM_ITEM_ID, PersistentDataType.STRING, itemId);
    }

    @Nullable
    public static String getCustomItemId(@Nullable ItemStack itemStack) {
        if (itemStack == null || !itemStack.hasItemMeta()) return null;
        return itemStack.getItemMeta().getPersistentDataContainer()
                .get(CUSTOM_ITEM_ID, PersistentDataType.STRING);
    }

    /**
     * Used to register custom lore as a string to the item. This is necessary for the lore updater as it redraws the custom
     * lore portion of the item based on these contents.
     *
     * @param itemMeta ItemStack to which custom lore should be added
     * @param lore     Custom part of the lore to add
     */
    public static void registerCustomLore(ItemMeta itemMeta, List<String> lore) {
        StringBuilder parsedLore = new StringBuilder();
        for (int i = 0; i < lore.size(); i++) {
            parsedLore.append(lore.get(i));
            if (i < lore.size() - 1)
                parsedLore.append("\n");
        }
        itemMeta.getPersistentDataContainer().set(customLore, PersistentDataType.STRING, parsedLore.toString());
    }

    /**
     * Returns any custom lore stored in an item. Returns null if there isn't any.
     *
     * @param itemMeta
     * @return
     */
    public static List<String> getCustomLore(ItemMeta itemMeta) {
        String rawLore = itemMeta.getPersistentDataContainer().get(customLore, PersistentDataType.STRING);
        if (rawLore == null)
            return new ArrayList<>();
        ArrayList<String> parsedLore = new ArrayList();
        Collections.addAll(parsedLore, rawLore.split("\n"));
        return parsedLore;
    }

    public static boolean isEliteItem(ItemStack itemStack) {
        if (itemStack == null) return false;
        if (!itemStack.hasItemMeta()) return false;
        return isEliteItem(itemStack, itemStack.getItemMeta());
    }

    /**
     * Same as {@link #isEliteItem(ItemStack)} for a caller that already holds the item's meta, which saves another
     * copy of it ({@link ItemStack#getItemMeta()} copies on every call).
     */
    public static boolean isEliteItem(ItemStack itemStack, @Nullable ItemMeta itemMeta) {
        if (itemStack == null) return false;
        if (!itemStack.hasItemMeta() || itemMeta == null) return false;
        if (itemMeta.getCustomTagContainer().hasCustomTag(eliteMobsItemNamespacedKey, ItemTagType.BYTE))
            return true;
        return itemMeta.getPersistentDataContainer().has(eliteMobsItemNamespacedKey, PersistentDataType.BYTE);
    }

    /**
     * Registers all enchantments as they'd appear when constructing an item in EliteMobs
     *
     * @param itemMeta
     * @param enchantmentMap
     */
    public static void registerEnchantments(ItemMeta itemMeta, HashMap<Enchantment, Integer> enchantmentMap) {
        for (Enchantment enchantment : enchantmentMap.keySet())
            if (EliteEnchantments.isPotentialEliteEnchantment(enchantment))
                registerEnchantment(itemMeta, enchantment.getKey(), enchantmentMap.get(enchantment));
    }

    /**
     * For minecraft enchantments
     *
     * @param itemMeta
     * @param enchantmentKey
     * @param enchantmentLevel
     */
    public static void registerEnchantment(ItemMeta itemMeta, NamespacedKey enchantmentKey, int enchantmentLevel) {
        itemMeta.getPersistentDataContainer().set(enchantmentKey, PersistentDataType.INTEGER, enchantmentLevel);
    }

    public static int getEnchantment(ItemMeta itemMeta, String enchantmentKey) {
        return getEnchantment(itemMeta, new NamespacedKey(MetadataHandler.PLUGIN, enchantmentKey));
    }

    /**
     * Returns the level of that enchantment on the item. 0 means the enchantment is not present.
     *
     * @param itemMeta
     * @param enchantmentKey
     * @return
     */
    public static int getEnchantment(ItemMeta itemMeta, NamespacedKey enchantmentKey) {
        if (itemMeta == null)
            return 0;
        if (enchantmentKey.getNamespace().equals("elitemobs") && EliteEnchantmentCatalog.ownsFilename(enchantmentKey.getKey()))
            return com.magmaguy.magmacore.enchantments.EnchantmentItems.inspectCustom(itemMeta).getOrDefault(enchantmentKey.toString(), 0);
        Integer level = getWholeNumber(itemMeta.getPersistentDataContainer(), enchantmentKey);
        if (level == null) {
            Enchantment enchantment = Enchantment.getByKey(enchantmentKey);
            if (enchantment != null)
                return itemMeta instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta book
                        ? book.getStoredEnchantLevel(enchantment) : itemMeta.getEnchantLevel(enchantment);
            else
                return 0;
        } else
            return level;
    }

    public static boolean hasKey(ItemStack itemStack, String key) {
        if (itemStack == null) return false;
        if (!itemStack.hasItemMeta()) return false;
        return Objects.requireNonNull(itemStack.getItemMeta()).getPersistentDataContainer().has(new NamespacedKey(MetadataHandler.PLUGIN, key), PersistentDataType.STRING);
    }

    public static ArrayList<ElitePotionEffect> getPotionEffects(ItemMeta itemMeta, NamespacedKey namespacedKey) {
        return ElitePotionEffectContainer.getElitePotionEffectContainer(itemMeta, namespacedKey);
    }

    public static void registerItemSource(EliteEntity eliteEntity, ItemMeta itemMeta) {
        if (eliteEntity == null) {
            itemMeta.getPersistentDataContainer().set(itemSource, PersistentDataType.STRING, ItemSettingsConfig.getShopItemSource());
            return;
        }
        itemMeta.getPersistentDataContainer().set(itemSource, PersistentDataType.STRING, ItemSettingsConfig.getMobItemSource().replace("$mob", eliteEntity.getName()));
    }

    public static String getItemSource(ItemMeta itemMeta) {
        return itemMeta.getPersistentDataContainer().get(itemSource, PersistentDataType.STRING);
    }

    /**
     * Writes the value into the persistent data container. This is used to only ever calculate item worth once.
     * The weakness with this system is that if admins change the price scaling, the changes will not affect older items.
     * This is still worth it to only ever calculate the price of items once, as mass calculating item prices can be costly.
     * Also, item values will be updated with each lore refresh.
     * NOTE: This is the item value, not the resale value. These are two very different values!
     *
     * @param itemStack ItemStack to register the value onto.
     * @param player    Player associated to the ItemStack. This is necessary because different prestige tiers will result in
     *                  different prices.
     */
    public static void writeItemValue(ItemStack itemStack, Player player) {
        PersistentVanillaData.write(itemStack, itemValue, ItemWorthCalculator.writeItemWorth(itemStack, player));
    }

    /**
     * Gets the item value for the selected Elite Item.
     *
     * @param itemStack ItemStack to get value from
     * @return Value. Will be -1 if no values is registered!
     */
    public static double getItemValue(ItemStack itemStack) {
        return PersistentVanillaData.getDouble(itemStack, itemValue);
    }

    public static double getEliteDamageAttribute(@Nullable ItemStack itemStack) {
        if (itemStack == null || itemStack.getItemMeta() == null) return 0;
        Double value = getDecimalNumber(itemStack.getItemMeta().getPersistentDataContainer(), ELITE_DAMAGE);
        return value == null ? 0 : value;
    }

    public static double getEliteDamageAttribute(@Nullable Projectile projectile) {
        if (projectile == null) return 0D;
        if (projectile.getPersistentDataContainer().get(ELITE_DAMAGE, PersistentDataType.DOUBLE) == null) return 0D;
        return projectile.getPersistentDataContainer().get(ELITE_DAMAGE, PersistentDataType.DOUBLE);
    }

    public static void setEliteDamageAttribute(ItemStack itemStack, double damageValue) {
        if (itemStack == null || itemStack.getItemMeta() == null) return;
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.getPersistentDataContainer().set(ELITE_DAMAGE, PersistentDataType.DOUBLE, damageValue);
        itemStack.setItemMeta(itemMeta);
    }

    public static void setEliteDamageAttribute(@Nullable Projectile projectile, double damageValue) {
        if (projectile == null) return;
        if (ItemSettingsConfig.isUseEliteEnchantments())
            projectile.getPersistentDataContainer().set(ELITE_DAMAGE, PersistentDataType.DOUBLE, damageValue);
        else {
            if (projectile.getType().equals(EntityType.ARROW)) {
                Arrow arrow = (Arrow) projectile;
                arrow.setDamage(arrow.getDamage() + damageValue);
            } else if (projectile.getType().equals(EntityType.TRIDENT)) {
                Trident trident = (Trident) projectile;
                trident.setDamage(trident.getDamage() + damageValue);
            }
        }
    }

    // ==================== ARROW COMBAT DATA ====================

    public static boolean isSecondaryArrow(Projectile projectile) {
        return projectile.getPersistentDataContainer().has(ARROW_SECONDARY, PersistentDataType.BYTE);
    }

    public static void setArrowDrawMillis(Projectile projectile, long millis) {
        projectile.getPersistentDataContainer().set(ARROW_DRAW_MILLIS, PersistentDataType.LONG, Math.max(0L, millis));
    }

    public static long getArrowDrawMillis(Projectile projectile) {
        return projectile.getPersistentDataContainer().getOrDefault(ARROW_DRAW_MILLIS, PersistentDataType.LONG, 0L);
    }

    /** Captures only this plugin's attack data, before delayed child arrows are published. */
    public static ArrowCombatSnapshot snapshotArrowCombat(Projectile projectile) {
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        return new ArrowCombatSnapshot(
                data.get(ELITE_DAMAGE, PersistentDataType.DOUBLE),
                data.get(ARROW_WEAPON_LEVEL, PersistentDataType.DOUBLE),
                data.get(ARROW_WEAPON_MATERIAL, PersistentDataType.STRING),
                data.get(ARROW_SKILL_TYPE, PersistentDataType.STRING),
                data.get(ARROW_SKILL_LEVEL, PersistentDataType.INTEGER),
                data.get(ARROW_CRITICAL, PersistentDataType.BYTE),
                data.get(ARROW_LOUD_STRIKES, PersistentDataType.DOUBLE),
                projectile instanceof org.bukkit.entity.AbstractArrow arrow ? arrow.getDamage() : null);
    }

    public record ArrowCombatSnapshot(Double eliteDamage, Double weaponLevel, String weaponMaterial,
                                      String skillType, Integer skillLevel, Byte critical, Double loudStrikes,
                                      Double nativeDamage) {
        public void applyToSecondary(Projectile projectile, double damageMultiplier) {
            clearArrowCombatData(projectile);
            PersistentDataContainer data = projectile.getPersistentDataContainer();
            if (eliteDamage != null) data.set(ELITE_DAMAGE, PersistentDataType.DOUBLE, eliteDamage);
            if (weaponLevel != null) data.set(ARROW_WEAPON_LEVEL, PersistentDataType.DOUBLE, weaponLevel);
            if (weaponMaterial != null) data.set(ARROW_WEAPON_MATERIAL, PersistentDataType.STRING, weaponMaterial);
            if (skillType != null) data.set(ARROW_SKILL_TYPE, PersistentDataType.STRING, skillType);
            if (skillLevel != null) data.set(ARROW_SKILL_LEVEL, PersistentDataType.INTEGER, skillLevel);
            if (critical != null) data.set(ARROW_CRITICAL, PersistentDataType.BYTE, critical);
            if (loudStrikes != null) data.set(ARROW_LOUD_STRIKES, PersistentDataType.DOUBLE, loudStrikes);
            if (nativeDamage != null && projectile instanceof org.bukkit.entity.AbstractArrow arrow)
                arrow.setDamage(nativeDamage);
            data.set(ARROW_SECONDARY, PersistentDataType.BYTE, (byte) 1);
            setArrowDamageMultiplier(projectile, damageMultiplier);
            setArrowLaunchVelocity(projectile, projectile.getVelocity().length());
        }
    }

    public static void setArrowWeaponMaterial(Projectile projectile, ItemStack weapon) {
        if (weapon == null || weapon.getType().isAir()) projectile.getPersistentDataContainer().remove(ARROW_WEAPON_MATERIAL);
        else projectile.getPersistentDataContainer().set(ARROW_WEAPON_MATERIAL, PersistentDataType.STRING, weapon.getType().name());
    }

    @Nullable
    public static Material getArrowWeaponMaterial(Projectile projectile) {
        String material = projectile.getPersistentDataContainer().get(ARROW_WEAPON_MATERIAL, PersistentDataType.STRING);
        if (material == null) return null;
        try {
            return Material.valueOf(material);
        } catch (IllegalArgumentException unknownMaterial) {
            return null;
        }
    }

    public static void setArrowWeaponLevel(@Nullable Projectile projectile, double level) {
        if (projectile == null) return;
        projectile.getPersistentDataContainer().set(ARROW_WEAPON_LEVEL, PersistentDataType.DOUBLE, level);
    }

    public static double getArrowWeaponLevel(@Nullable Projectile projectile) {
        if (projectile == null) return -1;
        Double val = projectile.getPersistentDataContainer().get(ARROW_WEAPON_LEVEL, PersistentDataType.DOUBLE);
        return val != null ? val : -1;
    }

    public static void setArrowEnchantmentCombat(Projectile projectile, boolean critical, double loudStrikes) {
        if (!Double.isFinite(loudStrikes) || loudStrikes < 0) throw new IllegalArgumentException("Invalid projectile threat");
        projectile.getPersistentDataContainer().set(ARROW_CRITICAL, PersistentDataType.BYTE, (byte) (critical ? 1 : 0));
        projectile.getPersistentDataContainer().set(ARROW_LOUD_STRIKES, PersistentDataType.DOUBLE, loudStrikes);
    }

    public static boolean hasArrowEnchantmentCombat(Projectile projectile) {
        return projectile.getPersistentDataContainer().has(ARROW_CRITICAL, PersistentDataType.BYTE);
    }

    public static boolean getArrowCritical(Projectile projectile) {
        return Byte.valueOf((byte) 1).equals(projectile.getPersistentDataContainer().get(ARROW_CRITICAL, PersistentDataType.BYTE));
    }

    public static double getArrowLoudStrikes(Projectile projectile) {
        Double value = projectile.getPersistentDataContainer().get(ARROW_LOUD_STRIKES, PersistentDataType.DOUBLE);
        return value != null && Double.isFinite(value) && value >= 0 ? value : 0;
    }

    public static void setArrowSkillType(@Nullable Projectile projectile, String skillType) {
        if (projectile == null || skillType == null) return;
        projectile.getPersistentDataContainer().set(ARROW_SKILL_TYPE, PersistentDataType.STRING, skillType);
    }

    @Nullable
    public static String getArrowSkillType(@Nullable Projectile projectile) {
        if (projectile == null) return null;
        return projectile.getPersistentDataContainer().get(ARROW_SKILL_TYPE, PersistentDataType.STRING);
    }

    public static void setArrowSkillLevel(@Nullable Projectile projectile, int level) {
        if (projectile == null) return;
        projectile.getPersistentDataContainer().set(ARROW_SKILL_LEVEL, PersistentDataType.INTEGER, level);
    }

    public static int getArrowSkillLevel(@Nullable Projectile projectile) {
        if (projectile == null) return -1;
        Integer val = projectile.getPersistentDataContainer().get(ARROW_SKILL_LEVEL, PersistentDataType.INTEGER);
        return val != null ? val : -1;
    }

    /**
     * Sets a damage multiplier on a projectile, used by skill-spawned arrows
     * (e.g. Multishot, Arrow Rain) to reduce their damage relative to the formula output.
     *
     * @param projectile The projectile to tag
     * @param multiplier The damage multiplier (e.g. 0.5 for 50% damage)
     */
    public static void setArrowDamageMultiplier(@Nullable Projectile projectile, double multiplier) {
        if (projectile == null) return;
        projectile.getPersistentDataContainer().set(ARROW_DAMAGE_MULTIPLIER, PersistentDataType.DOUBLE, multiplier);
    }

    /**
     * Gets the damage multiplier stored on a projectile.
     *
     * @param projectile The projectile to read
     * @return The stored multiplier, or -1 if not set
     */
    public static double getArrowDamageMultiplier(@Nullable Projectile projectile) {
        if (projectile == null) return -1;
        Double val = projectile.getPersistentDataContainer().get(ARROW_DAMAGE_MULTIPLIER, PersistentDataType.DOUBLE);
        return val != null ? val : -1;
    }

    /**
     * Stores the projectile's velocity magnitude at launch time. The damage formula
     * uses this for the ranged "draw strength" multiplier — arrows decelerate from
     * gravity/drag, so reading {@code projectile.getVelocity()} at impact would
     * silently halve bow damage on long-range shots.
     */
    public static void setArrowLaunchVelocity(@Nullable Projectile projectile, double velocity) {
        if (projectile == null) return;
        projectile.getPersistentDataContainer().set(ARROW_LAUNCH_VELOCITY, PersistentDataType.DOUBLE, velocity);
    }

    /**
     * Reads the launch-time velocity magnitude stored on the projectile, or -1 if
     * not tagged (e.g. arrows fired before this tag existed, or non-player projectiles).
     */
    public static double getArrowLaunchVelocity(@Nullable Projectile projectile) {
        if (projectile == null) return -1;
        Double val = projectile.getPersistentDataContainer().get(ARROW_LAUNCH_VELOCITY, PersistentDataType.DOUBLE);
        return val != null ? val : -1;
    }

    /** Clears launch-time weapon identity from a projectile owned by another combat system. */
    public static void clearArrowCombatData(@Nullable Projectile projectile) {
        if (projectile == null) return;
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        data.remove(ELITE_DAMAGE);
        data.remove(ARROW_WEAPON_LEVEL);
        data.remove(ARROW_SKILL_TYPE);
        data.remove(ARROW_SKILL_LEVEL);
        data.remove(ARROW_DAMAGE_MULTIPLIER);
        data.remove(ARROW_LAUNCH_VELOCITY);
        data.remove(ARROW_WEAPON_MATERIAL);
        data.remove(ARROW_CRITICAL);
        data.remove(ARROW_LOUD_STRIKES);
        data.remove(ARROW_SECONDARY);
        data.remove(ARROW_DRAW_MILLIS);
    }

    public static double getEliteDefenseAttribute(@Nullable ItemStack itemStack) {
        if (itemStack == null) return 0D;
        return getEliteDefenseAttribute(itemStack.getItemMeta());
    }

    /** Same as {@link #getEliteDefenseAttribute(ItemStack)} for a meta the caller already read from the item. */
    public static double getEliteDefenseAttribute(@Nullable ItemMeta itemMeta) {
        if (itemMeta == null) return 0D;
        Double value = getDecimalNumber(itemMeta.getPersistentDataContainer(), ELITE_DEFENSE);
        return value != null ? value : 0D;
    }

    public static void setEliteDefenseAttribute(@Nullable ItemStack itemStack, double defenseValue) {
        if (itemStack == null || itemStack.getItemMeta() == null) return;
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.getPersistentDataContainer().set(ELITE_DEFENSE, PersistentDataType.DOUBLE, defenseValue);
        itemStack.setItemMeta(itemMeta);
    }

    public static int getStoredItemLevel(@Nullable ItemStack itemStack) {
        if (itemStack == null) return -1;
        if (itemStack.getItemMeta() == null) return -1;
        Integer level = getWholeNumber(itemStack.getItemMeta().getPersistentDataContainer(), ELITE_LEVEL);
        return level == null ? -1 : level;
    }

    /**
     * Reads a whole-number tag whatever integral type it was stored as. Some older items carry these keys as a
     * byte or short, and Paper throws instead of returning null when a typed INTEGER read finds another type.
     * That exception used to abort the whole equipment scan and strip every equipment effect from the player.
     */
    @Nullable
    private static Integer getWholeNumber(PersistentDataContainer container, NamespacedKey key) {
        if (container.has(key, PersistentDataType.INTEGER)) return container.get(key, PersistentDataType.INTEGER);
        if (container.has(key, PersistentDataType.BYTE)) return (int) container.get(key, PersistentDataType.BYTE);
        if (container.has(key, PersistentDataType.SHORT)) return (int) container.get(key, PersistentDataType.SHORT);
        if (container.has(key, PersistentDataType.LONG))
            return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, container.get(key, PersistentDataType.LONG)));
        return null;
    }

    /**
     * Reads a numeric tag whatever number type it was stored as. Older items can carry eliteDamage or eliteDefense
     * as a float or a whole number, and Paper throws instead of returning null when a typed DOUBLE read finds another
     * type. For eliteDamage that threw on join and kept the player's equipment from ever being cached.
     */
    @Nullable
    private static Double getDecimalNumber(PersistentDataContainer container, NamespacedKey key) {
        if (container.has(key, PersistentDataType.DOUBLE)) return container.get(key, PersistentDataType.DOUBLE);
        if (container.has(key, PersistentDataType.FLOAT)) return container.get(key, PersistentDataType.FLOAT).doubleValue();
        Integer whole = getWholeNumber(container, key);
        return whole == null ? null : whole.doubleValue();
    }

    public static void setItemLevel(@Nullable ItemStack itemStack, int level) {
        if (itemStack == null || itemStack.getItemMeta() == null) return;
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.getPersistentDataContainer().set(ELITE_LEVEL, PersistentDataType.INTEGER, level);
        itemStack.setItemMeta(itemMeta);
    }

    public static HashMap<NamespacedKey, Integer> getItemEnchantments(@Nullable ItemStack itemStack) {
        HashMap<NamespacedKey, Integer> itemEnchantmentFilenames = new HashMap<>();
        if (itemStack == null || itemStack.getItemMeta() == null) return itemEnchantmentFilenames;
        ItemMeta itemMeta = itemStack.getItemMeta();
        for (Enchantment enchantment : Enchantment.values()) {
            int enchantmentLevel = getEnchantment(itemMeta, enchantment.getKey());
            if (enchantmentLevel > 0)
                itemEnchantmentFilenames.put(enchantment.getKey(), enchantmentLevel);
        }

        com.magmaguy.magmacore.enchantments.EnchantmentItems.inspectCustom(itemMeta).forEach((id, level) ->
                itemEnchantmentFilenames.put(Objects.requireNonNull(NamespacedKey.fromString(id)), level));
        return itemEnchantmentFilenames;
    }

    public static HashMap<EnchantmentsConfigFields, Integer> getItemEnchantmentConfigFields(@Nullable ItemStack itemStack) {
        HashMap<EnchantmentsConfigFields, Integer> itemEnchantmentFilenames = new HashMap<>();
        if (itemStack == null || itemStack.getItemMeta() == null) return itemEnchantmentFilenames;
        ItemMeta itemMeta = itemStack.getItemMeta();
        for (Enchantment enchantment : Enchantment.values()) {
            int enchantmentLevel = getEnchantment(itemMeta, enchantment.getKey());
            if (enchantmentLevel > 0) {
                EnchantmentsConfigFields enchantmentsConfigFields = EnchantmentsConfig.getEnchantment(enchantment);
                if (enchantmentsConfigFields == null) {
                    Logger.warn("Failed to get configuration file for enchantment called " + enchantment.getKey().getKey().toLowerCase(Locale.ROOT) + ".yml");
                    continue;
                }
                itemEnchantmentFilenames.put(enchantmentsConfigFields, enchantmentLevel);
            }
        }

        return itemEnchantmentFilenames;
    }
}
