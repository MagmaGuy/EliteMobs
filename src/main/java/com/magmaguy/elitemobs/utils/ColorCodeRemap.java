package com.magmaguy.elitemobs.utils;

import java.util.Map;

/**
 * Swaps colour codes for others, as book pages do to make light text dark and dialogs to make black text
 * white, without touching hex colours. A hex colour is written {@code §x§R§R§G§G§B§B}, so a plain
 * {@code replace("§f", "§0")} would change its digits and with them the colour.
 */
public final class ColorCodeRemap {
    private ColorCodeRemap() {
    }

    /**
     * {@code text} with each code {@code sign + key} turned into {@code sign + codes.get(key)}. A complete hex
     * colour, {@code sign} and x followed by six {@code sign + digit} pairs, is copied as it is. Keys match
     * exactly, case included.
     */
    public static String remap(String text, char sign, Map<Character, Character> codes) {
        if (text == null || text.indexOf(sign) < 0) return text;
        StringBuilder result = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            char character = text.charAt(i);
            if (character != sign || i + 1 >= text.length()) {
                result.append(character);
                i++;
                continue;
            }
            if (isHexColour(text, i, sign)) {
                result.append(text, i, i + 14);
                i += 14;
                continue;
            }
            // A sign takes the character after it as its code, as the client reads it.
            char code = text.charAt(i + 1);
            result.append(sign).append(codes.getOrDefault(code, code));
            i += 2;
        }
        return result.toString();
    }

    private static boolean isHexColour(String text, int at, char sign) {
        if (at + 14 > text.length() || Character.toLowerCase(text.charAt(at + 1)) != 'x') return false;
        for (int i = at + 2; i < at + 14; i += 2)
            if (text.charAt(i) != sign || Character.digit(text.charAt(i + 1), 16) < 0) return false;
        return true;
    }
}
