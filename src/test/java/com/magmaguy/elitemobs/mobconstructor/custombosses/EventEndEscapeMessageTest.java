package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfigFields;
import com.magmaguy.elitemobs.events.CustomEvent;
import org.bukkit.Location;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

/**
 * A boss still alive when its event ends has escaped: it is removed as timed out and says its escapeMessage, to the
 * players in its world, as it does when its own timeout runs out. The world is read before the removal, because a
 * removed boss without a persistent location no longer has one.
 */
class EventEndEscapeMessageTest {
    private static final String ESCAPE = "Oh no! The Gold Tooth Goblin ran away!";

    private ServerMock server;
    private WorldMock eventWorld;
    private PlayerMock nearby;
    private PlayerMock elsewhere;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        eventWorld = server.addSimpleWorld("world");
        WorldMock otherWorld = server.addSimpleWorld("world_nether");
        nearby = server.addPlayer("Nearby");
        nearby.teleport(eventWorld.getSpawnLocation());
        elsewhere = server.addPlayer("Elsewhere");
        elsewhere.teleport(otherWorld.getSpawnLocation());
    }

    @AfterEach
    void close() {
        MockBukkit.unmock();
    }

    @Test
    void eventEndAnnouncesTheEscapeOfABossStillAlive() {
        CustomBossEntity boss = boss(ESCAPE, 1, true);
        event(boss).end();

        verify(boss).remove(RemovalReason.BOSS_TIMEOUT);
        assertEquals(ESCAPE, nearby.nextMessage());
        assertNull(elsewhere.nextMessage(), "Only players in the boss's world hear it, as on a timeout");
    }

    @Test
    void aBossAlreadyDeadAtTheEventEndSaysNothing() {
        CustomBossEntity boss = boss(ESCAPE, 1, false);
        event(boss).end();

        verify(boss, never()).remove(any());
        assertNull(nearby.nextMessage());
    }

    @Test
    void aBlankEscapeMessageSendsNoEmptyLine() {
        CustomBossEntity boss = boss("   ", 1, true);
        event(boss).end();

        verify(boss).remove(RemovalReason.BOSS_TIMEOUT);
        assertNull(nearby.nextMessage());
    }

    @Test
    void announcementPriorityZeroKeepsTheEscapeQuiet() {
        CustomBossEntity boss = boss(ESCAPE, 0, true);
        event(boss).end();

        verify(boss).remove(RemovalReason.BOSS_TIMEOUT);
        assertNull(nearby.nextMessage());
    }

    private CustomBossEntity boss(String escapeMessage, int announcementPriority, boolean alive) {
        CustomBossesConfigFields fields = mock(CustomBossesConfigFields.class);
        when(fields.getEscapeMessage()).thenReturn(escapeMessage);
        when(fields.getAnnouncementPriority()).thenReturn(announcementPriority);
        CustomBossEntity boss = mock(CustomBossEntity.class);
        boss.customBossesConfigFields = fields;
        AtomicBoolean removed = new AtomicBoolean();
        Location location = eventWorld.getSpawnLocation();
        when(boss.exists()).thenAnswer(ignored -> alive && !removed.get());
        when(boss.getLocation()).thenAnswer(ignored -> removed.get() ? null : location);
        doAnswer(ignored -> {
            removed.set(true);
            return null;
        }).when(boss).remove(any(RemovalReason.class));
        return boss;
    }

    private CustomEvent event(CustomBossEntity boss) {
        CustomEvent event = mock(CustomEvent.class, withSettings().defaultAnswer(CALLS_REAL_METHODS));
        doNothing().when(event).endModifiers();
        event.customEventsConfigFields = mock(CustomEventsConfigFields.class);
        when(event.customEventsConfigFields.getFilename()).thenReturn("test_event.yml");
        event.primaryEliteMobs = new ArrayList<>(List.of(boss));
        event.eventStartLocation = eventWorld.getSpawnLocation();
        return event;
    }
}
