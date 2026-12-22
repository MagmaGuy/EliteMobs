package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** $bossCount in the teleport menus, for dungeons that only exist as a blueprint until somebody enters. */
class DungeonBossCountTest {
    @BeforeEach void open() { MockBukkit.mock(); }

    @AfterEach void close() {
        InstancedBossEntity.shutdown();
        MockBukkit.unmock();
    }

    @Test
    void onlyBossesAndMinibossesCount() {
        place("em_mines", "$bossLevel Soulfire");
        for (int i = 0; i < 4; i++) place("em_mines", "$minibossLevel Tulpa");
        for (int i = 0; i < 83; i++) place("em_mines", "$normalLevel Rat");
        place("em_other", "$bossLevel Dryad");
        assertEquals(5, InstancedBossEntity.countPlacedBosses("em_mines"));
        assertEquals(0, InstancedBossEntity.countPlacedBosses("em_empty"));
    }

    @Test
    void everyPlacementCountsWhenNoNameSaysWhichOnesAreBosses() {
        for (int i = 0; i < 3; i++) place("em_haunt", "$level Table");
        assertEquals(3, InstancedBossEntity.countPlacedBosses("em_haunt"));
    }

    private static void place(String world, String name) {
        CustomBossesConfigFields fields = mock(CustomBossesConfigFields.class);
        when(fields.getName()).thenReturn(name);
        InstancedBossEntity.add(world + ",1,64,1,0,0", fields);
    }
}
