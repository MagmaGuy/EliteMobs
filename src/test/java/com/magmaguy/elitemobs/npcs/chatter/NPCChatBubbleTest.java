package com.magmaguy.elitemobs.npcs.chatter;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** EliteMobs#248: a player standing on an NPC made the bubble offset NaN, which Paper logged 102 times a line. */
class NPCChatBubbleTest {
    private static final double EPSILON = 1.0E-9;

    @Test
    void offsetPointsHalfABlockTowardThePlayerOnTheHorizontalPlane() {
        Location npc = new Location(null, 10, 64, 10, 0F, 0F);
        assertVector(new Vector(0.5, 0, 0), NPCChatBubble.towardPlayer(npc, new Location(null, 13, 70, 10)));
        assertVector(new Vector(0, 0, -0.5), NPCChatBubble.towardPlayer(npc, new Location(null, 10, 60, 7)));
    }

    @Test
    void aPlayerOnTheNpcGetsTheBubbleInFrontOfTheNpc() {
        // Yaw 0 faces +Z.
        Location npc = new Location(null, -551.5, 67, -3.5, 0F, 0F);
        assertVector(new Vector(0, 0, 0.5), NPCChatBubble.towardPlayer(npc, npc.clone()));
    }

    @Test
    void aPlayerStraightAboveTheNpcAlsoUsesTheNpcFacing() {
        Location npc = new Location(null, 0, 64, 0, 90F, 0F);
        // Yaw 90 faces -X.
        assertVector(new Vector(-0.5, 0, 0), NPCChatBubble.towardPlayer(npc, new Location(null, 0, 66, 0)));
    }

    @Test
    void aNpcWithNoUsableFacingKeepsTheBubbleOnTheNpc() {
        Location npc = new Location(null, 0, 64, 0, 0F, 90F);
        assertVector(new Vector(0, 0, 0), NPCChatBubble.towardPlayer(npc, npc.clone()));
        Location broken = new Location(null, 0, 64, 0, Float.NaN, 0F);
        assertVector(new Vector(0, 0, 0), NPCChatBubble.towardPlayer(broken, new Location(null, Double.NaN, 0, 0)));
    }

    private static void assertVector(Vector expected, Vector actual) {
        assertEquals(expected.getX(), actual.getX(), EPSILON, "x of " + actual);
        assertEquals(expected.getY(), actual.getY(), EPSILON, "y of " + actual);
        assertEquals(expected.getZ(), actual.getZ(), EPSILON, "z of " + actual);
    }
}
