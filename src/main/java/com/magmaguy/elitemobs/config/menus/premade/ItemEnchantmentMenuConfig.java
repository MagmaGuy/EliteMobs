package com.magmaguy.elitemobs.config.menus.premade;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.ConfigurationEngine;
import com.magmaguy.elitemobs.config.CustomModelsConfig;
import com.magmaguy.elitemobs.config.menus.MenusConfigFields;
import com.magmaguy.elitemobs.utils.CustomModelAdder;
import com.magmaguy.elitemobs.utils.ItemStackSerializer;
import com.magmaguy.magmacore.util.ItemStackGenerator;
import lombok.Getter;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class ItemEnchantmentMenuConfig extends MenusConfigFields {
    @Getter
    private static String menuName;
    @Getter
    private static int infoSlot;
    @Getter
    private static ItemStack infoButton;
    @Getter
    private static int cancelSlot;
    @Getter
    private static ItemStack cancelButton;
    @Getter
    private static int confirmSlot;
    @Getter
    private static ItemStack confirmButton;
    @Getter
    private static int itemSlot;
    @Getter
    private static int itemInfoSlot;
    @Getter
    private static ItemStack itemInfoButton;
    @Getter
    private static int enchantedBookSlot;
    @Getter
    private static int enchantedBookInfoSlot;
    @Getter
    private static ItemStack enchantedBookInfoButton;

    @Getter
    private static int luckyTicketSlot;
    @Getter
    private static int luckyTicketInfoSlot;
    @Getter
    private static ItemStack luckyTicketInfoButton;
    @Getter
    private static String enchantmentLimitMessage;
    @Getter
    private static String incompatibleEnchantmentMessage;
    @Getter
    private static String missingItemsMessage;
    @Getter
    private static String invalidSettingsLore;
    @Getter
    private static String purchaseNotCompletedMessage;
    @Getter
    private static String attemptNotCompletedMessage;
    @Getter
    private static String recoveryNeededMessage;


    public ItemEnchantmentMenuConfig() {
        super("item_enchantment_menu", true);
    }

    @Override
    public void processAdditionalFields() {
        menuName = ConfigurationEngine.setString(
                List.of("Sets the display name of the menu"),
                file, fileConfiguration, "menuName", "&6Enchantment Menu", true);
        infoSlot = ConfigurationEngine.setInt(
                List.of("Sets the item slot number of the information button in the chest menu."),
                fileConfiguration, "infoSlot", 4);
        ItemStackSerializer.serialize(
                "infoButton",
                ItemStackGenerator.generateSkullItemStack("magmaguy",
                        "&2Enchantment info:",
                        new ArrayList<>(List.of(
                                "&2This menu can add enchants to your elite items!",
                                "&aIn order to enchant your elite item, add your",
                                "&aelite item and your elite enchanted books!",
                                "&6Items that already have a lot of enchantments",
                                "&6(high quality items) have a high chance of failing!",
                                "&8Normal failure makes you fail to enchant the item.",
                                "&8Challenge makes you fight a boss for the enchant.",
                                "&8Critical failures make you lose the item!"))),
                fileConfiguration);
        infoButton = ItemStackSerializer.deserialize("infoButton", fileConfiguration, file);
        CustomModelAdder.addCustomModel(infoButton, CustomModelsConfig.goldenQuestionMark);
        cancelSlot = ConfigurationEngine.setInt(
                List.of("Sets the item slot number of the cancel button in the chest menu."),
                fileConfiguration, "cancelSlot", 27);
        ItemStackSerializer.serialize("cancelButton", ItemStackGenerator.generateItemStack(Material.BARRIER,
                "&4Cancel", List.of("&cCancel repair!"), MetadataHandler.signatureID), fileConfiguration);
        cancelButton = ItemStackSerializer.deserialize("cancelButton", fileConfiguration, file);
        CustomModelAdder.addCustomModel(cancelButton, CustomModelsConfig.redCross);
        confirmSlot = ConfigurationEngine.setInt(
                List.of("Sets the item slot number of the confirm button in the chest menu."),
                fileConfiguration, "confirmSlot", 35);
        ItemStackSerializer.serialize("confirmButton", ItemStackGenerator.generateItemStack(Material.EMERALD,
                "&2Enchant!", List.of(
                        "&aPrice: $price $currencyName",
                        "&2Chance of success: $successChance%",
                        "&cChance of failure: $failureChance%",
                        "&6Challenge chance: $challengeChance%",
                        "&4Chance of critical failure: $criticalFailureChance%"),
                "elitemobs:ui/anvilhammer"), fileConfiguration);
        confirmButton = ItemStackSerializer.deserialize("confirmButton", fileConfiguration, file);
        CustomModelAdder.addCustomModel(confirmButton, CustomModelsConfig.anvilHammer);
        itemSlot = ConfigurationEngine.setInt(
                List.of("Sets the item slot number of the elite item in the chest menu."),
                fileConfiguration, "itemSlot", 29);
        itemInfoSlot = ConfigurationEngine.setInt(
                List.of("Sets the item slot number of the elite item info button in the chest menu."),
                fileConfiguration, "itemInfoSlot", 20);
        ItemStackSerializer.serialize(
                "itemInfoButton",
                ItemStackGenerator.generateItemStack(Material.GREEN_BANNER,
                        "&2Elite Item Input slot",
                        List.of("&aPut your elite item here!"), MetadataHandler.signatureID),
                fileConfiguration);
        itemInfoButton = ItemStackSerializer.deserialize("itemInfoButton", fileConfiguration, file);
        CustomModelAdder.addCustomModel(itemInfoButton, CustomModelsConfig.boxInput);
        enchantedBookInfoSlot = ConfigurationEngine.setInt(
                List.of("Sets the item slot number of the enchanted book info button in the chest menu."),
                fileConfiguration, "enchantedBookInfoSlot", 22);
        ItemStackSerializer.serialize(
                "enchantedBookInfoButton",
                ItemStackGenerator.generateItemStack(Material.GREEN_BANNER,
                        "&2Enchanted Book Input slot",
                        List.of("&aPut your elite enchanted books here!"), MetadataHandler.signatureID),
                fileConfiguration);
        enchantedBookInfoButton = ItemStackSerializer.deserialize("enchantedBookInfoButton", fileConfiguration, file);
        enchantedBookSlot = ConfigurationEngine.setInt(
                List.of("Sets the item slot number of the enchanted book in the chest menu."),
                fileConfiguration, "enchantedBookSlot", 31);
        CustomModelAdder.addCustomModel(enchantedBookInfoButton, CustomModelsConfig.boxInput);
        luckyTicketSlot = ConfigurationEngine.setInt(fileConfiguration, "luckyTicketSlot", 33);
        luckyTicketInfoSlot = ConfigurationEngine.setInt(
                List.of("Sets the item slot number of the lucky ticket info button in the chest menu."),
                fileConfiguration, "luckyTicketInfoSlot", 24);
        ItemStackSerializer.serialize(
                "luckyTicketInfoButton",
                ItemStackGenerator.generateItemStack(Material.GREEN_BANNER,
                        "&2Elite Lucky Ticket Input slot",
                        List.of("&a(Optional) Put your elite lucky tickets here!",
                                "&2Increase the odds of the enchantment succeeding",
                                "&2by adding an elite lucky ticket!"), MetadataHandler.signatureID),
                fileConfiguration);
        luckyTicketInfoButton = ItemStackSerializer.deserialize("luckyTicketInfoButton", fileConfiguration, file);
        CustomModelAdder.addCustomModel(luckyTicketInfoButton, CustomModelsConfig.boxInput);
        incompatibleEnchantmentMessage = ConfigurationEngine.setString(file, fileConfiguration,
                "incompatibleEnchantmentMessage", "&cThat enchantment cannot be used on this item.", true);
        enchantmentLimitMessage = ConfigurationEngine.setString(
                List.of("Sets the message that appears when a player attempts to enchant an item beyond the configured maximum enchantment level of any enchantment."),
                file,
                fileConfiguration,
                "enchantmentLimitMessage",
                "&c[EliteMobs] Can't enchant item beyond enchantment limit!",
                true);
        missingItemsMessage = ConfigurationEngine.setString(
                List.of("Sets the message that appears when a player tries to enchant without adding both an elite item and an enchanted book."),
                file,
                fileConfiguration,
                "missingItemsMessage",
                "&8[EliteMobs] &cYou must add an elite item and an enchanted book to enchant an item!",
                true);
        invalidSettingsLore = ConfigurationEngine.setString(
                List.of("Sets the confirm button lore shown when the item or the enchantment settings cannot be priced."),
                file, fileConfiguration, "invalidSettingsLore", "&cThis item or the enchantment settings are invalid.", true);
        purchaseNotCompletedMessage = ConfigurationEngine.setString(
                List.of("Sets the message that appears when the enchantment could not be paid for, so nothing was taken."),
                file, fileConfiguration, "purchaseNotCompletedMessage", "&cThe enchantment purchase was not completed.", true);
        attemptNotCompletedMessage = ConfigurationEngine.setString(
                List.of("Sets the message that appears when an enchantment attempt fails with an error."),
                file, fileConfiguration, "attemptNotCompletedMessage", "&cThe enchantment attempt could not be completed.", true);
        recoveryNeededMessage = ConfigurationEngine.setString(
                List.of("Sets the message that appears when an enchantment transaction could not be finished and an administrator",
                        "has to return the items. $reference is the recovery file's reference, written to the server log."),
                file, fileConfiguration, "recoveryNeededMessage", "&cThis enchantment transaction needs administrator recovery. Reference: $reference", true);
    }
}
