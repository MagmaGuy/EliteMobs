package com.magmaguy.elitemobs.config;

import com.magmaguy.elitemobs.config.menus.premade.ItemEnchantmentMenuConfig;
import com.magmaguy.elitemobs.config.menus.premade.PlayerStatusMenuConfig;
import com.magmaguy.elitemobs.config.translations.TranslationCsvParser;
import com.magmaguy.elitemobs.testing.BuiltInTextFixture;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Built-in text that used to be written in code: every key reaches the language file with its English, English
 * servers see exactly what they saw before, a translated row is what players see, and an owner's existing file gains
 * the new keys without losing an edit.
 */
class BuiltInTextTranslationTest {

    /** Every new row and its English, as a translator sees it. */
    static final Map<String, String> NEW_ROWS = new LinkedHashMap<>();

    static {
        NEW_ROWS.put("GamblingSettings.slots.spinAgainButton", "&a&lSPIN AGAIN");
        NEW_ROWS.put("GamblingSettings.slots.spinAgainClickLore", "&7Click to spin again!");
        NEW_ROWS.put("GamblingSettings.slots.spinAgainBetLore", "&7Bet: &6$amount $currency");
        NEW_ROWS.put("GamblingSettings.slots.symbols.cherry", "&cCherry");
        NEW_ROWS.put("GamblingSettings.slots.symbols.lemon", "&eLemon");
        NEW_ROWS.put("GamblingSettings.slots.symbols.orange", "&6Orange");
        NEW_ROWS.put("GamblingSettings.slots.symbols.bell", "&eGolden Bell");
        NEW_ROWS.put("GamblingSettings.slots.symbols.bar", "&fSilver Bar");
        NEW_ROWS.put("GamblingSettings.slots.symbols.seven", "&b&lLucky 7");
        NEW_ROWS.put("GamblingSettings.higherLower.cardJack", "Jack");
        NEW_ROWS.put("GamblingSettings.higherLower.cardQueen", "Queen");
        NEW_ROWS.put("GamblingSettings.higherLower.cardKing", "King");
        NEW_ROWS.put("GamblingSettings.higherLower.cardAce", "Ace");
        NEW_ROWS.put("Quests.questWaitingForDungeonStart", "Waiting for the dungeon to start");
        NEW_ROWS.put("Transport.messageFormat", "&6[Travel] &f$message");
        NEW_ROWS.put("Transport.destinationsMenuTitle", "Travel destinations");
        NEW_ROWS.put("Transport.flightPathsMenuTitle", "Flight paths");
        NEW_ROWS.put("Transport.boardLore", "&7Click to board");
        NEW_ROWS.put("Transport.flyLore", "&7Click to fly");
        NEW_ROWS.put("Transport.flightPointLockedMessage", "&7You have not unlocked this flight point.");
        NEW_ROWS.put("Transport.attendantDestinationCountMessage", "This attendant needs between 1 and 54 configured destinations.");
        NEW_ROWS.put("Transport.flightPointNotInNetworkMessage", "This flight point is not part of $network.");
        NEW_ROWS.put("Transport.noFlightsMessage", "No flights leave from here yet.");
        NEW_ROWS.put("Transport.unknownNetworkMessage", "Unknown flight network $network.");
        NEW_ROWS.put("Transport.unknownFlightPointMessage", "Unknown flight point.");
        NEW_ROWS.put("Transport.transportUnavailableMessage", "Transport is unavailable.");
        NEW_ROWS.put("Transport.unknownRouteMessage", "Unknown transport route.");
        NEW_ROWS.put("Transport.cannotBoardMessage", "You cannot board right now.");
        NEW_ROWS.put("Transport.mountUnavailableMessage", "&cMount unavailable, teleporting instead: $reason");
        NEW_ROWS.put("Transport.departingMessage", "Stand still. Departing for $destination in $seconds seconds.");
        NEW_ROWS.put("Transport.travelFailedMessage", "Travel failed.");
        NEW_ROWS.put("Transport.arrivedMessage", "Arrived at $destination.");
        NEW_ROWS.put("Transport.routeInOtherWorldMessage", "This route belongs to another world.");
        NEW_ROWS.put("Transport.travelInterruptedMessage", "Travel interrupted.");
        NEW_ROWS.put("Transport.mountCannotFlyMessage", "The mount does not support flight.");
        NEW_ROWS.put("Transport.travelTookTooLongMessage", "Travel took too long; you have been set down at your destination.");
        NEW_ROWS.put("Transport.travelFailedReasonMessage", "Travel failed: $reason");
        NEW_ROWS.put("Transport.destinationUnreachableMessage", "Travel interrupted. The final destination could not be reached.");
        NEW_ROWS.put("Transport.departureCancelledMessage", "Departure cancelled because you moved.");
        NEW_ROWS.put("Transport.travelCancelledMessage", "Travel cancelled.");
        NEW_ROWS.put("Transport.flightsUnavailableMessage", "&cFlights are unavailable.");
        NEW_ROWS.put("config.treasureChestClaimFailedMessage", "This chest could not save your claim. Please try again later.");
        NEW_ROWS.put("config.bookTitle", "EliteMobs Book");
        NEW_ROWS.put("item_enchantment_menu.invalidSettingsLore", "&cThis item or the enchantment settings are invalid.");
        NEW_ROWS.put("item_enchantment_menu.purchaseNotCompletedMessage", "&cThe enchantment purchase was not completed.");
        NEW_ROWS.put("item_enchantment_menu.attemptNotCompletedMessage", "&cThe enchantment attempt could not be completed.");
        NEW_ROWS.put("item_enchantment_menu.recoveryNeededMessage", "&cThis enchantment transaction needs administrator recovery. Reference: $reference");
        NEW_ROWS.put("player_status_screen.bookPageLimitMessage", "[EliteMobs] This status book exceeds Minecraft's 100-page limit. Use the inventory status menu.");
    }

    @Test
    void everyNewKeyIsWrittenWithItsEnglish() throws Exception {
        try (BuiltInTextFixture fixture = new BuiltInTextFixture(BuiltInTextFixture.CHINESE)) {
            TranslationCsvParser.TranslationData data = fixture.writtenLanguageFile();
            for (var row : NEW_ROWS.entrySet()) {
                assertNotNull(data.get(row.getKey(), "en"), "missing row " + row.getKey());
                assertEquals(row.getValue(), data.get(row.getKey(), "en"), row.getKey() + " en");
                assertEquals(row.getValue(), data.get(row.getKey(), BuiltInTextFixture.CHINESE_CODE),
                        row.getKey() + " starts as its English for the translator");
            }
        }
    }

    @Test
    void englishMatchesTheTextThatWasWrittenInCode() throws Exception {
        try (BuiltInTextFixture ignored = new BuiltInTextFixture("english")) {
            assertEquals("Waiting for the dungeon to start", QuestsConfig.getQuestWaitingForDungeonStart());
            assertEquals("This chest could not save your claim. Please try again later.",
                    DefaultConfig.getTreasureChestClaimFailedMessage());
            assertEquals("EliteMobs Book", DefaultConfig.getBookTitle());
            assertEquals(ChatColor.RED + "This item or the enchantment settings are invalid.",
                    ItemEnchantmentMenuConfig.getInvalidSettingsLore());
            assertEquals(ChatColor.RED + "The enchantment purchase was not completed.",
                    ItemEnchantmentMenuConfig.getPurchaseNotCompletedMessage());
            assertEquals(ChatColor.RED + "The enchantment attempt could not be completed.",
                    ItemEnchantmentMenuConfig.getAttemptNotCompletedMessage());
            assertEquals("§cThis enchantment transaction needs administrator recovery. Reference: $reference",
                    ItemEnchantmentMenuConfig.getRecoveryNeededMessage());
            assertEquals("[EliteMobs] This status book exceeds Minecraft's 100-page limit. Use the inventory status menu.",
                    PlayerStatusMenuConfig.getBookPageLimitMessage());
        }
    }

    @Test
    void aSimplifiedChineseFileTranslatesTheDungeonWaitBar() throws Exception {
        try (BuiltInTextFixture fixture = new BuiltInTextFixture(BuiltInTextFixture.CHINESE)) {
            fixture.translate(Map.of(
                    "Quests.questWaitingForDungeonStart", "等待地牢开始",
                    "config.bookTitle", "精英怪物之书",
                    "item_enchantment_menu.recoveryNeededMessage", "&c此附魔交易需要管理员恢复。编号：$reference"));
            assertEquals("等待地牢开始", QuestsConfig.getQuestWaitingForDungeonStart());
            assertEquals("精英怪物之书", DefaultConfig.getBookTitle());
            assertEquals(ChatColorConverter.convert("&c此附魔交易需要管理员恢复。编号：$reference"),
                    ItemEnchantmentMenuConfig.getRecoveryNeededMessage());
        }
    }

    @Test
    void anOwnersExistingFileGainsTheNewKeysAndKeepsItsEdits() throws Exception {
        try (BuiltInTextFixture fixture = new BuiltInTextFixture("english")) {
            var quests = fixture.dataFolder().resolve("Quests.yml");
            var gambling = fixture.dataFolder().resolve("GamblingSettings.yml");
            YamlConfiguration questsYaml = YamlConfiguration.loadConfiguration(quests.toFile());
            questsYaml.set("questWaitingForDungeonStart", null);
            questsYaml.set("noQuestDestinationFound", "[Server] Nowhere to go");
            questsYaml.save(quests.toFile());
            YamlConfiguration gamblingYaml = YamlConfiguration.loadConfiguration(gambling.toFile());
            gamblingYaml.set("slots.symbols", null);
            gamblingYaml.set("slots.spinAgainButton", "&d&lONE MORE");
            gamblingYaml.save(gambling.toFile());

            fixture.load();

            String questsText = Files.readString(quests);
            assertTrue(questsText.contains("questWaitingForDungeonStart: Waiting for the dungeon to start"), questsText);
            assertTrue(questsText.contains("noQuestDestinationFound: '[Server] Nowhere to go'"), questsText);
            assertEquals("[Server] Nowhere to go", QuestsConfig.getNoQuestDestinationFound());
            YamlConfiguration reloaded = YamlConfiguration.loadConfiguration(gambling.toFile());
            assertEquals("&cCherry", reloaded.getString("slots.symbols.cherry"));
            assertEquals("&d&lONE MORE", reloaded.getString("slots.spinAgainButton"));
            assertEquals(ChatColorConverter.convert("&d&lONE MORE"), GamblingConfig.getSlotsSpinAgainButtonText());
        }
    }
}
