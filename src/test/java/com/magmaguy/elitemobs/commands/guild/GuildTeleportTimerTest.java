package com.magmaguy.elitemobs.commands.guild;

import com.magmaguy.elitemobs.api.PlayerPreTeleportEvent;
import com.magmaguy.elitemobs.api.PlayerTeleportEvent;
import com.magmaguy.elitemobs.config.CombatTagConfig;
import com.magmaguy.elitemobs.utils.EventCaller;
import org.bukkit.Location;
import org.bukkit.event.Event;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GuildTeleportTimerTest {
    @AfterEach void close() { MockBukkit.unmock(); }

    @ParameterizedTest
    @CsvSource({"true,false", "false,true"})
    void theCountdownFollowsItsOwnSettingAndNotTheCombatTag(boolean timer, boolean combatTag) {
        var player = MockBukkit.mock().addPlayer();
        Location hub = player.getLocation();
        List<Event> called = new ArrayList<>();
        try (var config = mockStatic(CombatTagConfig.class);
             var command = mockStatic(AdventurersGuildCommand.class, CALLS_REAL_METHODS);
             var caller = mockConstruction(EventCaller.class, (mocked, context) -> called.add((Event) context.arguments().get(0)))) {
            config.when(CombatTagConfig::isEnableTeleportTimer).thenReturn(timer);
            config.when(CombatTagConfig::isEnableCombatTag).thenReturn(combatTag);
            command.when(() -> AdventurersGuildCommand.guildDestination(player)).thenReturn(hub);
            assertTrue(AdventurersGuildCommand.adventurersGuildTeleport(player));
        }
        assertEquals(1, called.size());
        assertEquals(timer ? PlayerPreTeleportEvent.class : PlayerTeleportEvent.class, called.get(0).getClass());
    }
}
