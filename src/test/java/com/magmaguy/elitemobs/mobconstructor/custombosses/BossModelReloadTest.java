package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel;
import com.magmaguy.elitemobs.thirdparty.custommodels.freeminecraftmodels.CustomModelFMM;
import com.magmaguy.freeminecraftmodels.api.FmmReloadedEvent;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.*;

/** /fmm reload removes every model. A boss in the middle of a fight gets its own back. */
class BossModelReloadTest {
    private final UUID id = UUID.randomUUID();
    private final Zombie body = mock(Zombie.class);
    private final CustomModel removedModel = mock(CustomModel.class);
    private final CustomModel newModel = mock(CustomModel.class);
    private MockedStatic<CustomModel> models;
    private MockedStatic<DefaultConfig> settings;
    private CustomBossEntity boss;

    @BeforeEach
    void open() {
        CustomBossesConfigFields fields = mock(CustomBossesConfigFields.class);
        when(fields.getCustomModel()).thenReturn("dryad");
        when(body.isValid()).thenReturn(true);
        boss = mock(CustomBossEntity.class);
        doCallRealMethod().when(boss).refreshCustomModel();
        doCallRealMethod().when(boss).setCustomModel(any());
        doCallRealMethod().when(boss).getCustomModel();
        when(boss.isValid()).thenReturn(true);
        when(boss.getLivingEntity()).thenReturn(body);
        when(boss.isInCombat()).thenReturn(true);
        when(boss.getName()).thenReturn("Dryad");
        boss.customBossesConfigFields = fields;
        boss.setCustomModel(removedModel);
        models = mockStatic(CustomModel.class);
        models.when(() -> CustomModel.modelExists("dryad")).thenReturn(true);
        models.when(() -> CustomModel.generateCustomModel(body, "dryad", "Dryad", false)).thenReturn(newModel);
        settings = mockStatic(DefaultConfig.class);
        EntityTracker.getEliteMobEntities().put(id, boss);
    }

    @AfterEach
    void close() {
        EntityTracker.getEliteMobEntities().remove(id);
        settings.close();
        models.close();
    }

    @Test
    void aFightingBossGetsItsModelAndNameBack() {
        reload();
        assertSame(newModel, boss.getCustomModel());
        verify(newModel).setName("Dryad", true);
    }

    @Test
    void aBossWhoseModelWasDeletedKeepsNoStaleOne() {
        models.when(() -> CustomModel.modelExists("dryad")).thenReturn(false);
        reload();
        assertNull(boss.getCustomModel());
    }

    @Test
    void aBossWithoutABodyOrModelIsLeftAlone() {
        when(boss.isValid()).thenReturn(false);
        reload();
        assertSame(removedModel, boss.getCustomModel());

        when(boss.isValid()).thenReturn(true);
        boss.setCustomModel(null);
        reload();
        assertNull(boss.getCustomModel());
        models.verify(() -> CustomModel.generateCustomModel(any(), any(), any(), anyBoolean()), never());
    }

    /** While FreeMinecraftModels reloads it has no models to give, so such a boss starts without one. */
    @Test
    void aBossThatSpawnedDuringTheReloadGetsItsModelToo() {
        when(boss.customBossesConfigFields.isCustomModelExists()).thenReturn(true);
        boss.setCustomModel(null);
        reload();
        assertSame(newModel, boss.getCustomModel());
    }

    private static void reload() {
        new CustomModelFMM.FmmReloadListener().onFmmReloaded(new FmmReloadedEvent());
    }
}
