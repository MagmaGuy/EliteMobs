package com.magmaguy.elitemobs.utils;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Book pages and dialogs swap light colours for dark ones and back. A plain {@code replace("§f", "§0")}
 * also hits the digits of a hex colour ({@code §x§f§f§0§0§0§0} is a red), turning it into another colour.
 */
class ColorCodeRemapTest {
    private static final Map<Character, Character> WHITE_TO_BLACK = Map.of('f', '0');

    @Test
    void aStandaloneCodeIsRemapped() {
        assertEquals("§0Quest §6Reward", ColorCodeRemap.remap("§fQuest §eReward", '§', Map.of('f', '0', 'e', '6')));
    }

    @Test
    void aHexColourKeepsItsDigits() {
        String red = LegacyChatTest.hex("ff0000");

        assertEquals("§0a" + red + "b§0c", ColorCodeRemap.remap("§fa" + red + "b§fc", '§', WHITE_TO_BLACK));
        assertEquals(red, ColorCodeRemap.remap(red, '§', Map.of('0', 'f')));
    }

    @Test
    void anUpperCaseHexColourKeepsItsDigits() {
        assertEquals("§X§F§F§0§0§0§0x", ColorCodeRemap.remap("§X§F§F§0§0§0§0x", '§', Map.of('0', 'f')));
    }

    @Test
    void aGradientKeepsEveryLetterColour() {
        String gradient = LegacyChatTest.hex("ffe0f0") + "G" + LegacyChatTest.hex("0aff9d") + "o";

        assertEquals(gradient, ColorCodeRemap.remap(gradient, '§', Map.of('f', '0', 'e', '0', 'a', '0', 'd', '0', '9', '0', '0', 'f')));
    }

    @Test
    void theAmpersandFormIsRemappedTheSameWay() {
        assertEquals("&fa&x&0&0&f&f&0&0b", ColorCodeRemap.remap("&0a&x&0&0&f&f&0&0b", '&', Map.of('0', 'f')));
    }

    /** A hex code cut short is not a colour: the client reads its digits as codes of their own. */
    @Test
    void aHexCodeCutShortIsReadAsSeparateCodes() {
        assertEquals("§x§0§0a", ColorCodeRemap.remap("§x§f§fa", '§', WHITE_TO_BLACK));
    }

    @Test
    void textWithoutCodesIsUnchanged() {
        assertEquals("Q&A f 0", ColorCodeRemap.remap("Q&A f 0", '&', WHITE_TO_BLACK));
        assertEquals("plain", ColorCodeRemap.remap("plain", '§', WHITE_TO_BLACK));
        assertEquals("ends with §", ColorCodeRemap.remap("ends with §", '§', WHITE_TO_BLACK));
        assertNull(ColorCodeRemap.remap(null, '§', WHITE_TO_BLACK));
    }
}
