package com.magmaguy.elitemobs.menus;

import org.bukkit.entity.HumanEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.stream.Stream;

public class EliteMenu {
    protected static void validateSlots(int size, Collection<Integer> slots) {
        Set<Integer> occupied = new HashSet<>();
        for (Integer slot : slots)
            if (slot == null || slot < 0 || slot >= size || !occupied.add(slot))
                throw new IllegalArgumentException("Menu slots must be distinct and between 0 and " + (size - 1) + ": " + slots);
    }

    protected record StoreLayout(List<Integer> inputs, int info, int cancel, int confirm) {
        protected StoreLayout {
            inputs = List.copyOf(inputs);
            var slots = new java.util.ArrayList<>(inputs);
            slots.addAll(List.of(info, cancel, confirm));
            validateSlots(54, slots);
        }
    }

    protected record RecipeLayout(int item, int consumable, int output, int itemInfo,
                                  int consumableInfo, int outputInfo, int info, int cancel, int confirm) {
        protected RecipeLayout {
            validateSlots(54, List.of(item, consumable, output, itemInfo, consumableInfo, outputInfo, info, cancel, confirm));
        }
    }


    public static void createEliteMenu(Inventory inventory, Set<Inventory> inventories) {
        inventories.add(inventory);
    }

    /**
     * Closes every viewer that still has one of these menus as its top inventory. Shutdowns call this before they
     * clear a registry: once the registry forgets an inventory its click guard stops cancelling clicks, and the
     * displayed items could be taken out of a menu left open across a reload.
     */
    public static void closeViewers(Collection<Inventory> inventories) {
        for (Inventory inventory : List.copyOf(inventories))
            for (HumanEntity viewer : List.copyOf(inventory.getViewers()))
                if (viewer.getOpenInventory().getTopInventory() == inventory) viewer.closeInventory();
    }

    public static boolean isEliteMenu(InventoryClickEvent event, Set<Inventory> inventories) {
        return inventories.contains(event.getInventory());
    }

    public static boolean isTopMenu(InventoryClickEvent event) {
        if (event.getClickedInventory() == null) return false;
        return event.getClickedInventory().equals(event.getView().getTopInventory());
    }

    public static boolean isBottomMenu(InventoryClickEvent event) {
        return !isTopMenu(event);
    }

    public static void cancel(HumanEntity player, Inventory eliteInventory, Inventory playerInventory, List<Integer> inputSlots) {
        for (int slot : inputSlots) {
            if (eliteInventory.getItem(slot) != null) {
                HashMap<Integer, ItemStack> leftOvers = playerInventory.addItem(eliteInventory.getItem(slot));
                eliteInventory.clear(slot);
                if (!leftOvers.isEmpty())
                    leftOvers.values().forEach(itemStack -> player.getWorld().dropItem(player.getLocation(), itemStack));
            }
        }
    }

    /** The slots of an open menu that hold its player's own items. Empty for every other inventory. */
    private static List<Integer> inputSlots(Inventory menu) {
        return Stream.of(SellMenu.inputSlots(menu), RepairMenu.inputSlots(menu), UnbindMenu.inputSlots(menu),
                EliteScrollMenu.inputSlots(menu), ItemEnchantmentMenu.inputSlots(menu)).flatMap(List::stream).toList();
    }

    /**
     * What a player left in a menu drops with them when they die. Minecraft drops the inventory, then closes the menu,
     * then empties the inventory, so items that a closing menu returns in between are gone.
     */
    public static class DeathEvents implements Listener {
        /**
         * Last, once it is settled that the inventory is lost. A grave plugin may store the drops and then keep the
         * inventory, so items that joined the drops any earlier could end up in both. The price is that they lie on the
         * ground beside a grave. On Paper another plugin can prevent the death.
         */
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDeath(PlayerDeathEvent event) {
            // The closing menu returns them to an inventory that is kept.
            if (event.getKeepInventory()) return;
            Inventory menu = event.getEntity().getOpenInventory().getTopInventory();
            for (int slot : inputSlots(menu)) {
                ItemStack item = menu.getItem(slot);
                if (item == null || item.getType().isAir()) continue;
                event.getDrops().add(item.clone());
                menu.clear(slot);
            }
        }
    }

    public static void moveOneItemUp(int targetSlot, InventoryClickEvent event) {
        if (event.getCurrentItem() == null) return;
        ItemStack newItemStack = event.getCurrentItem().clone();
        newItemStack.setAmount(1);
        event.getView().getTopInventory().setItem(targetSlot, newItemStack);
        event.getCurrentItem().setAmount(event.getCurrentItem().getAmount() - 1);
    }

    public static void moveItemDown(Inventory inventoryToClear, int slotToClear, HumanEntity player) {
        if (inventoryToClear.getItem(slotToClear) == null) return;
        HashMap<Integer, ItemStack> leftovers = player.getInventory().addItem(inventoryToClear.getItem(slotToClear));
        //Items that do not fit in the player's inventory are dropped at their feet
        if (!leftovers.isEmpty())
            leftovers.values().forEach(item -> player.getWorld().dropItem(player.getLocation(), item));
        inventoryToClear.setItem(slotToClear, null);
    }

}
