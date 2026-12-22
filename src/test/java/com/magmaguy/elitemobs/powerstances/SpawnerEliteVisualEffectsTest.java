package com.magmaguy.elitemobs.powerstances;

import com.magmaguy.elitemobs.config.MobCombatSettingsConfig;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.*;

/** doSpawnerEliteMobVisualEffects does what it says, and only to elites that came out of a spawner. */
class SpawnerEliteVisualEffectsTest {
    @TempDir
    Path directory;

    @ParameterizedTest
    @CsvSource({"false,SPAWNER,false", "true,SPAWNER,true", "false,CUSTOM,true", "true,CUSTOM,true", "false,NATURAL,true"})
    void theSettingDecidesForSpawnerElitesOnly(boolean setting, SpawnReason reason, boolean shown) throws Exception {
        MockBukkit.mock();
        try {
            Path file = directory.resolve("MobCombatSettings.yml");
            Files.writeString(file, "doSpawnerEliteMobVisualEffects: " + setting + "\n");
            new MobCombatSettingsConfig(file.toFile());

            EliteEntity elite = mock(EliteEntity.class);
            when(elite.getLivingEntity()).thenReturn(mock(LivingEntity.class));
            when(elite.getSpawnReason()).thenReturn(reason);
            when(elite.isNaturalEntity()).thenReturn(reason == SpawnReason.NATURAL);
            new MajorPowerPowerStance(elite);
            new MinorPowerPowerStance(elite);

            verify(elite, times(shown ? 1 : 0)).setMajorVisualEffect(anyBoolean());
            verify(elite, times(shown ? 1 : 0)).setMinorVisualEffect(anyBoolean());
        } finally {
            MockBukkit.unmock();
        }
    }
}
