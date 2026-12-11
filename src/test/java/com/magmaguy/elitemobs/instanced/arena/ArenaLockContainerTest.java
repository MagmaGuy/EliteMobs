package com.magmaguy.elitemobs.instanced.arena;

import com.magmaguy.elitemobs.config.customarenas.CustomArenasConfig;
import com.magmaguy.elitemobs.config.customarenas.CustomArenasConfigFields;
import com.magmaguy.elitemobs.instanced.MatchInstance;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * Pins {@code lockContainer}: an arena with its own bounds joins another arena's lock without
 * taking its region, and bad references are rejected the way {@code arenaContainer} rejects them.
 */
class ArenaLockContainerTest {
    private ServerMock server;
    private World world;
    private final Map<String, CustomArenasConfigFields> arenas = new HashMap<>();
    private Object previousArenas;

    @BeforeEach
    void setUp() throws Exception {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("arena_world");
        Field field = CustomArenasConfig.class.getDeclaredField("customArenas");
        field.setAccessible(true);
        previousArenas = field.get(null);
        field.set(null, arenas);
    }

    @AfterEach
    void tearDown() throws Exception {
        Field field = CustomArenasConfig.class.getDeclaredField("customArenas");
        field.setAccessible(true);
        field.set(null, previousArenas);
        MockBukkit.unmock();
    }

    private CustomArenasConfigFields arena(String filename, String arenaContainer, String lockContainer) {
        CustomArenasConfigFields fields = new CustomArenasConfigFields(filename, true);
        fields.setArenaContainer(arenaContainer);
        fields.setLockContainer(lockContainer);
        arenas.put(fields.getFilename(), fields);
        return fields;
    }

    @Test
    void anArenaWithoutReferencesOwnsItsLock() {
        CustomArenasConfigFields ring = arena("wood_league.yml", null, null);
        assertSame(ring, ArenaInstance.lockDefinition(ring));
    }

    @Test
    void arenaContainerRunsShareTheContainersLock() {
        CustomArenasConfigFields ring = arena("wood_league.yml", null, null);
        CustomArenasConfigFields trial = arena("class_trial.yml", "wood_league.yml", null);
        assertSame(ring, ArenaInstance.lockDefinition(trial));
    }

    @Test
    void lockContainerJoinsAnotherArenasLockButKeepsItsOwnBounds() {
        CustomArenasConfigFields ring = arena("wood_league.yml", null, null);
        CustomArenasConfigFields christmas = arena("christmas.yml", null, "wood_league.yml");
        assertSame(ring, ArenaInstance.lockDefinition(christmas));
        assertSame(christmas, ArenaInstance.geometryDefinition(christmas));
    }

    @Test
    void runsOfAnArenaThatJoinedALockShareThatLockToo() {
        CustomArenasConfigFields ring = arena("wood_league.yml", null, null);
        arena("christmas.yml", null, "wood_league.yml");
        CustomArenasConfigFields christmasHard = arena("christmas_hard.yml", "christmas.yml", null);
        assertSame(ring, ArenaInstance.lockDefinition(christmasHard));
    }

    @Test
    void lockContainerIsIgnoredBesideArenaContainer() {
        CustomArenasConfigFields ring = arena("wood_league.yml", null, null);
        arena("other_ring.yml", null, null);
        CustomArenasConfigFields trial = arena("class_trial.yml", "wood_league.yml", "other_ring.yml");
        assertSame(ring, ArenaInstance.lockDefinition(trial));
    }

    @Test
    void unknownAndCyclicLockReferencesAreRejected() {
        CustomArenasConfigFields lost = arena("lost.yml", null, "missing.yml");
        assertThrows(IllegalArgumentException.class, () -> ArenaInstance.lockDefinition(lost));
        CustomArenasConfigFields a = arena("a.yml", null, "b.yml");
        arena("b.yml", null, "a.yml");
        assertThrows(IllegalArgumentException.class, () -> ArenaInstance.lockDefinition(a));
        CustomArenasConfigFields self = arena("self.yml", null, "self.yml");
        assertThrows(IllegalArgumentException.class, () -> ArenaInstance.lockDefinition(self));
    }

    @Test
    void containersWithOneLockCannotBeOccupiedAtOnce() {
        ArenaLock lock = new ArenaLock();
        ArenaContainer ring = container("wood_league.yml", 0, lock);
        ArenaContainer christmas = container("christmas.yml", 0, lock);
        MatchInstance league = mock(MatchInstance.class);
        MatchInstance event = mock(MatchInstance.class);

        assertTrue(ring.acquire(league));
        assertFalse(christmas.availableTo(event));
        assertFalse(christmas.acquire(event));
        ring.release(league);
        assertTrue(christmas.acquire(event));
        assertFalse(ring.acquire(league));
        assertTrue(ring.occupied());
    }

    @Test
    void containersKeepTheirOwnRegions() {
        ArenaLock lock = new ArenaLock();
        ArenaContainer ring = container("wood_league.yml", 60, lock);
        ArenaContainer christmas = container("christmas.yml", 6, lock);
        Location belowTheRing = new Location(world, 0, 20, 0);
        assertFalse(ring.contains(belowTheRing));
        assertTrue(christmas.contains(belowTheRing));
    }

    private ArenaContainer container(String filename, double bottom, ArenaLock lock) {
        CustomArenasConfigFields fields = new CustomArenasConfigFields(filename, true);
        return new ArenaContainer(fields,
                new Location(world, -20, bottom, -20), new Location(world, 20, 90, 20),
                new Location(world, 0, 64, 0), new Location(world, 50, 64, 50), lock);
    }
}
