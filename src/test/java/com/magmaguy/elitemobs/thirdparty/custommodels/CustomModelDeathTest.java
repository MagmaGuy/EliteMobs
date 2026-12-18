package com.magmaguy.elitemobs.thirdparty.custommodels;

import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import org.bukkit.event.entity.EntityDeathEvent;
import org.junit.jupiter.api.Test;

import static com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel.ModelPlugin.FREE_MINECRAFT_MODELS;
import static com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel.ModelPlugin.MODEL_ENGINE;
import static org.mockito.Mockito.*;

class CustomModelDeathTest {
    @Test void freeMinecraftModelsHandlesTheBukkitDeathItself() {
        CustomModel model = dispatch(FREE_MINECRAFT_MODELS, mock(EntityDeathEvent.class));
        verifyNoInteractions(model);
    }

    @Test void aScriptedDragonDeathWithoutABukkitEventStillPlays() {
        CustomModel model = dispatch(FREE_MINECRAFT_MODELS, null);
        verify(model).playAnimationByName("death");
    }

    @Test void modelEngineStillReceivesTheDeathAnimation() {
        CustomModel model = dispatch(MODEL_ENGINE, mock(EntityDeathEvent.class));
        verify(model).playAnimationByName("death");
    }

    private CustomModel dispatch(CustomModel.ModelPlugin provider, EntityDeathEvent death) {
        CustomBossEntity boss = mock(CustomBossEntity.class);
        CustomModel model = mock(CustomModel.class);
        when(boss.getCustomModel()).thenReturn(model);
        try (var models = mockStatic(CustomModel.class)) {
            models.when(CustomModel::getModelPlugin).thenReturn(provider);
            new CustomModel.ModelEntityEvents().onDeathEvent(new EliteMobDeathEvent(boss, death));
        }
        return model;
    }
}
