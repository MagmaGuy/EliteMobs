package com.magmaguy.elitemobs.playerdata.statusscreen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Status book text is made dark for the page; a hex colour in it must keep its digits. */
class LightColorsToBlackTest {
    @Test
    void lightCodesTurnBlackAndHexColoursStay() {
        String red = "§x§f§f§0§0§0§0";

        assertEquals("§0Guild " + red + "Hub", PlayerStatusScreen.convertLightColorsToBlack("§fGuild " + red + "Hub"));
    }
}
