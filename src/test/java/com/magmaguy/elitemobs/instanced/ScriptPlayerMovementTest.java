package com.magmaguy.elitemobs.instanced;

import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pins the movement Lua powers and EliteScript use to move or turn players
 * ({@link InstancePlayerMovement#teleportFromScript}): an active participant moves and turns
 * inside their own match region without any permission, and nothing else about the teleport
 * guard changes.
 */
class ScriptPlayerMovementTest extends InstanceFixture {
    private EliteEntity bossIn(World world) {
        EliteEntity boss = mock(EliteEntity.class);
        when(boss.getLocation()).thenReturn(at(world, 2.5, 64, 2.5));
        return boss;
    }

    private MatchInstance ongoing(MatchInstance instance) {
        instance.addNewPlayer(alex);
        ticks(1);
        instance.countdownMatch();
        ticks(41);
        assertEquals(MatchInstance.InstancedRegionState.ONGOING, instance.getState());
        return instance;
    }

    @Test
    void anActiveParticipantMovesInsideTheirMatchWithTheGivenFacing() {
        ongoing(instance(1, 4));
        Location destination = new Location(instanceWorld, 6.5, 40, 6.5, 90f, 15f);
        assertTrue(InstancePlayerMovement.teleportFromScript(bossIn(instanceWorld), alex, destination));
        assertEquals(destination, alex.getLocation());
        assertEquals(90f, alex.getLocation().getYaw());
        assertEquals(15f, alex.getLocation().getPitch());
    }

    @Test
    void anActiveParticipantIsTurnedInPlace() {
        ongoing(instance(1, 4));
        Location turned = alex.getLocation();
        turned.setYaw(-45f);
        turned.setPitch(-20f);
        assertTrue(InstancePlayerMovement.teleportFromScript(bossIn(instanceWorld), alex, turned));
        assertEquals(-45f, alex.getLocation().getYaw());
        assertEquals(-20f, alex.getLocation().getPitch());
    }

    @Test
    void aScriptCannotTakeAParticipantOutOfTheirMatchWorld() {
        ongoing(instance(1, 4));
        assertFalse(InstancePlayerMovement.teleportFromScript(bossIn(instanceWorld), alex, overworld.getSpawnLocation()));
        assertEquals(instanceWorld, alex.getWorld());
    }

    @Test
    void aScriptCannotMoveAParticipantPastTheirMatchRegionInTheSameWorld() {
        ongoing(new BoxInstance(instanceWorld, start(), exit()));
        Location before = alex.getLocation();
        assertFalse(InstancePlayerMovement.teleportFromScript(bossIn(instanceWorld), alex, at(instanceWorld, 40.5, 64, 0.5)));
        assertEquals(before, alex.getLocation());
        assertTrue(InstancePlayerMovement.teleportFromScript(bossIn(instanceWorld), alex, at(instanceWorld, 8.5, 20, -8.5)));
    }

    @Test
    void aBossInAnotherWorldCannotMoveAParticipant() {
        ongoing(instance(1, 4));
        Location before = alex.getLocation();
        assertFalse(InstancePlayerMovement.teleportFromScript(bossIn(overworld), alex, at(instanceWorld, 6.5, 64, 6.5)));
        assertEquals(before, alex.getLocation());
    }

    @Test
    void aWaitingParticipantOutsideTheMatchIsNotPulledIn() {
        MatchInstance instance = instance(2, 4);
        instance.addNewPlayer(alex);
        alex.setLocation(at(overworld, 10.5, 64, 10.5));
        assertFalse(InstancePlayerMovement.teleportFromScript(bossIn(instanceWorld), alex, at(instanceWorld, 6.5, 64, 6.5)));
        assertEquals(overworld, alex.getWorld());
    }

    @Test
    void playersOutsideAnyMatchStillGetThePlainTeleportAcrossWorlds() {
        assertTrue(InstancePlayerMovement.teleportFromScript(bossIn(overworld), stranger, at(instanceWorld, 3.5, 64, 3.5)));
        assertEquals(instanceWorld, stranger.getWorld());
    }

    /** A match whose region is a 40-block box around the origin of its world. */
    static final class BoxInstance extends MatchInstance {
        BoxInstance(World world, Location start, Location exit) {
            super(start, exit, 1, 4);
            this.world = world;
        }

        @Override
        protected boolean isInRegion(Location location) {
            return location != null && world.equals(location.getWorld())
                    && Math.abs(location.getX()) <= 20 && Math.abs(location.getZ()) <= 20;
        }
    }
}
