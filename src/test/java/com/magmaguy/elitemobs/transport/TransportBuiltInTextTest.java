package com.magmaguy.elitemobs.transport;

import com.magmaguy.elitemobs.config.TransportConfig;
import com.magmaguy.elitemobs.testing.BuiltInTextFixture;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Travel chat lines and menu text now come from Transport.yml. */
class TransportBuiltInTextTest {

    private static String before(String text) {
        return ChatColorConverter.convert("&6[Travel] &f" + text);
    }

    @Test
    void englishMatchesTheTextThatWasWrittenInCode() throws Exception {
        try (BuiltInTextFixture ignored = new BuiltInTextFixture("english")) {
            assertEquals(before("Stand still. Departing for " + "Harbor" + " in " + 60 / 20D + " seconds."),
                    TransportModule.format(TransportModule.departingMessage("Harbor", 60)));
            assertEquals(before("Arrived at " + "Harbor" + "."), TransportModule.format(TransportModule.arrivedMessage("Harbor")));
            assertEquals(before("&cMount unavailable, teleporting instead: " + "boom"),
                    TransportModule.format(TransportConfig.getMountUnavailableMessage().replace("$reason", "boom")));
            assertEquals(before("Unknown flight network " + "sky" + "."),
                    TransportModule.format(TransportConfig.getUnknownNetworkMessage().replace("$network", "sky")));
            assertEquals(before("This flight point is not part of " + "sky" + "."),
                    TransportModule.format(TransportConfig.getFlightPointNotInNetworkMessage().replace("$network", "sky")));
            assertEquals(before("Travel failed: " + "boom"),
                    TransportModule.format(TransportConfig.getTravelFailedReasonMessage().replace("$reason", "boom")));
            Map<String, String> plain = Map.ofEntries(
                    Map.entry("This attendant needs between 1 and 54 configured destinations.", TransportConfig.getAttendantDestinationCountMessage()),
                    Map.entry("No flights leave from here yet.", TransportConfig.getNoFlightsMessage()),
                    Map.entry("Unknown flight point.", TransportConfig.getUnknownFlightPointMessage()),
                    Map.entry("Transport is unavailable.", TransportConfig.getTransportUnavailableMessage()),
                    Map.entry("Unknown transport route.", TransportConfig.getUnknownRouteMessage()),
                    Map.entry("You cannot board right now.", TransportConfig.getCannotBoardMessage()),
                    Map.entry("Travel failed.", TransportConfig.getTravelFailedMessage()),
                    Map.entry("This route belongs to another world.", TransportConfig.getRouteInOtherWorldMessage()),
                    Map.entry("Travel interrupted.", TransportConfig.getTravelInterruptedMessage()),
                    Map.entry("The mount does not support flight.", TransportConfig.getMountCannotFlyMessage()),
                    Map.entry("Travel took too long; you have been set down at your destination.", TransportConfig.getTravelTookTooLongMessage()),
                    Map.entry("Travel interrupted. The final destination could not be reached.", TransportConfig.getDestinationUnreachableMessage()),
                    Map.entry("Departure cancelled because you moved.", TransportConfig.getDepartureCancelledMessage()),
                    Map.entry("Travel cancelled.", TransportConfig.getTravelCancelledMessage()),
                    Map.entry("&7You have not unlocked this flight point.", TransportConfig.getFlightPointLockedMessage()));
            plain.forEach((old, now) -> assertEquals(before(old), TransportModule.format(now), old));
            assertEquals("Travel destinations", TransportConfig.getDestinationsMenuTitle());
            assertEquals("Flight paths", TransportConfig.getFlightPathsMenuTitle());
            assertEquals(ChatColorConverter.convert("&7Click to board"), ChatColorConverter.convert(TransportConfig.getBoardLore()));
            assertEquals(ChatColorConverter.convert("&7Click to fly"), ChatColorConverter.convert(TransportConfig.getFlyLore()));
            assertEquals(ChatColorConverter.convert("&cFlights are unavailable."), TransportConfig.getFlightsUnavailableMessage());
        }
    }

    @Test
    void aSimplifiedChineseFileTranslatesTravelMessages() throws Exception {
        try (BuiltInTextFixture fixture = new BuiltInTextFixture(BuiltInTextFixture.CHINESE)) {
            fixture.translate(Map.of(
                    "Transport.messageFormat", "&6[旅行] &f$message",
                    "Transport.departingMessage", "请站着别动。$seconds 秒后出发前往 $destination。",
                    "Transport.flightPathsMenuTitle", "航线",
                    // A placeholder the English does not have marks an outdated row; the English is served instead.
                    "Transport.arrivedMessage", "已到达 $place。"));
            assertEquals(ChatColorConverter.convert("&6[旅行] &f请站着别动。3.0 秒后出发前往 港口。"),
                    TransportModule.format(TransportModule.departingMessage("港口", 60)));
            assertEquals("航线", TransportConfig.getFlightPathsMenuTitle());
            assertEquals(ChatColorConverter.convert("&6[旅行] &fArrived at 港口."),
                    TransportModule.format(TransportModule.arrivedMessage("港口")));
        }
    }
}
