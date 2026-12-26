package com.magmaguy.elitemobs.advancedcombat.minions;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.advancedcombat.abilities.FixedAbilitySpec;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Spigot can announce that a chunk unloads when it is already gone. Whoever asks that chunk for its entities loads it
 * again, in the middle of the server's own walk through its chunks, and the server stops.
 */
class MinionChunkUnloadTest {
    private static final int CHUNK_X = 3, CHUNK_Z = -2;

    private World world;
    private World otherWorld;
    private ClassMinionManager manager;

    @BeforeEach
    void open() {
        ServerMock server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        world = server.addSimpleWorld("arena");
        otherWorld = server.addSimpleWorld("elsewhere");
        manager = new ClassMinionManager(MetadataHandler.PLUGIN, mock(ClassMinionManager.OwnerProfileResolver.class),
                mock(ClassMinionManager.MinionDamageEvaluator.class), mock(ClassMinionManager.MinionImpactEffectApplier.class),
                mock(ClassMinionManager.MinionRuntimeObserver.class));
    }

    @AfterEach
    void close() {
        try {
            manager.close();
        } finally {
            MockBukkit.unmock();
            MetadataHandler.PLUGIN = null;
        }
    }

    @Test
    void theMinionsOfAChunkGoWithItAndNobodyAsksTheChunk() throws Exception {
        EliteEntity inside = minion(at(world, 48, -17)), farCorner = minion(at(world, 63.9, -32));
        EliteEntity beside = minion(at(world, 64, -17)), elsewhere = minion(at(otherWorld, 48, -17));

        manager.onChunkUnload(new ChunkUnloadEvent(chunkThatKnowsOnlyItsPlace()));

        verify(inside).remove(RemovalReason.OTHER);
        verify(farCorner).remove(RemovalReason.OTHER);
        verify(beside, never()).remove(any());
        verify(elsewhere, never()).remove(any());
        assertEquals(2, map("minionsByEntity").size());
        assertEquals(2, map("minionsByElite").size());
    }

    @Test
    void aMinionWithoutABodyIsNobodysProblem() throws Exception {
        EliteEntity gone = minion(at(world, 48, -17));
        when(gone.getLivingEntity()).thenReturn(null);

        manager.onChunkUnload(new ChunkUnloadEvent(chunkThatKnowsOnlyItsPlace()));

        verify(gone, never()).remove(any());
    }

    @Test
    void theCorpsesOfAChunkGoWithItToo() throws Exception {
        TextDisplay inside = corpse(at(world, 50, -20)), beside = corpse(at(world, 47, -20));

        manager.onChunkUnload(new ChunkUnloadEvent(chunkThatKnowsOnlyItsPlace()));

        verify(inside).remove();
        verify(beside, never()).remove();
        assertEquals(1, map("corpses").size());
    }

    /** Everything else would make Spigot load it again. */
    private Chunk chunkThatKnowsOnlyItsPlace() {
        Chunk chunk = mock(Chunk.class, call -> {
            throw new AssertionError("the unloading chunk was asked: " + call.getMethod().getName());
        });
        doReturn(world).when(chunk).getWorld();
        doReturn(CHUNK_X).when(chunk).getX();
        doReturn(CHUNK_Z).when(chunk).getZ();
        return chunk;
    }

    private static Location at(World world, double x, double z) {
        return new Location(world, x, 64, z);
    }

    private EliteEntity minion(Location location) throws Exception {
        LivingEntity body = mock(LivingEntity.class);
        UUID bodyId = UUID.randomUUID(), eliteId = UUID.randomUUID();
        when(body.getUniqueId()).thenReturn(bodyId);
        when(body.getLocation()).thenReturn(location);
        when(body.getWorld()).thenReturn(location.getWorld());
        when(body.isValid()).thenReturn(true);
        EliteEntity actor = mock(EliteEntity.class);
        when(actor.getEliteUUID()).thenReturn(eliteId);
        when(actor.getLivingEntity()).thenReturn(body);
        FixedAbilitySpec spec = mock(FixedAbilitySpec.class);
        when(spec.id()).thenReturn("necromancer.signature");
        Object minion = record("MinionInstance", Map.of("actor", actor, "entityId", bodyId, "ownerId", UUID.randomUUID(), "spec", spec));
        map("minionsByEntity").put(bodyId, minion);
        map("minionsByElite").put(eliteId, minion);
        return actor;
    }

    private TextDisplay corpse(Location location) throws Exception {
        TextDisplay display = mock(TextDisplay.class);
        when(display.isValid()).thenReturn(true);
        UUID id = UUID.randomUUID();
        map("corpses").put(id, record("CorpseMarker", Map.of("id", id, "location", location, "display", display)));
        return display;
    }

    /** A private record of the manager. What the test does not name stays null or 0. */
    private static Object record(String name, Map<String, Object> values) throws Exception {
        Class<?> type = Class.forName(ClassMinionManager.class.getName() + "$" + name);
        RecordComponent[] parts = type.getRecordComponents();
        Constructor<?> constructor = type.getDeclaredConstructor(Arrays.stream(parts).map(RecordComponent::getType).toArray(Class[]::new));
        constructor.setAccessible(true);
        return constructor.newInstance(Arrays.stream(parts).map(part -> values.getOrDefault(part.getName(),
                part.getType() == int.class ? (Object) 0 : part.getType() == long.class ? (Object) 0L : null)).toArray());
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, Object> map(String name) throws Exception {
        Field field = ClassMinionManager.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Map<UUID, Object>) field.get(manager);
    }
}
