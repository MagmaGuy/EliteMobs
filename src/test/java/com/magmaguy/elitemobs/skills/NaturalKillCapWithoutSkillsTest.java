package com.magmaguy.elitemobs.skills;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.antiexploit.FarmingProtection;
import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.config.AntiExploitConfig;
import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.config.SkillsConfig;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

/** The natural elite kill cap also limits coins and gear, so it has to count kills where skills are off. */
class NaturalKillCapWithoutSkillsTest {
    private static final int REWARDED_KILLS = 20;

    private MockedStatic<SkillsConfig> skills;
    private MockedStatic<AntiExploitConfig> antiExploit;
    private MockedStatic<CommandMessagesConfig> messages;
    private MockedStatic<PlayerData> data;
    private PlayerMock player;

    @BeforeEach
    void open() {
        var server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        player = server.addPlayer("Farmer");
        skills = mockStatic(SkillsConfig.class);
        antiExploit = mockStatic(AntiExploitConfig.class);
        antiExploit.when(AntiExploitConfig::isFarmingProtection).thenReturn(true);
        antiExploit.when(AntiExploitConfig::getFarmingProtectionKills).thenReturn(REWARDED_KILLS);
        antiExploit.when(AntiExploitConfig::getFarmingProtectionMinutes).thenReturn(30);
        messages = mockStatic(CommandMessagesConfig.class);
        messages.when(CommandMessagesConfig::getFarmingWarningMessage).thenReturn("capped for $time");
        data = mockStatic(PlayerData.class);
        data.when(() -> PlayerData.isInMemory(any(java.util.UUID.class))).thenReturn(true);
    }

    @AfterEach
    void close() {
        FarmingProtection.shutdown();
        data.close();
        messages.close();
        antiExploit.close();
        skills.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void theCapStartsWithTheSkillSystemOff() {
        skills.when(SkillsConfig::isSkillSystemEnabled).thenReturn(false);
        assertCapStartsAfterRewardedKills();
    }

    @Test
    void theCapStartsInASkillExcludedWorld() {
        skills.when(SkillsConfig::isSkillSystemEnabled).thenReturn(true);
        skills.when(() -> SkillsConfig.isWorldExcludedFromSkills(any(Player.class))).thenReturn(true);
        assertCapStartsAfterRewardedKills();
    }

    private void assertCapStartsAfterRewardedKills() {
        for (int i = 0; i < REWARDED_KILLS; i++) kill();
        assertEquals(REWARDED_KILLS, FarmingProtection.getCurrentWindowKills(player), "Each kill counts once");
        assertFalse(FarmingProtection.isPlayerCapped(player));
        kill();
        assertTrue(FarmingProtection.isPlayerCapped(player));
        data.verify(() -> PlayerData.addSkillXP(any(), any(), anyLong()), never());
    }

    private void kill() {
        EliteEntity elite = mock(EliteEntity.class);
        when(elite.getDamagers()).thenReturn(Map.of(player, 20D));
        EliteMobDeathEvent event = mock(EliteMobDeathEvent.class);
        when(event.getEliteEntity()).thenReturn(elite);
        new SkillXPHandler().onEliteMobDeath(event);
    }
}
