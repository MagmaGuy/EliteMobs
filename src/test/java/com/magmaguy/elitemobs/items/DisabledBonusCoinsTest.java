package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.powers.PowersConfig;
import com.magmaguy.elitemobs.config.powers.PowersConfigFields;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.powers.BonusCoins;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** Bonus coins replace a boss's normal coin drop only while the power is on. */
class DisabledBonusCoinsTest {
    @ParameterizedTest(name = "{displayName} [{index}] listed={0} enabled={1}")
    @CsvSource({"true,true,0", "true,false,1", "false,true,1"})
    void theNormalCoinsDropUnlessThePowerPays(boolean listed, boolean enabled, int normalDrops) {
        Player player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        CustomBossEntity boss = mock(CustomBossEntity.class);
        when(boss.getDamagers()).thenReturn(new HashMap<>(Map.of(player, 100D)));
        when(boss.getEncounterMaxHealth()).thenReturn(100D);
        when(boss.isEliteLoot()).thenReturn(true);
        when(boss.getLevel()).thenReturn(10);
        Zombie body = mock(Zombie.class);
        when(body.getLocation()).thenReturn(mock(Location.class));
        when(boss.getUnsyncedLivingEntity()).thenReturn(body);
        if (listed) when(boss.getPower("bonus_coins.yml")).thenReturn(mock(BonusCoins.class));
        PowersConfigFields power = mock(PowersConfigFields.class);
        when(power.isEnabled()).thenReturn(enabled);
        try (var powers = mockStatic(PowersConfig.class); var players = mockStatic(PlayerData.class);
             var settings = mockStatic(ItemSettingsConfig.class); var coins = mockConstruction(ItemLootShower.class)) {
            powers.when(() -> PowersConfig.getPower("bonus_coins.yml")).thenReturn(power);
            players.when(() -> PlayerData.isInMemory(any(UUID.class))).thenReturn(true);
            LootTables.generatePlayerLoot(boss);
            assertEquals(normalDrops, coins.constructed().size());
        }
    }
}
