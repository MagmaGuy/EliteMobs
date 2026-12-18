package com.magmaguy.elitemobs.config;

import com.magmaguy.magmacore.config.ConfigurationFile;
import lombok.Getter;

import java.util.List;

/**
 * Player-facing text of travel attendants, flight points and flight portals. Route and network files live in
 * {@code transport_routes/} and {@code transport_networks/}; the editors' own text is for admins and stays in code.
 */
public class TransportConfig extends ConfigurationFile {
    @Getter
    private static String messageFormat;
    @Getter
    private static String destinationsMenuTitle;
    @Getter
    private static String flightPathsMenuTitle;
    @Getter
    private static String boardLore;
    @Getter
    private static String flyLore;
    @Getter
    private static String flightPointLockedMessage;
    @Getter
    private static String attendantDestinationCountMessage;
    @Getter
    private static String flightPointNotInNetworkMessage;
    @Getter
    private static String noFlightsMessage;
    @Getter
    private static String unknownNetworkMessage;
    @Getter
    private static String unknownFlightPointMessage;
    @Getter
    private static String transportUnavailableMessage;
    @Getter
    private static String unknownRouteMessage;
    @Getter
    private static String cannotBoardMessage;
    @Getter
    private static String mountUnavailableMessage;
    @Getter
    private static String departingMessage;
    @Getter
    private static String travelFailedMessage;
    @Getter
    private static String arrivedMessage;
    @Getter
    private static String routeInOtherWorldMessage;
    @Getter
    private static String travelInterruptedMessage;
    @Getter
    private static String mountCannotFlyMessage;
    @Getter
    private static String travelTookTooLongMessage;
    @Getter
    private static String travelFailedReasonMessage;
    @Getter
    private static String destinationUnreachableMessage;
    @Getter
    private static String departureCancelledMessage;
    @Getter
    private static String travelCancelledMessage;
    @Getter
    private static String flightsUnavailableMessage;

    public TransportConfig() {
        super("Transport.yml");
    }

    @Override
    public void initializeValues() {
        messageFormat = ConfigurationEngine.setString(
                List.of("Format of every travel chat message. $message is the message itself."),
                file, fileConfiguration, "messageFormat", "&6[Travel] &f$message", true);
        destinationsMenuTitle = ConfigurationEngine.setString(
                List.of("Title of a travel attendant's destination menu."),
                file, fileConfiguration, "destinationsMenuTitle", "Travel destinations", true);
        flightPathsMenuTitle = ConfigurationEngine.setString(
                List.of("Title of a flight point's destination menu."),
                file, fileConfiguration, "flightPathsMenuTitle", "Flight paths", true);
        boardLore = ConfigurationEngine.setString(
                List.of("Lore of a destination in a travel attendant's menu."),
                file, fileConfiguration, "boardLore", "&7Click to board", true);
        flyLore = ConfigurationEngine.setString(
                List.of("Lore of an unlocked destination in a flight point's menu."),
                file, fileConfiguration, "flyLore", "&7Click to fly", true);
        flightPointLockedMessage = ConfigurationEngine.setString(
                List.of("Lore and message for a flight point the player has not unlocked, when its network file sets no locked hint."),
                file, fileConfiguration, "flightPointLockedMessage", "&7You have not unlocked this flight point.", true);
        attendantDestinationCountMessage = ConfigurationEngine.setString(
                List.of("Sent when a travel attendant has no usable destination, or more than a menu can hold."),
                file, fileConfiguration, "attendantDestinationCountMessage", "This attendant needs between 1 and 54 configured destinations.", true);
        flightPointNotInNetworkMessage = ConfigurationEngine.setString(
                List.of("Sent when a flight point names a node its network does not have. $network is the network's id."),
                file, fileConfiguration, "flightPointNotInNetworkMessage", "This flight point is not part of $network.", true);
        noFlightsMessage = ConfigurationEngine.setString(
                List.of("Sent when no flight leaves from a flight point."),
                file, fileConfiguration, "noFlightsMessage", "No flights leave from here yet.", true);
        unknownNetworkMessage = ConfigurationEngine.setString(
                List.of("Sent when a flight point names a network that is not loaded. $network is the network's id."),
                file, fileConfiguration, "unknownNetworkMessage", "Unknown flight network $network.", true);
        unknownFlightPointMessage = ConfigurationEngine.setString(
                List.of("Sent when a flight names a flight point its network does not have."),
                file, fileConfiguration, "unknownFlightPointMessage", "Unknown flight point.", true);
        transportUnavailableMessage = ConfigurationEngine.setString(
                List.of("Sent when travel is used while the travel system is not running."),
                file, fileConfiguration, "transportUnavailableMessage", "Transport is unavailable.", true);
        unknownRouteMessage = ConfigurationEngine.setString(
                List.of("Sent when a travel route is not loaded."),
                file, fileConfiguration, "unknownRouteMessage", "Unknown transport route.", true);
        cannotBoardMessage = ConfigurationEngine.setString(
                List.of("Sent when the player cannot start a journey, for example because one is already under way."),
                file, fileConfiguration, "cannotBoardMessage", "You cannot board right now.", true);
        mountUnavailableMessage = ConfigurationEngine.setString(
                List.of("Sent to admins when a route's mount could not spawn and the player is teleported instead.",
                        "$reason is the error."),
                file, fileConfiguration, "mountUnavailableMessage", "&cMount unavailable, teleporting instead: $reason", true);
        departingMessage = ConfigurationEngine.setString(
                List.of("Sent when a journey's countdown starts. $destination is the route or flight point name,",
                        "$seconds the countdown in seconds."),
                file, fileConfiguration, "departingMessage", "Stand still. Departing for $destination in $seconds seconds.", true);
        travelFailedMessage = ConfigurationEngine.setString(
                List.of("Sent when the player could not be moved to the destination."),
                file, fileConfiguration, "travelFailedMessage", "Travel failed.", true);
        arrivedMessage = ConfigurationEngine.setString(
                List.of("Sent on arrival. $destination is the route or flight point name."),
                file, fileConfiguration, "arrivedMessage", "Arrived at $destination.", true);
        routeInOtherWorldMessage = ConfigurationEngine.setString(
                List.of("Sent when the player starts a route that belongs to another world."),
                file, fileConfiguration, "routeInOtherWorldMessage", "This route belongs to another world.", true);
        travelInterruptedMessage = ConfigurationEngine.setString(
                List.of("Sent when a journey ends before its destination."),
                file, fileConfiguration, "travelInterruptedMessage", "Travel interrupted.", true);
        mountCannotFlyMessage = ConfigurationEngine.setString(
                List.of("Sent when the route's mount cannot fly the route."),
                file, fileConfiguration, "mountCannotFlyMessage", "The mount does not support flight.", true);
        travelTookTooLongMessage = ConfigurationEngine.setString(
                List.of("Sent when a stalled flight sets the player down at the destination."),
                file, fileConfiguration, "travelTookTooLongMessage", "Travel took too long; you have been set down at your destination.", true);
        travelFailedReasonMessage = ConfigurationEngine.setString(
                List.of("Sent when a journey fails with an error. $reason is the error."),
                file, fileConfiguration, "travelFailedReasonMessage", "Travel failed: $reason", true);
        destinationUnreachableMessage = ConfigurationEngine.setString(
                List.of("Sent when the player could not be placed at the end of a finished flight."),
                file, fileConfiguration, "destinationUnreachableMessage", "Travel interrupted. The final destination could not be reached.", true);
        departureCancelledMessage = ConfigurationEngine.setString(
                List.of("Sent when the player moves during the departure countdown."),
                file, fileConfiguration, "departureCancelledMessage", "Departure cancelled because you moved.", true);
        travelCancelledMessage = ConfigurationEngine.setString(
                List.of("Sent when a journey is cancelled."),
                file, fileConfiguration, "travelCancelledMessage", "Travel cancelled.", true);
        flightsUnavailableMessage = ConfigurationEngine.setString(
                List.of("Sent when a flight portal is used while the travel system is not running."),
                file, fileConfiguration, "flightsUnavailableMessage", "&cFlights are unavailable.", true);
    }
}
