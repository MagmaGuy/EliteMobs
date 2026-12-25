package com.magmaguy.elitemobs.powers.scripts;

import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.powers.scripts.enums.TargetType;
import com.magmaguy.magmacore.scripting.zones.Shape;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.IdentityHashMap;
import java.util.function.Supplier;

public class ScriptActionData {
    // Targets are reusable definitions. Waits, repeats and their snapshots belong to this invocation.
    private final Map<ScriptTargets, List<Location>> locationSnapshots = new IdentityHashMap<>();
    private final Map<ScriptTargets, Supplier<Collection<Location>>> unlistedLocations = new IdentityHashMap<>();
    private final Map<ScriptTargets, List<?>> inheritedTargets = new IdentityHashMap<>();

    List<Location> locationSnapshot(ScriptTargets targets) {
        // Removed first, because the list is made through the same targets.
        Supplier<Collection<Location>> unlisted = unlistedLocations.remove(targets);
        if (unlisted != null) captureLocations(targets, unlisted.get());
        List<Location> snapshot = locationSnapshots.get(targets);
        return snapshot == null ? null : snapshot.stream().map(Location::clone)
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    void captureLocations(ScriptTargets targets, Collection<Location> locations) {
        locationSnapshots.putIfAbsent(targets, locations.stream().map(Location::clone).toList());
    }

    /**
     * For a zone that is already fixed: its positions are only listed when an action asks for them. Most actions want the
     * creatures inside, and a sphere of 200 blocks has 33 million positions, which froze the server.
     */
    void captureLocationsOnDemand(ScriptTargets targets, Supplier<Collection<Location>> locations) {
        if (!locationSnapshots.containsKey(targets)) unlistedLocations.putIfAbsent(targets, locations);
    }

    List<?> inheritedTargets(ScriptTargets targets) {
        List<?> snapshot = inheritedTargets.get(targets);
        return snapshot == null ? null : copyTargets(snapshot);
    }

    void captureInheritedTargets(ScriptTargets targets, List<?> values) {
        inheritedTargets.put(targets, copyTargets(values));
    }

    /** The elite that owns this target, or null when it is not an elite. */
    public EliteEntity eliteOf(Entity target) {
        return eliteOf(eliteEntity, target);
    }

    /**
     * Spawn scripts run inside EliteMobSpawnEvent, before EntityTracker publishes their elite, so the script's own
     * elite is matched by its body before the tracker is asked.
     */
    static EliteEntity eliteOf(EliteEntity actor, Entity target) {
        if (actor != null && target != null
                && (actor.getLivingEntity() == target || actor.getUnsyncedLivingEntity() == target)) return actor;
        return target == null ? null : EntityTracker.getEliteMobEntity(target);
    }

    private static List<?> copyTargets(List<?> targets) {
        return targets.stream().map(target -> target instanceof Location location ? location.clone() : target)
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    @Getter
    private final TargetType targetType;
    @Getter
    private final ScriptTargets scriptTargets;
    @Getter
    private EliteEntity eliteEntity;
    @Getter
    private LivingEntity directTarget = null;
    @Getter
    private Location landingLocation = null;
    @Getter
    private ScriptZone scriptZone = null;
    @Getter
    @Setter
    private ScriptActionData inheritedScriptActionData = null;
    @Getter
    private Event event;

    /** Nested RUN_SCRIPT actions retain the event that admitted the original action. */
    boolean originatesFromDeath() {
        for (ScriptActionData data = this; data != null; data = data.inheritedScriptActionData) {
            if (data.event != null) return data.event instanceof EliteMobDeathEvent;
        }
        return false;
    }

    // Set on an invocation still queued when its boss died; RUN_SCRIPT children inherit both through the chain.
    private boolean queuedBeforeOwnerDeath;
    private Location ownerDeathLocation;

    /** Records that this invocation outlives its boss, and where the boss's body was when it died. */
    void survivedOwnerDeath(Location deathLocation, boolean queuedBeforeDeath) {
        if (queuedBeforeDeath) queuedBeforeOwnerDeath = true;
        if (ownerDeathLocation == null && deathLocation != null) ownerDeathLocation = deathLocation.clone();
    }

    /** True when this invocation, or the one that ran it, was already waiting when the boss died. */
    boolean queuedBeforeOwnerDeath() {
        for (ScriptActionData data = this; data != null; data = data.inheritedScriptActionData) {
            if (data.queuedBeforeOwnerDeath) return true;
        }
        return false;
    }

    /** Death scripts and work queued before the death may both finish after the boss is gone. */
    boolean mayRunAfterOwnerDeath() {
        return originatesFromDeath() || queuedBeforeOwnerDeath();
    }

    /**
     * The boss's location for resolving same_as_boss worlds and nearby targets. A dead boss keeps
     * reporting where it died; when it no longer reports any location, work that outlived the death
     * falls back to the location recorded at the death. Returns null when that world is unloaded.
     */
    Location bossLocation() {
        Location current = eliteEntity == null ? null : eliteEntity.getLocation();
        if (current != null) return current;
        for (ScriptActionData data = this; data != null; data = data.inheritedScriptActionData) {
            if (data.ownerDeathLocation != null)
                return data.ownerDeathLocation.isWorldLoaded() ? data.ownerDeathLocation.clone() : null;
        }
        return null;
    }

    /** Each action owns its targets, so this identifies a RUN_SCRIPT cycle without another registry. */
    boolean repeatsActionInChain() {
        for (ScriptActionData data = inheritedScriptActionData; data != null; data = data.inheritedScriptActionData) {
            if (data.scriptTargets == scriptTargets) return true;
        }
        return false;
    }

    //This allows shapes to be cached in a way that is isolated to each script without contaminating scripts
    @Getter
    @Setter
    private List<Shape> shapesCachedByTarget;


    public ScriptActionData(EliteEntity eliteEntity, LivingEntity directTarget, ScriptTargets scriptTargets, Event event) {
        this.eliteEntity = eliteEntity;
        this.directTarget = directTarget;
        this.scriptTargets = scriptTargets;
        //This stores the cache shape
        this.targetType = scriptTargets.getTargetBlueprint().getTargetType();
        this.event = event;
    }

    public ScriptActionData(EliteEntity eliteEntity, LivingEntity directTarget, ScriptTargets scriptTargets, ScriptZone scriptZone, Event event) {
        this.eliteEntity = eliteEntity;
        this.directTarget = directTarget;
        this.scriptTargets = scriptTargets;
        //This stores the cache shape
        this.targetType = scriptTargets.getTargetBlueprint().getTargetType();
        this.scriptZone = scriptZone;
        this.event = event;
    }

    //Used by actions that call scripts
    public ScriptActionData(ScriptTargets scriptTargets, ScriptZone scriptZone, ScriptActionData inheritedScriptActionData) {
        this.eliteEntity = inheritedScriptActionData.getEliteEntity();
        this.directTarget = inheritedScriptActionData.getDirectTarget();
        this.scriptTargets = scriptTargets;
        //This stores the cache shape
        this.targetType = scriptTargets.getTargetBlueprint().getTargetType();
        this.scriptZone = scriptZone;
        this.inheritedScriptActionData = inheritedScriptActionData;
        this.landingLocation = inheritedScriptActionData.getLandingLocation();
    }

    //Used for the zone enter and leave, can't use direct targets
    public ScriptActionData(EliteEntity eliteEntity, ScriptTargets scriptTargets, ScriptZone scriptZone) {
        this.eliteEntity = eliteEntity;
        this.scriptTargets = scriptTargets;
        //This stores the cache shape
        this.targetType = scriptTargets.getTargetBlueprint().getTargetType();
        this.scriptZone = scriptZone;
    }

    //For data with landing locations
    public ScriptActionData(ScriptTargets scriptTargets, ScriptZone scriptZone, ScriptActionData inheritedScriptActionData, Location landingLocation) {
        this.eliteEntity = inheritedScriptActionData.getEliteEntity();
        this.directTarget = inheritedScriptActionData.getDirectTarget();
        this.scriptTargets = scriptTargets;
        //This stores the cache shape
        this.targetType = scriptTargets.getTargetBlueprint().getTargetType();
        this.scriptZone = scriptZone;
        this.inheritedScriptActionData = inheritedScriptActionData;
        this.landingLocation = landingLocation;
    }
}
