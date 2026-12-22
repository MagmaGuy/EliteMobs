package com.magmaguy.elitemobs.collateralminecraftchanges;

import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.items.ItemTagger;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class AlternativeDurabilityLoss implements Listener {

    //these values are percentual
    private static double durabilityLoss(ItemStack itemStack) {
        boolean isWeaponMaterial = EliteItemManager.isWeapon(itemStack);
        int maxDurability = com.magmaguy.elitemobs.items.ItemDurability.maximum(itemStack) > (isWeaponMaterial ? 2000 : 1000) ? (isWeaponMaterial ? 2000 : 1000) : com.magmaguy.elitemobs.items.ItemDurability.maximum(itemStack);
        double baseModifier = isWeaponMaterial ? 2000 : 1000;
        double durabilityLoss = ((baseModifier - maxDurability) / baseModifier) * ItemSettingsConfig.getEliteDurabilityMultiplier();
        double durabilityLevel = 1 + (ItemTagger.getEnchantment(itemStack.getItemMeta(), Enchantment.UNBREAKING.getKey()) / 4d);
        double defaultMultiplier = 0.5; //just tweaking defaults
        return durabilityLoss / durabilityLevel * defaultMultiplier;
    }

    private static boolean isOnLastDamage(ItemStack itemStack) {
        if (itemStack == null) return false;
        if (!itemStack.hasItemMeta()) return false;
        if (!ItemTagger.isEliteItem(itemStack)) return false;
        if (!(itemStack.getItemMeta() instanceof Damageable)) return false;
        if (com.magmaguy.elitemobs.items.ItemDurability.maximum(itemStack) == 0) return false;
        return ((Damageable) itemStack.getItemMeta()).getDamage() + 1 >= com.magmaguy.elitemobs.items.ItemDurability.maximum(itemStack);
    }

    public static void doDurabilityLoss(Player player) {
        if (!ItemSettingsConfig.isEliteDurability()) return;
        List<ItemStack> itemsList = new ArrayList<>(Arrays.stream(player.getInventory().getArmorContents()).toList());
        itemsList.add(player.getInventory().getItemInMainHand());
        itemsList.add(player.getInventory().getItemInOffHand());

        for (ItemStack itemStack : itemsList) {
            com.magmaguy.elitemobs.items.ItemDurability.prepareMagicWeapon(itemStack);
            if (itemStack != null &&
                    com.magmaguy.elitemobs.items.ItemDurability.maximum(itemStack) != 0 &&
                    EliteItemManager.isEliteMobsItem(itemStack) &&
                    itemStack.getItemMeta() instanceof Damageable damageable) {
                int maxDurability = com.magmaguy.elitemobs.items.ItemDurability.maximum(itemStack);
                int durabilityLoss = (int) (maxDurability * durabilityLoss(itemStack));
                int currentDurability = damageable.getDamage();
                int newDurability = currentDurability + durabilityLoss;
                if (newDurability >= maxDurability) {
                    if (!ItemSettingsConfig.isPreventEliteItemsFromBreaking()) {
                        itemStack.setAmount(0);
                        continue;
                    }
                    newDurability = maxDurability - 1;
                }
                damageable.setDamage(newDurability);
                itemStack.setItemMeta(damageable);
            }
        }
    }

    /**
     * Whether an item takes no wear from use because elite gear only loses durability on death. Shields have no
     * elite level, so neither the armor nor the weapon check recognizes them.
     */
    public static boolean wearsOnlyOnDeath(ItemStack itemStack) {
        return ItemSettingsConfig.isEliteDurability()
                && EliteItemManager.isEliteMobsItem(itemStack)
                && (itemStack.getType() == Material.SHIELD
                || EliteItemManager.isArmor(itemStack) || EliteItemManager.isWeapon(itemStack));
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onDurabilityLoss(PlayerItemDamageEvent event) {
        if (wearsOnlyOnDeath(event.getItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        doDurabilityLoss(event.getEntity());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerShoot(EntityShootBowEvent event) {
        if (!EliteItemManager.isEliteMobsItem(event.getBow())) return;
        if (isOnLastDamage(event.getBow())) event.setCancelled(true);
    }

}
