package com.magmaguy.elitemobs.pathfinding;

import com.magmaguy.easyminecraftgoals.NMSAdapter;
import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.easyminecraftgoals.internal.AbstractWanderBackToPoint;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobRemoveEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.mobconstructor.custombosses.RegionalBossEntity;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockito.MockedStatic;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/**
 * Minecraft goes through a boss's goals while they act. A strike at a player in Thorns armor hurt the boss, which
 * changed its phase and took its leashes out of that very list: the whole server stopped.
 */
class LeashDuringAStrikeTest {
    private final Set<Object> goals = new LinkedHashSet<>();
    private final Zombie body = mock(Zombie.class);
    private final RegionalBossEntity boss = mock(RegionalBossEntity.class);
    private ServerMock server;
    private MockedStatic<NMSManager> nms;

    @BeforeEach void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        NMSAdapter adapter = mock(NMSAdapter.class);
        when(adapter.wanderBackToPoint(any(), any(), anyDouble(), anyInt())).thenAnswer(call -> leash(call.getArgument(0)));
        nms = mockStatic(NMSManager.class);
        nms.when(NMSManager::getAdapter).thenReturn(adapter);
        when(body.isValid()).thenReturn(true);
        when(boss.getLivingEntity()).thenReturn(body);
        when(boss.getUnsyncedLivingEntity()).thenReturn(body);
        goals.add("strike");
        Navigation.addSoftLeashAI(boss);
        Navigation.addHardLeashAI(boss);
        goals.add("look around");
        assertEquals(4, goals.size());
    }

    @AfterEach void close() {
        Navigation.shutdown();
        nms.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test void aBossThatIsGoneTakesItsLeashesWithIt() {
        strike(() -> {
            when(body.isValid()).thenReturn(false);
            remove();
        });
        server.getScheduler().performTicks(2);
        assertEquals(4, goals.size(), "nobody touches the list of a body that is gone");
    }

    @Test void aBodyThatLivesOnLosesItsLeashesOneTickLater() {
        strike(this::remove);
        assertEquals(4, goals.size());
        server.getScheduler().performTicks(1);
        assertEquals(Set.of("strike", "look around"), goals);
    }

    @Test void theNextPhaseGetsItsOwnLeashesInTheMiddleOfTheStrike() {
        Zombie next = mock(Zombie.class);
        when(next.isValid()).thenReturn(true);
        Set<Object> nextGoals = new LinkedHashSet<>();
        strike(() -> {
            when(body.isValid()).thenReturn(false);
            when(boss.getLivingEntity()).thenReturn(next);
            Set<Object> old = Set.copyOf(goals);
            goalsOfNext = nextGoals;
            Navigation.addSoftLeashAI(boss);
            Navigation.addHardLeashAI(boss);
            assertEquals(old, goals);
        });
        server.getScheduler().performTicks(2);
        assertEquals(2, nextGoals.size());
    }

    private Set<Object> goalsOfNext;

    /** What Minecraft does each tick, with a list that notices the change just as reliably. */
    private void strike(Runnable whatHappens) {
        for (Object goal : goals) if (goal.equals("strike")) whatHappens.run();
    }

    private void remove() {
        new Navigation().clearLeashReturnOnRemoval(new EliteMobRemoveEvent(boss, RemovalReason.PHASE_BOSS_PHASE_END));
    }

    private AbstractWanderBackToPoint leash(Object of) {
        AbstractWanderBackToPoint leash = mock(AbstractWanderBackToPoint.class, RETURNS_SELF);
        Set<Object> list = of == body ? goals : goalsOfNext;
        doReturn(of).when(leash).getLivingEntity();
        doAnswer(ignored -> list.add(leash)).when(leash).register();
        doAnswer(ignored -> list.remove(leash)).when(leash).unregister();
        return leash;
    }
}
