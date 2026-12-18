package com.magmaguy.elitemobs.menus.gambling;

import com.magmaguy.elitemobs.config.GamblingConfig;
import com.magmaguy.elitemobs.testing.BuiltInTextFixture;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The slot machine and Higher/Lower text that used to be written in code now comes from GamblingSettings.yml. */
class GamblingBuiltInTextTest {

    @Test
    void englishMatchesTheTextThatWasWrittenInCode() throws Exception {
        try (BuiltInTextFixture ignored = new BuiltInTextFixture("english")) {
            Map<SlotMachineGame.Symbol, String> before = Map.of(
                    SlotMachineGame.Symbol.CHERRY, "&cCherry",
                    SlotMachineGame.Symbol.LEMON, "&eLemon",
                    SlotMachineGame.Symbol.ORANGE, "&6Orange",
                    SlotMachineGame.Symbol.BELL, "&eGolden Bell",
                    SlotMachineGame.Symbol.BAR, "&fSilver Bar",
                    SlotMachineGame.Symbol.SEVEN, "&b&lLucky 7");
            for (var entry : before.entrySet()) {
                SlotMachineGame.Symbol symbol = entry.getKey();
                String old = entry.getValue();
                assertEquals(ChatColorConverter.convert(old), ChatColorConverter.convert(symbol.displayName()), symbol + " reel name");
                assertEquals(ChatColorConverter.convert("&8" + old.substring(2)), SlotMachineGame.greyed(symbol.displayName()),
                        symbol + " greyed reel name");
                assertEquals(ChatColorConverter.convert(GamblingConfig.getSlotsPayoutSymbolFormat().replace("$symbol", old)),
                        ChatColorConverter.convert(GamblingConfig.getSlotsPayoutSymbolFormat().replace("$symbol", symbol.displayName())),
                        symbol + " payout line");
            }
            assertEquals(ChatColorConverter.convert("&a&lSPIN AGAIN"), GamblingConfig.getSlotsSpinAgainButtonText());
            assertEquals(ChatColorConverter.convert("&7Click to spin again!"), GamblingConfig.getSlotsSpinAgainClickLore());
            assertEquals(ChatColorConverter.convert("&7Bet: &6" + 250 + " " + GamblingConfig.getGamblingCurrencyWord()),
                    SlotMachineGame.spinAgainBetLore(250));
            assertEquals("Jack", HigherLowerGame.getCardName(11));
            assertEquals("Queen", HigherLowerGame.getCardName(12));
            assertEquals("King", HigherLowerGame.getCardName(13));
            assertEquals("Ace", HigherLowerGame.getCardName(14));
            assertEquals("10", HigherLowerGame.getCardName(10));
            assertEquals("2", HigherLowerGame.getCardName(2));
            assertEquals("?", HigherLowerGame.getCardName(15));
        }
    }

    @Test
    void aSimplifiedChineseFileTranslatesTheSlotMachine() throws Exception {
        try (BuiltInTextFixture fixture = new BuiltInTextFixture(BuiltInTextFixture.CHINESE)) {
            fixture.translate(Map.of(
                    "GamblingSettings.slots.spinAgainButton", "&a&l再转一次",
                    "GamblingSettings.slots.spinAgainClickLore", "&7点击再转一次！",
                    "GamblingSettings.slots.spinAgainBetLore", "&7下注：&6$amount $currency",
                    "GamblingSettings.slots.symbols.cherry", "&c樱桃",
                    "GamblingSettings.slots.symbols.seven", "幸运7",
                    "GamblingSettings.higherLower.cardAce", "A牌"));
            assertEquals(ChatColorConverter.convert("&a&l再转一次"), GamblingConfig.getSlotsSpinAgainButtonText());
            assertEquals(ChatColorConverter.convert("&7点击再转一次！"), GamblingConfig.getSlotsSpinAgainClickLore());
            assertEquals(ChatColorConverter.convert("&7下注：&6250 " + GamblingConfig.getGamblingCurrencyWord()),
                    SlotMachineGame.spinAgainBetLore(250));
            assertEquals(ChatColorConverter.convert("&c樱桃"), SlotMachineGame.Symbol.CHERRY.displayName());
            assertEquals(ChatColorConverter.convert("&8樱桃"), SlotMachineGame.greyed(SlotMachineGame.Symbol.CHERRY.displayName()));
            // A translated name without a leading colour code keeps every character when greyed.
            assertEquals(ChatColorConverter.convert("&8幸运7"), SlotMachineGame.greyed(SlotMachineGame.Symbol.SEVEN.displayName()));
            assertEquals("A牌", HigherLowerGame.getCardName(14));
            // Untranslated rows stay English.
            assertEquals(ChatColorConverter.convert("&eLemon"), SlotMachineGame.Symbol.LEMON.displayName());
        }
    }
}
