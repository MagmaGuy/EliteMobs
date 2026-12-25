package com.magmaguy.elitemobs.playerdata;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfig;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.items.GearRestrictionHandler;
import com.magmaguy.elitemobs.items.ItemTagger;
import com.magmaguy.elitemobs.items.customenchantments.*;
import com.magmaguy.elitemobs.items.potioneffects.ElitePotionEffect;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.WeaponIdentityResolver;
import com.magmaguy.elitemobs.utils.BossBarUtil;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;

public class PlayerItem {

    public EquipmentSlot equipmentSlot;
    public Player player;
    // Clone of the last parsed slot contents. Keeping a snapshot instead of Bukkit's live
    // ItemStack reference makes in-place metadata changes visible to isSimilar().
    public ItemStack itemStack = null;
    public int itemTier = 0;
    public ArrayList<ElitePotionEffect> continuousPotionEffects = new ArrayList<>();
    public ArrayList<ElitePotionEffect> onHitPotionEffects = new ArrayList<>();
    public int damageArthropodsLevel = 0;
    public int damageUndeadLevel = 0;
    public int thornsLevel = 0;
    // Sharpness plus Power levels on this item, the integer input of class ability gear scaling.
    public int damageEnchantmentLevels = 0;
    private double critChance = 0;
    private double hunterChance = 0;
    private double eliteDamageReduction = 0;
    private double protectionProjectile = 0;
    private double eliteDamage = 0;
    private double eliteEnchantmentDamage = 0;
    private double blastProtection = 0;
    private double loudStrikesBonus = 0;

    private boolean displayingAsBroken = false;
    private ItemRuntimeContext itemRuntimeContext = null;
    private SkillSource skillSource = SkillSource.UNREAD;
    private SkillType materialSkill = null;

    /**
     * Stores an instance of the custom EliteMobs values of what a player is wearing. This is used to reduce the amount
     * of checks done by EliteMobs during combat and for passive potion effect applications. It should (largely) only update
     * when necessary.
     *
     * @param itemStack     ItemStack in the equipment slot. Does not update.
     * @param equipmentSlot Player's equipment slot. This is used to quickly access weapons and armor for the combat system. Updates when the ItemStack changes.
     * @param player        Player associated to the gear. Does not update.
     */
    public PlayerItem(ItemStack itemStack, EquipmentSlot equipmentSlot, Player player) {
        this.equipmentSlot = equipmentSlot; //equipment slot never updates
        this.player = player;
        fullUpdate(itemStack);
    }

    private boolean fullUpdate(ItemStack itemStack) {
        boolean itemIsEmpty = itemStack == null || itemStack.getType().isAir() || itemStack.getAmount() <= 0;
        boolean cachedItemIsEmpty = this.itemStack == null || this.itemStack.getType().isAir();

        // Case where the slot is empty. The broken-item branch below empties the cache
        // while the live slot still holds the broken item, so unequipping must be
        // detected on the live slot alone — consulting the cache first swallowed the
        // transition and left the broken-item boss bar up forever.
        if (itemIsEmpty) {
            if (displayingAsBroken) {
                BossBarUtil.HideBrokenItemBossBar(equipmentSlot, player);
                displayingAsBroken = false;
            }
            if (cachedItemIsEmpty) return false;
            return fillNullItem();
        }

        // Resolving the skill copies the item's whole meta on a server whose items cannot be read in place. This runs
        // for all six slots several times per hit, so an unchanged item keeps the skill its material gave it.
        boolean sameItem = !cachedItemIsEmpty && itemStack.isSimilar(this.itemStack);
        if (!sameItem) skillSource = SkillSource.UNREAD;
        GearRestrictionHandler.RestrictionContext restrictionContext = skillSource == SkillSource.MATERIAL
                ? GearRestrictionHandler.getRestrictionContextForSkill(player, materialSkill)
                : GearRestrictionHandler.getRestrictionContext(player, itemStack);
        // Read on the first unchanged pass, so gear that wears down with every hit does not pay for it.
        if (sameItem && skillSource == SkillSource.UNREAD && restrictionContext.enabled()) {
            skillSource = WeaponIdentityResolver.hasFmmItemId(itemStack) ? SkillSource.FMM : SkillSource.MATERIAL;
            materialSkill = restrictionContext.skillType();
        }
        ItemRuntimeContext currentRuntimeContext = ItemRuntimeContext.capture(player, restrictionContext);

        // The old optimization stored Bukkit's mutable ItemStack reference, so prestige and other
        // in-place metadata edits compared the item with itself and were missed. The cached stack is
        // now a clone, and runtime state that can affect the parsed result is part of the cache key.
        if (sameItem && currentRuntimeContext.equals(itemRuntimeContext))
            return false;

        if (EliteItemManager.isOnLastDamage(itemStack)) {
            if (!displayingAsBroken) {
                BossBarUtil.DisplayBrokenItemBossBar(equipmentSlot, player, ItemSettingsConfig.getNoItemDurabilityMessage().replace("$item", !itemStack.getItemMeta().hasDisplayName() ? itemStack.getType().toString() : itemStack.getItemMeta().getDisplayName()));
                displayingAsBroken = true;
            }
//            player.sendMessage(ChatColorConverter.convert(ItemSettingsConfig.getNoItemDurabilityMessage().replace(
//                    "$item", !itemStack.getItemMeta().hasDisplayName() ? itemStack.getType().toString() : itemStack.getItemMeta().getDisplayName())));
            return fillNullItem();
        }

        if (displayingAsBroken) {
            BossBarUtil.HideBrokenItemBossBar(equipmentSlot, player);
            displayingAsBroken = false;
        }

        // Refused gear counts for nothing from here on. It leaves its slot in the next tick, never while it is read.
        if (currentRuntimeContext.soulbindEnabled()
                && !SoulbindEnchantment.isValidSoulbindUser(itemStack.getItemMeta(), player)) {
            GearRestrictionHandler.takeOffNextTick(player, inventorySlot());
            return fillNullItem();
        }

        // Skill-based gear restriction check
        if (!GearRestrictionHandler.canEquip(itemStack, restrictionContext)) {
            GearRestrictionHandler.sendRestrictionMessage(player, itemStack);
            GearRestrictionHandler.takeOffNextTick(player, inventorySlot());
            return fillNullItem();
        }

        //Neither offhand nor armor contribute to baseline damage outside of the enchants, so we reset the damage before anything
        this.eliteDamage = 0;
        this.eliteEnchantmentDamage = 0;

        //case when the item changed during runtime to another valid ItemStack
        if (equipmentSlot.equals(EquipmentSlot.MAINHAND)) {
            this.itemTier = rawWeaponTier(itemStack);
            this.eliteDamage = EliteItemManager.getEliteDamageFromEliteAttributes(itemStack);
        } else
            this.itemTier = (int) Math.round(EliteItemManager.getArmorLevel(itemStack));

        //Level sync for instanced dungeons - limits the max level of the item
        if (currentRuntimeContext.dungeonLevelSync() > 0) {
            if (itemTier > currentRuntimeContext.dungeonLevelSync()) {
                itemTier = currentRuntimeContext.dungeonLevelSync();
                if (equipmentSlot.equals(EquipmentSlot.MAINHAND))
                    this.eliteDamage = EliteItemManager.calculateEliteBonus(itemStack, itemTier);
            }
        }

        this.continuousPotionEffects = ItemTagger.getPotionEffects(itemStack.getItemMeta(), ItemTagger.continuousPotionEffectKey);
        this.onHitPotionEffects = ItemTagger.getPotionEffects(itemStack.getItemMeta(), ItemTagger.onHitPotionEffectKey);

        // Enchantments contribute only while this item is directly equipped or held.
        this.eliteDamageReduction = EliteItemManager.getEliteDefense(itemStack) + EliteItemManager.getBonusEliteDefense(itemStack);
        this.protectionProjectile = ItemTagger.getEnchantment(itemStack.getItemMeta(), Enchantment.PROJECTILE_PROTECTION.getKey());
        this.blastProtection = ItemTagger.getEnchantment(itemStack.getItemMeta(), Enchantment.BLAST_PROTECTION.getKey());
        this.damageArthropodsLevel = ItemTagger.getEnchantment(itemStack.getItemMeta(), Enchantment.BANE_OF_ARTHROPODS.getKey());
        this.damageUndeadLevel = ItemTagger.getEnchantment(itemStack.getItemMeta(), Enchantment.SMITE.getKey());
        this.critChance = com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.contribution(itemStack,
                com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.CRITICAL_CHANCE, player.getUniqueId(), sharedSlot());
        this.hunterChance = com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.contribution(itemStack,
                com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.HUNTER_BONUS, player.getUniqueId(), sharedSlot());
        this.thornsLevel = ItemTagger.getEnchantment(itemStack.getItemMeta(), Enchantment.THORNS.getKey());
        this.loudStrikesBonus = readLoudStrikesBonus(itemStack, sharedSlot(), player.getUniqueId());
        eliteEnchantmentDamage = EliteItemManager.getEliteDamageFromEnchantments(itemStack);
        this.damageEnchantmentLevels = EliteItemManager.getDamageEnchantmentLevels(itemStack);

        this.itemStack = itemStack.clone();
        this.itemRuntimeContext = currentRuntimeContext;

        return true;

    }

    private static int rawWeaponTier(ItemStack item) {
        return (int) Math.round(EliteItemManager.getWeaponLevel(item));
    }

    /** Detached launch-time level after the caller has checked equipment eligibility. */
    public static int readWeaponTier(Player player, ItemStack item) {
        int tier = rawWeaponTier(item);
        int sync = PlayerData.getMatchInstance(player) instanceof DungeonInstance dungeon ? dungeon.getLevelSync() : 0;
        return sync > 0 ? Math.min(tier, sync) : tier;
    }

    private boolean fillNullItem() {
        itemStack = null;
        itemTier = 0;
        continuousPotionEffects = new ArrayList<>();
        onHitPotionEffects = new ArrayList<>();
        damageArthropodsLevel = 0;
        damageUndeadLevel = 0;
        thornsLevel = 0;
        damageEnchantmentLevels = 0;
        critChance = 0;
        hunterChance = 0;
        eliteDamageReduction = 0;
        protectionProjectile = 0;
        eliteDamage = 0;
        eliteEnchantmentDamage = 0;
        blastProtection = 0;
        loudStrikesBonus = 0;
        itemRuntimeContext = null;
        return true;
    }

    public int getTier(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.itemTier;
    }

    public double getEliteDamage(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.eliteDamage;
    }

    public double getEliteEnchantmentDamage(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.eliteEnchantmentDamage;
    }

    public double getEliteDefense(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.eliteDamageReduction;
    }

    public double getProtectionProjectile(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.protectionProjectile;
    }

    public double getBlastProtection(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.blastProtection;
    }

    public ArrayList<ElitePotionEffect> getContinuousPotionEffects(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.continuousPotionEffects;
    }

    public ArrayList<ElitePotionEffect> getOnHitPotionEffects(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.onHitPotionEffects;
    }

    public int getDamageArthropodsLevel(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.damageArthropodsLevel;
    }

    public int getDamageUndeadLevel(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.damageUndeadLevel;
    }

    public int getDamageEnchantmentLevels(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.damageEnchantmentLevels;
    }

    public int getThornsLevel(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.thornsLevel;
    }

    public double getCritChance(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.critChance;
    }

    public double getHunterChance(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.hunterChance;
    }

    public double getLoudStrikesBonus(ItemStack itemStack, boolean update) {
        if (update) fullUpdate(itemStack);
        return this.loudStrikesBonus;
    }

    /** The same per-item contribution is used for active gear and captured attack equipment. */
    public static double readLoudStrikesBonus(ItemStack item,
            com.magmaguy.magmacore.enchantments.EnchantmentDefinition.Slot slot, java.util.UUID actor) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta() || EliteItemManager.isOnLastDamage(item)) return 0;
        return com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.contribution(item,
                com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.THREAT_BONUS, actor, slot);
    }

    /** Where this gear lies in the player's inventory right now. */
    private int inventorySlot() {
        return switch (equipmentSlot) {
            case MAINHAND -> player.getInventory().getHeldItemSlot();
            case BOOTS -> 36;
            case LEGGINGS -> 37;
            case CHESTPLATE -> 38;
            case HELMET -> 39;
            case OFFHAND -> 40;
        };
    }

    private com.magmaguy.magmacore.enchantments.EnchantmentDefinition.Slot sharedSlot() {
        return com.magmaguy.magmacore.enchantments.EnchantmentDefinition.Slot.valueOf(switch (equipmentSlot) {
            case HELMET -> "HEAD";
            case CHESTPLATE -> "CHEST";
            case LEGGINGS -> "LEGS";
            case BOOTS -> "FEET";
            default -> equipmentSlot.name();
        });
    }

    public enum EquipmentSlot {
        HELMET,
        CHESTPLATE,
        LEGGINGS,
        BOOTS,
        MAINHAND,
        OFFHAND
    }

    /** What decides the cached item's skill. FMM's answer also depends on what it has loaded, so it is asked every time. */
    private enum SkillSource {
        UNREAD,
        MATERIAL,
        FMM
    }

    private record ItemRuntimeContext(GearRestrictionHandler.RestrictionContext restrictionContext,
                                      boolean soulbindEnabled,
                                      int dungeonLevelSync, long enchantmentRevision, long potionRevision) {

        private static ItemRuntimeContext capture(Player player,
                                                  GearRestrictionHandler.RestrictionContext restrictionContext) {
            int dungeonLevelSync = PlayerData.getMatchInstance(player) instanceof DungeonInstance dungeonInstance
                    ? dungeonInstance.getLevelSync()
                    : 0;
            return new ItemRuntimeContext(
                    restrictionContext,
                    EnchantmentsConfig.getEnchantment(SoulbindEnchantment.key + ".yml").isEnabled(),
                    dungeonLevelSync, com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.revision(),
                    com.magmaguy.elitemobs.config.potioneffects.PotionEffectsConfig.revision());
        }
    }

}
