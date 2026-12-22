package com.magmaguy.elitemobs.transport;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TransportNodeYawTest {
    /** /em transport network yaw accepts any node, and an NPC can send players to one without a name. */
    @Test
    void theArrivalYawOfAnUnnamedNodeIsSaved() {
        TransportNetwork network = TransportNetwork.linked("skyway", "world", "seat.yml", 24, 16, 60, List.of(
                node("dock", "The Dock", 0, "bend"), node("bend", null, 90, "dock", "plain"), node("plain", null, 0, "bend")),
                warning -> { throw new AssertionError(warning); });
        YamlConfiguration yaml = new YamlConfiguration();
        network.write(yaml, true);
        TransportNetwork loaded = TransportNetwork.load("skyway", yaml, warning -> { throw new AssertionError(warning); });
        assertEquals(90, loaded.nodes().get("bend").arrivalYaw());
        assertEquals(0D, yaml.getDouble("nodes.dock.arrivalYaw", -1));
        assertFalse(yaml.contains("nodes.plain.arrivalYaw"), "files of other networks stay as they are");
    }

    private static TransportNode node(String id, String name, float yaw, String... neighbors) {
        int x = switch (id) { case "dock" -> 0; case "bend" -> 50; default -> 100; };
        return new TransportNode(id, new Vector(x, 80, 0), name, null, null, yaw, Set.of(neighbors), false);
    }
}
