package com.magmaguy.elitemobs.powers;

import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Bonus coins go to each player who dealt over 10% of the whole fight's health, not of the current phase's. */
class BonusCoinsThresholdTest {
    private ServerMock server;
    private MockedStatic<PlayerData> playerData;

    @BeforeEach void open() {
        server = MockBukkit.mock();
        playerData = mockStatic(PlayerData.class);
        playerData.when(() -> PlayerData.isInMemory(any(java.util.UUID.class))).thenReturn(true);
    }

    @AfterEach void close() {
        playerData.close();
        MockBukkit.unmock();
    }

    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @CsvSource({
            "1000,150,1", // 15% of the fight
            "1000,99,0",  // 99% of the current phase's max health of 100, but under 10% of the fight
            "50,8,1"      // a solo kill whose last phase started at a sliver of a larger max health
    })
    void coinsNeedATenthOfTheWholeFightsHealth(double fightHealth, double dealt, int drops) {
        PlayerMock player = server.addPlayer();
        Map<org.bukkit.entity.Player, Double> damagers = new HashMap<>();
        damagers.put(player, dealt);
        BonusCoins bonusCoins = mock(BonusCoins.class);
        EliteEntity boss = mock(EliteEntity.class);
        when(boss.getPower("bonus_coins.yml")).thenReturn(bonusCoins);
        when(boss.getDamagers()).thenReturn(damagers);
        when(boss.getMaxHealth()).thenReturn(100D);
        when(boss.getEncounterMaxHealth()).thenReturn(fightHealth);
        EliteMobDeathEvent event = mock(EliteMobDeathEvent.class);
        when(event.getEliteEntity()).thenReturn(boss);

        new BonusCoins.BonusCoinsEvents().onEliteDeath(event);

        verify(bonusCoins, times(drops)).doCoinDrop(boss, player);
    }
}
