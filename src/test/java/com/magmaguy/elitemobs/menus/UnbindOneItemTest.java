package com.magmaguy.elitemobs.menus;

import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.menus.premade.UnbinderMenuConfig;
import com.magmaguy.elitemobs.items.ItemConsumables;
import org.bukkit.Material;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UnbindOneItemTest {
    @AfterEach void close() {
        UnbindMenu.inventories.clear();
        MockBukkit.unmock();
    }

    private static ItemStack button() {
        var button = new ItemStack(Material.STONE);
        var meta = button.getItemMeta();
        meta.setLore(java.util.List.of("text"));
        button.setItemMeta(meta);
        return button;
    }

    @Test void oneScrollTakesOneItemOfAStack() {
        var player = MockBukkit.mock().addPlayer();
        try (var config = mockStatic(UnbinderMenuConfig.class, answer -> answer.getMethod().getReturnType() == ItemStack.class
                ? button() : RETURNS_DEFAULTS.answer(answer));
             var defaults = mockStatic(DefaultConfig.class);
             var elites = mockStatic(EliteItemManager.class);
             var consumables = mockStatic(ItemConsumables.class)) {
            config.when(UnbinderMenuConfig::getShopName).thenReturn("Unbinder");
            config.when(UnbinderMenuConfig::getEliteItemInputSlot).thenReturn(1);
            config.when(UnbinderMenuConfig::getEliteUnbindInputSlot).thenReturn(2);
            config.when(UnbinderMenuConfig::getOutputSlot).thenReturn(3);
            config.when(UnbinderMenuConfig::getEliteItemInputInformationSlot).thenReturn(4);
            config.when(UnbinderMenuConfig::getUnbindScrollInputInformationSlot).thenReturn(5);
            config.when(UnbinderMenuConfig::getOutputInformationSlot).thenReturn(6);
            config.when(UnbinderMenuConfig::getInfoSlot).thenReturn(7);
            config.when(UnbinderMenuConfig::getCancelSlot).thenReturn(8);
            config.when(UnbinderMenuConfig::getConfirmSlot).thenReturn(9);
            elites.when(() -> EliteItemManager.isEliteMobsItem(any())).thenReturn(true);

            new UnbindMenu().constructUnbinderMenu(player);
            var menu = UnbindMenu.inventories.iterator().next();
            // Every item's metadata is Damageable on a server, in MockBukkit only that of tools.
            var stack = new ItemStack(Material.IRON_SWORD, 64);
            var view = mock(InventoryView.class);
            when(view.getTopInventory()).thenReturn(menu);
            var click = mock(InventoryClickEvent.class);
            when(click.getInventory()).thenReturn(menu);
            when(click.getView()).thenReturn(view);
            when(click.getClickedInventory()).thenReturn(player.getInventory());
            when(click.getWhoClicked()).thenReturn(player);
            when(click.getCurrentItem()).thenReturn(stack);
            new UnbindMenu.UnbinderMenuEvents().onInteract(click);

            assertEquals(1, menu.getItem(1).getAmount());
            assertEquals(63, stack.getAmount());
        }
    }
}
