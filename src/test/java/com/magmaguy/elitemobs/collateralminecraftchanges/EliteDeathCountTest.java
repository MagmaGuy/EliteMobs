package com.magmaguy.elitemobs.collateralminecraftchanges;

import com.magmaguy.elitemobs.config.MobCombatSettingsConfig;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.playerdata.PlayerStatsTracker;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The setting for death messages decides about the message only. */
class EliteDeathCountTest {
    @AfterEach void close() { PlayerDeathMessageByEliteMob.shutdown(); }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aDeathToAnEliteCountsWithAndWithoutMessages(boolean messages) {
        var player = mock(Player.class);
        var hit = mock(EntityDamageEvent.class);
        when(player.getLastDamageCause()).thenReturn(hit);
        var elite = mock(EliteEntity.class);
        when(elite.getLivingEntity()).thenReturn(mock(LivingEntity.class));
        PlayerDeathMessageByEliteMob.recordHit(hit, elite);
        var death = mock(PlayerDeathEvent.class);
        when(death.getEntity()).thenReturn(player);

        try (var settings = mockStatic(MobCombatSettingsConfig.class);
             var stats = mockStatic(PlayerStatsTracker.class);
             var texts = mockStatic(PlayerDeathMessageByEliteMob.class, CALLS_REAL_METHODS)) {
            settings.when(MobCombatSettingsConfig::isEnableDeathMessages).thenReturn(messages);
            texts.when(() -> PlayerDeathMessageByEliteMob.initializeDeathMessage(player, elite)).thenReturn("Eaten.");
            new PlayerDeathMessageByEliteMob().onPlayerDeath(death);
            stats.verify(() -> PlayerStatsTracker.registerPlayerDeath(player));
        }
        verify(death, times(messages ? 1 : 0)).setDeathMessage("Eaten.");
    }
}
