package com.magmaguy.elitemobs.menus;

import com.magmaguy.magmacore.util.Logger;

import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.EconomySettingsConfig;
import com.magmaguy.elitemobs.config.SpecialItemSystemsConfig;
import com.magmaguy.elitemobs.config.menus.premade.ItemEnchantmentMenuConfig;
import com.magmaguy.elitemobs.economy.EconomyHandler;
import com.magmaguy.elitemobs.items.ItemDisplayNames;
import com.magmaguy.elitemobs.instanced.dungeons.EnchantmentDungeonInstance;
import com.magmaguy.elitemobs.items.ItemTagger;
import com.magmaguy.elitemobs.items.ShareItem;
import com.magmaguy.elitemobs.items.upgradesystem.EliteEnchantmentItems;
import com.magmaguy.elitemobs.items.upgradesystem.UpgradeSystem;
import com.magmaguy.elitemobs.items.upgradesystem.EnchantmentAcquisition;
import com.magmaguy.elitemobs.items.upgradesystem.EnchantmentProgression;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.Round;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class ItemEnchantmentMenu extends EliteMenu {

    // Read on every use so /em reload applies edits to item_enchantment_menu.yml; open menus are closed on reload.
    private static String menuName() {
        return ItemEnchantmentMenuConfig.getMenuName();
    }

    private static int cancelSlot() {
        return ItemEnchantmentMenuConfig.getCancelSlot();
    }

    private static ItemStack cancelButton() {
        return ItemEnchantmentMenuConfig.getCancelButton();
    }

    private static int confirmSlot() {
        return ItemEnchantmentMenuConfig.getConfirmSlot();
    }

    private static ItemStack confirmButton() {
        return ItemEnchantmentMenuConfig.getConfirmButton();
    }

    private static int infoSlot() {
        return ItemEnchantmentMenuConfig.getInfoSlot();
    }

    private static ItemStack infoButton() {
        return ItemEnchantmentMenuConfig.getInfoButton();
    }

    private static int itemSlot() {
        return ItemEnchantmentMenuConfig.getItemSlot();
    }

    private static int enchantedBookSlot() {
        return ItemEnchantmentMenuConfig.getEnchantedBookSlot();
    }

    private static int itemInfoSlot() {
        return ItemEnchantmentMenuConfig.getItemInfoSlot();
    }

    private static ItemStack itemInfoItemButton() {
        return ItemEnchantmentMenuConfig.getItemInfoButton();
    }

    private static int enchantedBookInfoSlot() {
        return ItemEnchantmentMenuConfig.getEnchantedBookInfoSlot();
    }

    private static ItemStack enchantedBookInfoButton() {
        return ItemEnchantmentMenuConfig.getEnchantedBookInfoButton();
    }

    private static List<String> confirmButtonLore() {
        return confirmButton().getItemMeta().getLore();
    }

    private static int luckyTicketSlot() {
        return ItemEnchantmentMenuConfig.getLuckyTicketSlot();
    }

    private static int luckyTicketInfoSlot() {
        return ItemEnchantmentMenuConfig.getLuckyTicketInfoSlot();
    }

    private static ItemStack luckyTicketInfoButton() {
        return ItemEnchantmentMenuConfig.getLuckyTicketInfoButton();
    }

    public ItemEnchantmentMenu(Player player) {
        String name = menuName();
        if (DefaultConfig.useResourcePackModels())
            name = ChatColor.WHITE + "\uDB83\uDEF1\uDB83\uDE01\uDB83\uDEF5           " + menuName();
        Inventory inventory = Bukkit.createInventory(player, 54, name);
        ItemEnchantMenuEvents.menus.add(inventory);

        inventory.setItem(infoSlot(), infoButton());
        inventory.setItem(enchantedBookInfoSlot(), enchantedBookInfoButton());
        inventory.setItem(itemInfoSlot(), itemInfoItemButton());
        inventory.setItem(cancelSlot(), cancelButton());
        inventory.setItem(confirmSlot(), confirmButton());
        inventory.setItem(luckyTicketInfoSlot(), luckyTicketInfoButton());

        updateConfirmButton(inventory);

        player.openInventory(inventory);
    }

    static List<Integer> inputSlots(Inventory inventory) {
        return ItemEnchantMenuEvents.menus.contains(inventory)
                ? List.of(itemSlot(), enchantedBookSlot(), luckyTicketSlot())
                : List.of();
    }

    private static void updateConfirmButton(Inventory inventory) {
        ItemStack newButton = confirmButton().clone();
        ItemMeta itemMeta = newButton.getItemMeta();
        List<String> newLore = new ArrayList<>();
        try {
            var item = inventory.getItem(itemSlot());
            var quote = EnchantmentProgression.quote(item, inventory.getItem(luckyTicketSlot()) != null);
            for (String string : confirmButtonLore())
                newLore.add(string
                        .replace("$price", EconomyHandler.formatCurrency(item == null ? 0 : quote.price()))
                        .replace("$currencyName", EconomySettingsConfig.getCurrencyName())
                        .replace("$successChance", Double.toString(Round.twoDecimalPlaces(quote.success() * 100)))
                        .replace("$criticalFailureChance", Double.toString(Round.twoDecimalPlaces(quote.criticalFailure() * 100)))
                        .replace("$challengeChance", Double.toString(Round.twoDecimalPlaces(quote.challenge() * 100)))
                        .replace("$failureChance", Double.toString(Round.twoDecimalPlaces(quote.failure() * 100))));
        } catch (RuntimeException invalid) {
            newLore.add(ItemEnchantmentMenuConfig.getInvalidSettingsLore());
        }
        itemMeta.setLore(newLore);
        newButton.setItemMeta(itemMeta);
        inventory.setItem(confirmSlot(), newButton);
    }

    public static void broadcastEnchantmentMessage(ItemStack upgradedItem, Player upgradingPlayer, String message) {
        if (SpecialItemSystemsConfig.isAnnounceImportantEnchantments() && EnchantmentProgression.weight(upgradedItem) > 10)
            if (!message.contains("$itemName"))
                Bukkit.getOnlinePlayers().forEach(player -> player.spigot().sendMessage(
                        ChatMessageType.CHAT, TextComponent.fromLegacyText(
                                ChatColorConverter.convert(message.replace("$playerName", upgradingPlayer.getName()).replace("$player", upgradingPlayer.getDisplayName())))));
            else {
                TextComponent itemName = ShareItem.hoverableItemTextComponent(upgradedItem);
                // The limit keeps an empty second part when the message ends with the item name.
                String[] text = message.split("\\$itemName", 2);
                BaseComponent[] baseComponent1 = TextComponent.fromLegacyText(ChatColorConverter.convert(text[0].replace("$playerName", upgradingPlayer.getName()).replace("$player", upgradingPlayer.getDisplayName())));
                BaseComponent[] baseComponent2 = TextComponent.fromLegacyText(ChatColorConverter.convert(text[1].replace("$playerName", upgradingPlayer.getName()).replace("$player", upgradingPlayer.getDisplayName())));

                ComponentBuilder componentBuilder = new ComponentBuilder();
                componentBuilder.append(baseComponent1);
                componentBuilder.append(itemName);
                componentBuilder.append(baseComponent2);

                Bukkit.getOnlinePlayers().forEach(player -> player.spigot().sendMessage(ChatMessageType.CHAT, componentBuilder.create()));
            }
    }

    private enum Chance {
        SUCCESS,
        CHALLENGE,
        FAILURE,
        CRITICAL_FAILURE
    }

    public static class ItemEnchantMenuEvents implements Listener {
        private static final Set<Inventory> menus = new HashSet<>();
        private static final Set<Inventory> processing = new HashSet<>();
        private final java.util.function.DoubleSupplier outcomeRandom;

        public ItemEnchantMenuEvents() {
            this(() -> ThreadLocalRandom.current().nextDouble());
        }

        ItemEnchantMenuEvents(java.util.function.DoubleSupplier outcomeRandom) {
            this.outcomeRandom = Objects.requireNonNull(outcomeRandom);
        }

        public static void shutdown() {
            for (Inventory inventory : new ArrayList<>(menus)) {
                menus.remove(inventory);
                for (var viewer : new ArrayList<>(inventory.getViewers())) {
                    EliteMenu.cancel(viewer, inventory, viewer.getInventory(), List.of(itemSlot(), enchantedBookSlot(), luckyTicketSlot()));
                    viewer.closeInventory();
                }
            }
            menus.clear();
            processing.clear();
        }

        @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
        public void onInventoryInteract(InventoryClickEvent event) {
            if (!EliteMenu.isEliteMenu(event, menus)) return;
            event.setCancelled(true);
            if (processing.contains(event.getView().getTopInventory())) return;
            if (!SharedShopElements.itemNullPointerPrevention(event)) return;
            Inventory inventory = event.getView().getTopInventory();
            ItemStack previousInput = inventory.getItem(itemSlot());
            ItemStack previousBook = inventory.getItem(enchantedBookSlot());

            if (isTopMenu(event)) {
                handleTopInventory(event);
            } else {
                handleBottomInventory(event);
            }

            if (!menus.contains(inventory) || event.getWhoClicked().getOpenInventory().getTopInventory() != inventory) return;
            ItemStack input = inventory.getItem(itemSlot()), book = inventory.getItem(enchantedBookSlot());
            if (input == null || book == null
                    || (Objects.equals(previousInput, input) && Objects.equals(previousBook, book))) return;
            try {
                UpgradeSystem.preview(input, book);
            } catch (com.magmaguy.magmacore.enchantments.EnchantmentItems.LimitExceededException limit) {
                event.getWhoClicked().sendMessage(ItemEnchantmentMenuConfig.getEnchantmentLimitMessage());
                event.getWhoClicked().closeInventory();
            } catch (RuntimeException invalid) {
                Logger.warn("Rejected enchantment preview: " + invalid.getMessage());
                event.getWhoClicked().sendMessage(ItemEnchantmentMenuConfig.getIncompatibleEnchantmentMessage());
                event.getWhoClicked().closeInventory();
            }
        }

        @EventHandler
        public void onInventoryDrag(InventoryDragEvent event) {
            if (!menus.contains(event.getView().getTopInventory())) return;
            int topInventorySize = event.getView().getTopInventory().getSize();
            for (int rawSlot : event.getRawSlots())
                if (rawSlot < topInventorySize) {
                    event.setCancelled(true);
                    return;
                }
        }

        private void handleTopInventory(InventoryClickEvent event) {
            int clickedSlot = event.getSlot();

            if (clickedSlot == cancelSlot()) event.getWhoClicked().closeInventory();
            else if (clickedSlot == confirmSlot()) confirm(event);
            else if (clickedSlot == itemSlot() || clickedSlot == enchantedBookSlot() || clickedSlot == luckyTicketSlot()) {
                moveItemDown(event.getView().getTopInventory(), clickedSlot, event.getWhoClicked());
                event.getClickedInventory().clear(clickedSlot);
                if (clickedSlot == itemSlot() && event.getView().getTopInventory().getItem(enchantedBookSlot()) != null)
                    moveItemDown(event.getView().getTopInventory(), enchantedBookSlot(), event.getWhoClicked());
                updateConfirmButton(event.getInventory());
            }

        }

        private void handleBottomInventory(InventoryClickEvent event) {
            if (EliteEnchantmentItems.isEliteEnchantmentBook(event.getCurrentItem())) {
                //Make sure enchant books themselves can't be enchanted
                if (event.getInventory().getItem(enchantedBookSlot()) == null)
                    moveOneItemUp(enchantedBookSlot(), event);
            } else if (EliteEnchantmentItems.isEliteLuckyTicket(event.getCurrentItem()) &&
                    event.getView().getTopInventory().getItem(luckyTicketSlot()) == null) {
                moveOneItemUp(luckyTicketSlot(), event);
                updateConfirmButton(event.getInventory());
            } else if (ItemTagger.isEliteItem(event.getCurrentItem()) &&
                    event.getInventory().getItem(itemSlot()) == null) {
                moveOneItemUp(itemSlot(), event);
                updateConfirmButton(event.getInventory());
            }
        }

        private void confirm(InventoryClickEvent event) {
            Inventory inventory = event.getView().getTopInventory();
            if (!processing.add(inventory)) return;
            EnchantmentAcquisition attempt = null;
            Player player = (Player) event.getWhoClicked();
            try {
                ItemStack input = inventory.getItem(itemSlot());
                ItemStack book = inventory.getItem(enchantedBookSlot());
                if (input == null || book == null) {
                    player.sendMessage(ItemEnchantmentMenuConfig.getMissingItemsMessage());
                    return;
                }
                attempt = new EnchantmentAcquisition(player, input, book, inventory.getItem(luckyTicketSlot()));
                if (!attempt.purchase(inventory, itemSlot(), enchantedBookSlot(), luckyTicketSlot(),
                        () -> menus.contains(inventory) && player.getOpenInventory().getTopInventory() == inventory)) {
                    double balance = EconomyHandler.checkCurrency(player.getUniqueId());
                    player.sendMessage(balance >= attempt.quote().price() ? ItemEnchantmentMenuConfig.getPurchaseNotCompletedMessage()
                            : SpecialItemSystemsConfig.getInsufficientFundsMessage()
                            .replace("$price", EconomyHandler.formatCurrency(attempt.quote().price()))
                            .replace("$currencyName", EconomySettingsConfig.getCurrencyName())
                            .replace("$itemName", ItemDisplayNames.of(attempt.original()))
                            .replace("$currentAmount", EconomyHandler.formatCurrency(balance)));
                    return;
                }
                // Inputs are now exclusively owned by the attempt; close events cannot return them twice.
                player.closeInventory();
                switch (rollChance(attempt.quote())) {
                    case SUCCESS -> {
                        attempt.success();
                        player.sendMessage(DefaultConfig.getEnchantmentChallengeSuccessMessage());
                        broadcastEnchantmentMessage(attempt.upgraded(), player, SpecialItemSystemsConfig.getSuccessAnnouncement());
                    }
                    case CRITICAL_FAILURE -> {
                        attempt.criticalFailure();
                        player.sendMessage(DefaultConfig.getEnchantmentChallengeCriticalFailureMessage());
                        broadcastEnchantmentMessage(attempt.original(), player, SpecialItemSystemsConfig.getCriticalFailureAnnouncement());
                    }
                    case FAILURE -> {
                        attempt.failure();
                        player.sendMessage(DefaultConfig.getEnchantmentChallengeFailureMessage());
                    }
                    case CHALLENGE -> {
                        if (!EnchantmentDungeonInstance.setupRandomEnchantedChallengeDungeon(player, attempt)) {
                            attempt.success();
                            player.sendMessage(DefaultConfig.getEnchantmentChallengeSuccessMessage());
                            broadcastEnchantmentMessage(attempt.upgraded(), player, SpecialItemSystemsConfig.getSuccessAnnouncement());
                        } else if (attempt.isOwned()) {
                            player.sendMessage(DefaultConfig.getEnchantmentChallengeStartMessage());
                            player.sendMessage(DefaultConfig.getEnchantmentChallengeConsequencesMessage());
                            broadcastEnchantmentMessage(attempt.original(), player, SpecialItemSystemsConfig.getChallengeAnnouncement());
                        }
                    }
                }
            } catch (com.magmaguy.magmacore.enchantments.EnchantmentItems.LimitExceededException limit) {
                if (attempt != null) attempt.abort("enchantment limit changed: " + limit.getMessage());
                player.sendMessage(ItemEnchantmentMenuConfig.getEnchantmentLimitMessage());
            } catch (RuntimeException invalid) {
                if (attempt != null) attempt.abort("enchantment operation failed: " + invalid);
                player.sendMessage(ItemEnchantmentMenuConfig.getAttemptNotCompletedMessage());
                com.magmaguy.elitemobs.MetadataHandler.PLUGIN.getLogger().warning("Enchantment attempt failed: " + invalid);
            } finally {
                processing.remove(inventory);
            }
        }

        private Chance rollChance(EnchantmentProgression.Quote quote) {
            double rolled = outcomeRandom.getAsDouble();
            if (!Double.isFinite(rolled) || rolled < 0D || rolled >= 1D)
                throw new IllegalStateException("Invalid enchantment outcome sample");
            double threshold = quote.success();
            if (rolled < threshold) return Chance.SUCCESS;
            threshold += quote.criticalFailure();
            if (rolled < threshold) return Chance.CRITICAL_FAILURE;
            threshold += quote.challenge();
            if (rolled < threshold) return Chance.CHALLENGE;
            return Chance.FAILURE;
        }

        @EventHandler
        public void onClose(InventoryCloseEvent event) {
            if (menus.contains(event.getInventory())) {
                menus.remove(event.getInventory());
                EliteMenu.cancel(event.getPlayer(), event.getView().getTopInventory(), event.getView().getBottomInventory(),
                        new ArrayList<>(List.of(itemSlot(), enchantedBookSlot(), luckyTicketSlot())));
            }
        }

    }
}
