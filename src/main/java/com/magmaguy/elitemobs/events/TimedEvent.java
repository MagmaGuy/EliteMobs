package com.magmaguy.elitemobs.events;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.CustomEventStartEvent;
import com.magmaguy.elitemobs.config.EventsConfig;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfig;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfigFields;
import com.magmaguy.elitemobs.mobconstructor.CustomSpawn;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.utils.EventCaller;
import com.magmaguy.elitemobs.utils.WeightedProbability;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class TimedEvent extends CustomEvent implements Listener {

    @Getter
    protected static List<TimedEvent> blueprintEvents = new ArrayList<>();
    protected static List<TimedEvent> timedEvents = new ArrayList<>();
    private static BukkitTask eventPickerTask = null;
    private static TimedEvent startingEvent;
    //stores the time of the last global trigger
    @Getter
    private static double nextEventTrigger = System.currentTimeMillis() + 5D * 60D * 1000D;
    @Getter
    private static double nextEventStartMinimum = System.currentTimeMillis();
    private final double localCooldown;
    private final double globalCooldown;
    private final double weight;
    private final String filename;
    private double nextLocalEventTrigger = 0;
    private CustomSpawn customSpawn;
    private boolean silentRetry = false;
    //True for an instance the event picker made, false for one /em event started
    private boolean timerPicked = false;
    //True once the bosses spawned. Until then the instance only waits for a place and time to spawn
    private boolean started = false;

    public TimedEvent(CustomEventsConfigFields customEventsConfigFields) {
        super(customEventsConfigFields);
        this.localCooldown = customEventsConfigFields.getLocalCooldown();
        this.globalCooldown = customEventsConfigFields.getGlobalCooldown();
        this.weight = customEventsConfigFields.getWeight();
        this.filename = customEventsConfigFields.getFilename();
    }

    public static void shutdown() {
        if (eventPickerTask != null && !eventPickerTask.isCancelled()) {
            eventPickerTask.cancel();
            eventPickerTask = null;
        }
        blueprintEvents.clear();
        timedEvents.clear();
        startingEvent = null;
    }

    public static void initializeBlueprintEvents() {
        //The setup also calls this after changing the setting. Events that already started run to their end
        if (eventPickerTask != null) eventPickerTask.cancel();
        eventPickerTask = null;
        blueprintEvents.clear();
        if (!EventsConfig.isTimedEventsEnabled()) {
            for (TimedEvent waiting : new ArrayList<>(timedEvents))
                if (waiting.timerPicked && !waiting.started) waiting.end();
            return;
        }
        for (CustomEventsConfigFields customEventsConfigFields : CustomEventsConfig.getCustomEvents().values())
            if (customEventsConfigFields.isEnabled() && customEventsConfigFields.getEventType() == EventType.TIMED)
                blueprintEvents.add(new TimedEvent(customEventsConfigFields));
        startEventPicker();
    }

    private static void startEventPicker() {
        eventPickerTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (Bukkit.getServer().getOnlinePlayers().isEmpty()) return;
                if (System.currentTimeMillis() < nextEventTrigger) return;
                pickEvent();
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 20L * 60L * 5L, 20L * 60L);
    }

    private static void pickEvent() {
        HashMap<String, Double> weighedProbabilities = new HashMap<>();
        for (TimedEvent timedEvent : blueprintEvents) {
            if (!timedEvent.startConditions.areValid()) continue;
            boolean isRunning = false;
            for (TimedEvent activeTimedEvent : timedEvents)
                if (activeTimedEvent != null &&
                        activeTimedEvent.getCustomEventsConfigFields().getFilename().equals(timedEvent.getCustomEventsConfigFields().getFilename())) {
                    isRunning = true;
                    break;
                }
            if (isRunning)
                continue;
            if (timedEvent.nextLocalEventTrigger < System.currentTimeMillis())
                weighedProbabilities.put(timedEvent.filename, timedEvent.weight);
        }
        String pickedEvent = WeightedProbability.pickWeighedProbability(weighedProbabilities);
        for (TimedEvent timedEvent : blueprintEvents)
            if (timedEvent.filename.equals(pickedEvent)) {
                abandonWaitingPicks();
                timedEvent.nextLocalEventTrigger = System.currentTimeMillis() + timedEvent.localCooldown * 60 * 1000;
                timedEvent.instantiateEvent(true);
                return;
            }
    }

    /**
     * One picked event waits at a time. Picks made while no player was where an event can spawn used to pile up,
     * one per event file, and start back to back once a player entered a valid world. A pick that has not
     * started by the next pick is dropped for it. Events started with /em event are left alone.
     */
    private static void abandonWaitingPicks() {
        for (TimedEvent waiting : new ArrayList<>(timedEvents)) {
            if (waiting == null || !waiting.timerPicked || waiting.started) continue;
            waiting.end();
            Logger.info("Event " + waiting.filename + " found no place to start and gave way to the next pick.");
        }
    }

    @Override
    public void end() {
        if (started) {
            super.end();
            return;
        }
        //It only waited for a place to start, so there is no end message or command to run
        if (customSpawn != null) customSpawn.setKeepTrying(false);
        timedEvents.remove(this);
        //It never ran, so its file owes no local cooldown
        if (timerPicked) setLocalCooldown(0);
    }

    private void setLocalCooldown(double nextTrigger) {
        for (TimedEvent blueprint : blueprintEvents)
            if (blueprint.filename.equals(filename)) blueprint.nextLocalEventTrigger = nextTrigger;
    }

    public EventStartResult instantiateEvent() {
        return instantiateEvent(false);
    }

    private EventStartResult instantiateEvent(boolean pickedByTimer) {
        TimedEvent timedEvent = new TimedEvent(customEventsConfigFields);
        timedEvent.timerPicked = pickedByTimer;
        CustomEventStartEvent customEventStartEvent = new CustomEventStartEvent(timedEvent);
        new EventCaller(customEventStartEvent);
        if (customEventStartEvent.isCancelled()) {
            Logger.warn("Event " + getCustomEventsConfigFields().getFilename() + " was cancelled by another plugin.");
            return EventStartResult.CANCELLED_BY_PLUGIN;
        }

        String spawnType = customEventsConfigFields.getSpawnType();
        if (spawnType == null || spawnType.isEmpty()) {
            Logger.warn("Event " + getCustomEventsConfigFields().getFilename() + " has no spawnType set! Add a valid custom spawn filename to the event config.");
            return EventStartResult.NO_SPAWN_TYPE;
        }

        timedEvent.customSpawn = new CustomSpawn(spawnType,
                customEventsConfigFields.getBossFilenames(),
                timedEvent);

        //Failed to initialize event
        if (timedEvent.customSpawn.getCustomSpawnConfigFields() == null) {
            Logger.warn("Event " + getCustomEventsConfigFields().getFilename() + " failed to start because its spawnType '" + spawnType + "' is not a valid custom spawn file. Make sure the file exists in the customspawns folder and is enabled.");
            return EventStartResult.INVALID_SPAWN_TYPE;
        }

        if (timedEvent.customSpawn.getCustomBossEntities().isEmpty()) {
            Logger.warn("Event " + getCustomEventsConfigFields().getFilename() + " failed to start because none of its boss filenames are valid: " + customEventsConfigFields.getBossFilenames());
            return EventStartResult.NO_VALID_BOSSES;
        }

        Logger.info("Event " + getCustomEventsConfigFields().getFilename() + " has been queued!");

        //This handles the elitemobs-events flag
        timedEvent.customSpawn.setEvent(true);

        //Note: this will finish running at an arbitrary time in the future
        timedEvent.customSpawn.queueSpawn();

        //global cooldown - 60 seconds right now
        setNextEventTrigger();

        timedEvents.add(timedEvent);
        return EventStartResult.SUCCESS;
    }

    /**
     * Just because the event is instantiated, does not necessarily mean it started. If the spawn isn't instant, then
     * it needs to be queued for a later date. If the spawn is instant but no valid location can be found, it should retry
     * on a delay.
     */
    public enum EventStartResult {
        SUCCESS,
        CANCELLED_BY_PLUGIN,
        NO_SPAWN_TYPE,
        INVALID_SPAWN_TYPE,
        NO_VALID_BOSSES
    }

    private void setNextEventTrigger() {
        setNextEventTrigger(globalCooldown);
    }

    private void setNextEventTrigger(double timeMinutes) {
        nextEventTrigger = System.currentTimeMillis() + timeMinutes * 60 * 1000;
    }

    /**
     * Reserves the synchronous spawn attempt, including any callbacks fired by the native spawn.
     * A failed attempt releases the reservation without starting the minimum cooldown.
     */
    public boolean trySpawn(Runnable spawnAttempt) {
        if (startingEvent != null || !startConditions.areValid()
                || System.currentTimeMillis() < nextEventStartMinimum) return false;
        startingEvent = this;
        try {
            spawnAttempt.run();
            return true;
        } finally {
            startingEvent = null;
        }
    }

    /**
     * Queues an event to start when the start conditions are met
     */
    public void queueEvent() {
        this.primaryEliteMobs = customSpawn.getCustomBossEntities();
        setEventStartLocation(customSpawn.getSpawnLocation());

        for (CustomBossEntity customBossEntity : primaryEliteMobs)
            if (!customBossEntity.exists()) {
                if (!silentRetry) {
                    Logger.info("Boss " + customBossEntity.getCustomBossesConfigFields().getFilename() + " for event " +
                            getCustomEventsConfigFields().getFilename() + " wasn't considered to be valid. Trying spawn again .");
                    Logger.info("Note: further failures will be silent. EliteMobs can only predict WorldGuard protections," +
                            " so it will keep trying to spawn things until plugins preventing spawning allow it to do so. This might take a while.");
                    silentRetry = true;
                }

                Bukkit.getScheduler().runTaskLater(MetadataHandler.PLUGIN, () -> {
                    customSpawn.setSpawnLocation(null);
                    customSpawn.queueSpawn();
                }, 1);
                return;
            }

        primaryEliteMobs.forEach(CustomBossEntity::announceSpawn);

        started = true;
        start();
        //Commit cooldowns only after the event has successfully started.
        setNextEventTrigger();
        nextEventStartMinimum = System.currentTimeMillis() + (EventsConfig.getTimedEventMinimumCooldown() * 60 * 1000D);
    }

    @Override
    public void startModifiers() {
        //Start cooldown for the blueprints, not the instantiated event because that one will be deleted at the end of its runtime
        setLocalCooldown(System.currentTimeMillis() + localCooldown * 60000);
    }

    @Override
    public void eventWatchdog() {
        //No specific checks are currently required while the timed event occurs
    }

    @Override
    public void endModifiers() {
        timedEvents.remove(this);
    }
}
