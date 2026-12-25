package com.magmaguy.elitemobs.menus;

import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.menus.premade.EliteScrollMenuConfig;
import com.magmaguy.elitemobs.items.EliteScroll;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class EliteScrollMenu extends EliteMenu {

    public EliteScrollMenu(Player player) {
        String name = EliteScrollMenuConfig.getMenuName();
        if (DefaultConfig.useResourcePackModels())
            name = ChatColor.WHITE + "\uDB83\uDEF1\uDB83\uDE01\uDB83\uDEF5           " + name;
        Inventory inventory = Bukkit.createInventory(player, 54, name);

        inventory.setItem(EliteScrollMenuConfig.getInfoSlot(), EliteScrollMenuConfig.getInfoButton());
        inventory.setItem(EliteScrollMenuConfig.getNonEliteItemInfoSlot(), EliteScrollMenuConfig.getNonEliteItemInfoButton());
        inventory.setItem(EliteScrollMenuConfig.getEliteScrollItemInfoSlot(), EliteScrollMenuConfig.getEliteScrollItemInfoButton());
        inventory.setItem(EliteScrollMenuConfig.getOutputInfoSlot(), EliteScrollMenuConfig.getOutputInfoButton());
        inventory.setItem(EliteScrollMenuConfig.getCancelSlot(), EliteScrollMenuConfig.getCancelButton());
        inventory.setItem(EliteScrollMenuConfig.getConfirmSlot(), EliteScrollMenuConfig.getConfirmButton());

        player.openInventory(inventory);
        EliteScrollMenuEvents.menus.add(inventory);
    }

    static List<Integer> inputSlots(Inventory inventory) {
        return EliteScrollMenuEvents.menus.contains(inventory)
                ? List.of(EliteScrollMenuConfig.getEliteScrollItemSlot(), EliteScrollMenuConfig.getNonEliteItemSlot())
                : List.of();
    }

    private static void updateMenu(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getItem(EliteScrollMenuConfig.getEliteScrollItemSlot()) == null ||
                event.getView().getTopInventory().getItem(EliteScrollMenuConfig.getNonEliteItemSlot()) == null) {
            event.getView().getTopInventory().setItem(EliteScrollMenuConfig.getOutputSlot(), null);
           return;
        }
        event.getView().getTopInventory().setItem(EliteScrollMenuConfig.getOutputSlot(),
                EliteScroll.convertVanillaItem(
                        event.getView().getTopInventory().getItem(EliteScrollMenuConfig.getNonEliteItemSlot()),
                        event.getView().getTopInventory().getItem(EliteScrollMenuConfig.getEliteScrollItemSlot()),
                        (Player) event.getWhoClicked()));
    }

    public static class EliteScrollMenuEvents implements Listener {
        private static final Set<Inventory> menus = new HashSet<>();

        public static void shutdown() {
            // onClose is already unregistered here, so hand the inputs back the way it would, then close.
            for (Inventory inventory : List.copyOf(menus)) {
                menus.remove(inventory);
                for (HumanEntity viewer : List.copyOf(inventory.getViewers())) {
                    if (viewer.getOpenInventory().getTopInventory() != inventory) continue;
                    EliteMenu.cancel(viewer, inventory, viewer.getInventory(),
                            new ArrayList<>(List.of(EliteScrollMenuConfig.getEliteScrollItemSlot(), EliteScrollMenuConfig.getNonEliteItemSlot())));
                    viewer.closeInventory();
                }
            }
            menus.clear();
        }

        @EventHandler
        public void onInventoryInteract(InventoryClickEvent event) {
            if (!EliteMenu.isEliteMenu(event, menus)) return;
            event.setCancelled(true);
            if (!SharedShopElements.itemNullPointerPrevention(event)) return;

            if (isTopMenu(event)) {
                handleTopInventory(event);
            } else {
                handleBottomInventory(event);
            }

            updateMenu(event);
        }

        private void handleTopInventory(InventoryClickEvent event) {
            int clickedSlot = event.getSlot();

            if (clickedSlot == EliteScrollMenuConfig.getCancelSlot()) cancel(event);
            else if (clickedSlot == EliteScrollMenuConfig.getConfirmSlot()) confirm(event);
            else if (clickedSlot == EliteScrollMenuConfig.getEliteScrollItemSlot() ||
                    clickedSlot == EliteScrollMenuConfig.getNonEliteItemSlot()) {
                moveItemDown(event.getView().getTopInventory(), clickedSlot, event.getWhoClicked());
                event.getView().getTopInventory().clear(clickedSlot);
            }
        }

        private void handleBottomInventory(InventoryClickEvent event) {
            if (EliteScroll.isEliteScroll(event.getCurrentItem())) {
                if (!EliteScroll.canUseScroll((Player) event.getWhoClicked(), event.getCurrentItem())) {
                    event.getWhoClicked().sendMessage(ChatColorConverter.convert(EliteScrollMenuConfig.getScrollNotOwnedMessage()));
                    return;
                }
                if (event.getView().getTopInventory().getItem(EliteScrollMenuConfig.getEliteScrollItemSlot()) == null)
                    moveOneItemUp(EliteScrollMenuConfig.getEliteScrollItemSlot(), event);
            } else if (!EliteItemManager.isEliteMobsItem(event.getCurrentItem())) {
                if (event.getView().getTopInventory().getItem(EliteScrollMenuConfig.getNonEliteItemSlot()) == null)
                    moveOneItemUp(EliteScrollMenuConfig.getNonEliteItemSlot(), event);
            }
        }

        private void confirm(InventoryClickEvent event) {
            // Rebuild from the current inputs and actor; a cached preview is not authorization.
            updateMenu(event);
            if (event.getView().getTopInventory().getItem(EliteScrollMenuConfig.getOutputSlot()) == null) return;
            moveItemDown(event.getView().getTopInventory(), EliteScrollMenuConfig.getOutputSlot(), event.getWhoClicked());
            event.getView().getTopInventory().clear();
            event.getWhoClicked().closeInventory();
        }

        private void cancel(InventoryClickEvent event) {
            event.getWhoClicked().closeInventory();
        }

        @EventHandler
        public void onInventoryDrag(InventoryDragEvent event) {
            if (!menus.contains(event.getView().getTopInventory())) return;
            int topSize = event.getView().getTopInventory().getSize();
            if (event.getRawSlots().stream().anyMatch(slot -> slot < topSize)) event.setCancelled(true);
        }

        @EventHandler
        public void onClose(InventoryCloseEvent event) {
            if (menus.contains(event.getInventory())) {
                menus.remove(event.getInventory());
                EliteMenu.cancel(event.getPlayer(), event.getView().getTopInventory(), event.getView().getBottomInventory(),
                        new ArrayList<>(List.of(EliteScrollMenuConfig.getEliteScrollItemSlot(), EliteScrollMenuConfig.getNonEliteItemSlot())));
            }
        }

    }
}
