package com.magmaguy.elitemobs.instanced.dungeons;

import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity;
import org.bukkit.World;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DynamicDungeonLevelTest {
    /** Which bosses are loaded when the level is applied depends on where the players stand. */
    @Test
    void theChosenLevelLeavesBossesWithTheirOwnLevelAlone() throws ReflectiveOperationException {
        DynamicDungeonInstance dungeon = mock(DynamicDungeonInstance.class);
        World world = mock(World.class);
        when(dungeon.getWorld()).thenReturn(world);
        Zombie dynamicBody = mock(Zombie.class);
        Zombie fixedBody = mock(Zombie.class);
        when(world.getEntities()).thenReturn(List.of(dynamicBody, fixedBody));
        InstancedBossEntity dynamic = boss(dungeon, -1);
        InstancedBossEntity fixed = boss(dungeon, 999);
        var constructor = Class.forName(DynamicDungeonInstance.class.getName() + "$SetBossLevelsTask")
                .getDeclaredConstructor(DynamicDungeonInstance.class, DynamicDungeonInstance.class, int.class);
        constructor.setAccessible(true);
        try (var instances = mockStatic(DungeonInstance.class, Mockito.CALLS_REAL_METHODS);
             var tracker = mockStatic(EntityTracker.class)) {
            instances.when(DungeonInstance::getDungeonInstances).thenReturn(Set.of(dungeon));
            tracker.when(() -> EntityTracker.getEliteMobEntity(dynamicBody)).thenReturn(dynamic);
            tracker.when(() -> EntityTracker.getEliteMobEntity(fixedBody)).thenReturn(fixed);
            ((Runnable) constructor.newInstance(dungeon, dungeon, 50)).run();
        }
        verify(dynamic).setEntityLevel(50);
        verify(fixed, never()).setEntityLevel(anyInt());
    }

    private static InstancedBossEntity boss(DynamicDungeonInstance dungeon, int level) {
        CustomBossesConfigFields fields = mock(CustomBossesConfigFields.class);
        when(fields.getLevel()).thenReturn(level);
        InstancedBossEntity boss = mock(InstancedBossEntity.class);
        when(boss.getDungeonInstance()).thenReturn(dungeon);
        when(boss.getCustomBossesConfigFields()).thenReturn(fields);
        return boss;
    }
}
