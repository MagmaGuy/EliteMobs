package com.magmaguy.elitemobs.announcements;

import com.magmaguy.elitemobs.config.EventsConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Priority 3 also posts to Discord, which needs DiscordSRV's classes, so it is not covered here. */
class AnnouncementPriorityTest {
    private PlayerMock there;
    private PlayerMock elsewhere;

    @BeforeEach void open() {
        var server = MockBukkit.mock();
        there = server.addPlayer();
        elsewhere = server.addPlayer();
        there.teleport(server.addSimpleWorld("event").getSpawnLocation());
        elsewhere.teleport(server.addSimpleWorld("elsewhere").getSpawnLocation());
    }

    @AfterEach void close() { MockBukkit.unmock(); }

    @ParameterizedTest
    @CsvSource({"0,false,false", "1,false,true", "2,false,true", "1,true,false", "2,true,false"})
    void everyLevelFromOneUpReachesTheServer(int priority, boolean worldOnly, boolean server) {
        try (var config = mockStatic(EventsConfig.class)) {
            config.when(EventsConfig::isAnnouncementBroadcastWorldOnly).thenReturn(worldOnly);
            AnnouncementPriority.announce("Raid!", there.getWorld(), priority);
        }
        assertEquals("Raid!", there.nextMessage());
        assertEquals(server ? "Raid!" : null, elsewhere.nextMessage());
    }
}
