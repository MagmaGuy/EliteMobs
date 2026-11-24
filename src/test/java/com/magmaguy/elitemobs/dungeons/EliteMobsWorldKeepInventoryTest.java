package com.magmaguy.elitemobs.dungeons;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import com.magmaguy.magmacore.instance.InstanceProtector;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * keepInventoryInEliteMobsWorlds: a death in an EliteMobs world keeps items and experience, a death anywhere else is
 * left as the server decided it. The listener is only registered while the key is on.
 */
class EliteMobsWorldKeepInventoryTest {
    private ServerMock server;
    private WorldMock normal, content;
    private PlayerMock player;
    private final EliteMobsWorldKeepInventory listener = new EliteMobsWorldKeepInventory();

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        normal = server.addSimpleWorld("world");
        content = server.addSimpleWorld("em_primis");
        EliteMobsWorld.create(content.getUID(), new ContentPackagesConfigFields("primis.yml", true));
        player = server.addPlayer();
    }

    @AfterEach
    void close() {
        try {
            EliteMobsWorld.destroy(content.getUID());
            InstanceProtector.shutdown();
        } finally {
            MockBukkit.unmock();
        }
    }

    @Test
    void aDeathInAnEliteMobsWorldKeepsItemsAndExperience() {
        player.teleport(content.getSpawnLocation());
        PlayerDeathEvent death = death();

        listener.onPlayerDeath(death);

        assertTrue(death.getKeepInventory());
        assertTrue(death.getDrops().isEmpty(), "the kept items must not also drop");
        assertTrue(death.getKeepLevel());
        assertEquals(0, death.getDroppedExp());
    }

    @Test
    void aDeathInANormalWorldIsLeftAlone() {
        player.teleport(normal.getSpawnLocation());
        PlayerDeathEvent death = death();

        listener.onPlayerDeath(death);

        assertFalse(death.getKeepInventory());
        assertEquals(1, death.getDrops().size());
        assertFalse(death.getKeepLevel());
        assertEquals(49, death.getDroppedExp());
    }

    /** The death the server reports without the keepInventory gamerule: one stack and some experience drop. */
    private PlayerDeathEvent death() {
        List<ItemStack> drops = new ArrayList<>(List.of(new ItemStack(Material.DIAMOND, 3)));
        return new PlayerDeathEvent(player, mock(DamageSource.class), drops, 49, "Member died");
    }
}
