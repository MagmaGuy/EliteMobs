package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.config.AdventurersGuildConfig;
import com.magmaguy.elitemobs.config.menus.premade.SkillBonusMenuConfig;
import com.magmaguy.elitemobs.items.customenchantments.SoulbindEnchantment;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.SkillXPCalculator;
import com.magmaguy.elitemobs.skills.WeaponIdentityResolver;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.Bukkit;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Provides utility methods for skill-based gear restrictions.
 * The actual restriction enforcement is handled by PlayerItem's equipment update system.
 */
public class GearRestrictionHandler {

    // Track players who have been warned recently to avoid spam
    private static final Set<UUID> recentWarnings = new HashSet<>();
    // The inventory slots of refused gear, by player, until the next tick takes it off.
    private static final Map<UUID, Set<Integer>> refusedSlots = new HashMap<>();

    public static void shutdown() {
        recentWarnings.clear();
        refusedSlots.clear();
    }

    /**
     * Checks if a player can equip an item based on their skill level.
     *
     * @param player    The player trying to equip the item
     * @param itemStack The item being equipped
     * @return true if the player can equip, false if restricted
     */
    public static boolean canEquip(Player player, ItemStack itemStack) {
        return canEquip(itemStack, getRestrictionContext(player, itemStack));
    }

    /** The same check for a caller that already has this item's context. */
    public static boolean canEquip(ItemStack itemStack, RestrictionContext restrictionContext) {
        if (!restrictionContext.enabled()) return true;
        // Login hydration is asynchronous. Allow equipment until the complete snapshot is published
        // instead of treating the temporary absence as skill level 1 and rejecting valid gear.
        if (!restrictionContext.playerDataLoaded()) return true;
        if (itemStack == null || itemStack.getType().isAir()) return true;
        if (!EliteItemManager.isEliteMobsItem(itemStack)) return true;

        // Get the item's level
        int itemLevel = EliteItemManager.getRoundedItemLevel(itemStack);
        if (itemLevel <= 0) return true;

        // Items level 20 or below can be used by anyone - no restriction
        if (itemLevel <= 20) return true;

        // Determine which skill type this item belongs to
        SkillType skillType = restrictionContext.skillType();
        if (skillType == null) return true;

        // Player can equip if their skill level is >= item level
        return restrictionContext.playerSkillLevel() >= itemLevel;
    }

    /**
     * Captures the player state that can change an otherwise unchanged item's eligibility.
     * PlayerItem includes this in its cache key so login hydration, configuration reloads and
     * skill-level changes cannot leave a stale equipment snapshot behind.
     */
    public static RestrictionContext getRestrictionContext(Player player, ItemStack itemStack) {
        // Without the restriction the skill is unused, so it is not resolved.
        return getRestrictionContextForSkill(player, !AdventurersGuildConfig.isSkillBasedGearRestriction()
                || itemStack == null || itemStack.getType().isAir()
                ? null
                : WeaponIdentityResolver.progressionSkillIncludingArmor(itemStack));
    }

    /** The same context for an item whose skill the caller already knows. */
    public static RestrictionContext getRestrictionContextForSkill(Player player, SkillType skillType) {
        if (!AdventurersGuildConfig.isSkillBasedGearRestriction())
            return new RestrictionContext(false, false, null, 0);

        boolean playerDataLoaded = PlayerData.isDataLoaded(player.getUniqueId());
        int playerSkillLevel = playerDataLoaded && skillType != null
                ? SkillXPCalculator.levelFromTotalXP(PlayerData.getSkillXP(player.getUniqueId(), skillType))
                : 0;
        return new RestrictionContext(true, playerDataLoaded, skillType, playerSkillLevel);
    }

    /**
     * Sends the restriction message to a player.
     * Called by PlayerItem when an item is rejected.
     */
    public static void sendRestrictionMessage(Player player, ItemStack itemStack) {
        if (!AdventurersGuildConfig.isSkillBasedGearRestriction()) return;
        if (!PlayerData.isDataLoaded(player.getUniqueId())) return;

        SkillType skillType = WeaponIdentityResolver.progressionSkillIncludingArmor(itemStack);
        if (skillType == null) return;

        // Avoid spamming warnings
        if (recentWarnings.contains(player.getUniqueId())) return;
        recentWarnings.add(player.getUniqueId());

        // Remove from warnings after 2 seconds
        org.bukkit.Bukkit.getScheduler().runTaskLater(
            MetadataHandler.PLUGIN,
            () -> recentWarnings.remove(player.getUniqueId()),
            40L
        );

        int itemLevel = EliteItemManager.getRoundedItemLevel(itemStack);
        long skillXP = PlayerData.getSkillXP(player.getUniqueId(), skillType);
        int playerSkillLevel = SkillXPCalculator.levelFromTotalXP(skillXP);

        String message = AdventurersGuildConfig.getGearRestrictionMessage()
                .replace("$itemLevel", String.valueOf(itemLevel))
                .replace("$skillLevel", String.valueOf(playerSkillLevel))
                .replace("$skillType", SkillBonusMenuConfig.getSkillTypeDisplayName(skillType));

        player.sendMessage(ChatColorConverter.convert(message));
    }

    /**
     * Takes refused gear off in the next tick. Gear is read in the middle of throws, shots and hits, where the server
     * may already work with its own copy of the item. A trident whose slot was emptied during its throw on Paper
     * existed twice: once in the air and once back in the inventory.
     */
    public static void takeOffNextTick(Player player, int slot) {
        if (!MetadataHandler.PLUGIN.isEnabled()) return;
        UUID playerId = player.getUniqueId();
        Set<Integer> slots = refusedSlots.get(playerId);
        if (slots == null) {
            refusedSlots.put(playerId, slots = new HashSet<>());
            Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> takeOff(playerId));
        }
        slots.add(slot);
    }

    private static void takeOff(UUID playerId) {
        Set<Integer> slots = refusedSlots.remove(playerId);
        Player player = Bukkit.getPlayer(playerId);
        // What a player keeps through a death or a logout is read again when they are back.
        if (slots == null || player == null || player.isDead()) return;
        for (int slot : slots) {
            // The item may have been thrown, dropped or stored since, so only what lies there now counts.
            ItemStack item = player.getInventory().getItem(slot);
            if (item == null || item.getType().isAir()) continue;
            if (!SoulbindEnchantment.isValidSoulbindUser(item.getItemMeta(), player)) {
                ItemStack dropped = item.clone();
                item.setAmount(0);
                player.getWorld().dropItem(player.getLocation(), dropped);
            } else if (!canEquip(player, item)) unequip(player, item);
        }
    }

    /**
     * Takes refused gear out of its equipment slot and back into the inventory. Without room for it, the item drops
     * where only this player can pick it up.
     */
    public static void unequip(Player player, ItemStack itemStack) {
        ItemStack returned = itemStack.clone();
        itemStack.setAmount(0);
        PlayerInventory inventory = player.getInventory();
        // Main inventory first, then the hotbar. Never the held slot, where it would be refused again.
        for (int i = 0; i < 36 && !player.isDead(); i++) {
            int slot = (i + 9) % 36;
            if (slot == inventory.getHeldItemSlot()) continue;
            ItemStack current = inventory.getItem(slot);
            if (current != null && !current.getType().isAir()) continue;
            inventory.setItem(slot, returned);
            return;
        }
        Item dropped = player.getWorld().dropItem(player.getLocation(), returned);
        dropped.setOwner(player.getUniqueId());
    }

    public record RestrictionContext(boolean enabled,
                                     boolean playerDataLoaded,
                                     SkillType skillType,
                                     int playerSkillLevel) {
    }
}
