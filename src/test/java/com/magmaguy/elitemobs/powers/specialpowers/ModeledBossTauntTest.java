package com.magmaguy.elitemobs.powers.specialpowers;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import java.util.List;

import static org.mockito.Mockito.*;

/** onDamageMessages and onDamagedMessages show on a boss's model, not only on the mob hidden inside it. */
class ModeledBossTauntTest {
    private ServerMock server;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
    }

    @AfterEach
    void close() {
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void theModelShowsTheTauntAndThenTheNameAgain() {
        LivingEntity body = mock(LivingEntity.class);
        when(body.isValid()).thenReturn(true);
        CustomModel model = mock(CustomModel.class);
        CustomBossEntity boss = mock(CustomBossEntity.class);
        when(boss.isValid()).thenReturn(true);
        when(boss.isInCombat()).thenReturn(true);
        when(boss.getName()).thenReturn("Guard");
        when(boss.getCustomModel()).thenReturn(model);

        NameTagMessageSupport.nameTagProcessor(boss, body, List.of("Ouch!"));
        verify(body).setCustomName("Ouch!");
        verify(model).setName("Ouch!", true);

        server.getScheduler().performTicks(81);
        verify(body).setCustomName("Guard");
        verify(model).setName("Guard", true);
        verify(boss).setNameVisible(true);
    }
}
