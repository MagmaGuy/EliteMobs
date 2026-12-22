package com.magmaguy.elitemobs.powers.scripts;

import com.magmaguy.elitemobs.playerdata.database.PlayerData;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteDamageEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.collateralminecraftchanges.LightningSpawnBypass;
import com.magmaguy.elitemobs.combatsystem.CombatDamageContext;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.instanced.MatchInstance;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.pathfinding.Navigation;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import com.magmaguy.elitemobs.presentation.actionbar.ActionBarCompositor;
import com.magmaguy.elitemobs.powers.meta.CustomSummonPower;
import com.magmaguy.elitemobs.powers.scripts.caching.ScriptActionBlueprint;
import com.magmaguy.elitemobs.powers.scripts.enums.ActionType;
import com.magmaguy.elitemobs.powers.scripts.enums.TargetType;
import com.magmaguy.elitemobs.utils.BossBarOrderManager;
import com.magmaguy.elitemobs.utils.GameClock;
import com.magmaguy.magmacore.util.AttributeManager;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import org.bukkit.*;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Handles the execution of script actions for EliteMobs.
 * This class interprets the script blueprints and executes the corresponding actions.
 */
public class ScriptAction {

    private static final int DEFAULT_BOSS_BAR_DURATION_TICKS = 100;

    /**
     * Hard limit on how long any script action may keep running after its boss dies: death scripts,
     * their RUN_SCRIPT chains and repeats, and waited actions queued before the death. The longest
     * shipped post-death sequence is The Steamworks' 2-minute slow-fall barrier (2,460 ticks).
     */
    public static final int MAX_POST_DEATH_TICKS = 3600;
    // One warning per action definition, so a boss that dies often does not flood the console.
    private static final Set<String> postDeathCapWarnings = ConcurrentHashMap.newKeySet();

    /**
     * A thread-safe set of player UUIDs who are currently invulnerable due to scripts.
     */
    @Getter
    private static final Set<UUID> invulnerablePlayers = ConcurrentHashMap.newKeySet();

    @Getter
    private final ScriptActionBlueprint blueprint;
    private final ScriptTargets scriptTargets;
    private final ScriptConditions scriptConditions;
    private final ScriptParticles scriptParticles;
    @Getter
    private final Map<String, ScriptExecutable> eliteScriptMap;
    private final ScriptRuntimeOwner runtimeOwner;
    private final ScriptTargets finalScriptTargets;
    private final ScriptWorldActionExecutor worldActions;
    private final Set<ScheduledAction> scheduledActions = new HashSet<>();
    private boolean closed;
    private boolean finishDeathActions;
    private long ownerDeathTick = -1L;

    /**
     * Constructs a new ScriptAction with the given blueprint, script map, and elite script.
     *
     * @param blueprint      The blueprint defining this action.
     * @param eliteScriptMap Map of script names to executable scripts.
     * @param runtimeOwner   The script runtime owner associated with this action.
     */
    public ScriptAction(ScriptActionBlueprint blueprint, Map<String, ScriptExecutable> eliteScriptMap, ScriptRuntimeOwner runtimeOwner) {
        this.blueprint = blueprint;
        this.scriptTargets = new ScriptTargets(blueprint.getScriptTargets(), runtimeOwner);
        this.finalScriptTargets = blueprint.getFinalTarget() != null
                ? new ScriptTargets(blueprint.getFinalTarget(), runtimeOwner)
                : null;
        this.scriptConditions = new ScriptConditions(blueprint.getConditionsBlueprint(), runtimeOwner, true);
        this.scriptParticles = new ScriptParticles(blueprint.getScriptParticlesBlueprint());
        this.eliteScriptMap = eliteScriptMap;
        this.runtimeOwner = runtimeOwner;
        this.worldActions = new ScriptWorldActionExecutor(this);
    }

    private static final ThreadLocal<Integer> scriptDamageDepth = ThreadLocal.withInitial(() -> 0);

    /**
     * Executes the script action based on the provided EliteEntity, target, and event.
     *
     * @param eliteEntity  The EliteEntity executing the script.
     * @param directTarget The direct target from the event that triggered the script.
     * @param event        The event that caused the script to run.
     */
    public void runScript(EliteEntity eliteEntity, LivingEntity directTarget, Event event) {
        if (blueprint.getActionType() == null) {
            Logger.warn("Script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename()
                    + "' does not have a valid action! Every action must define a valid action for the script to work.");
            return;
        }

        ScriptActionData scriptActionData = new ScriptActionData(eliteEntity, directTarget, scriptTargets, runtimeOwner.getScriptZone(), event);
        scriptTask(scriptActionData);
    }

    /**
     * Executes the script action using data from a previous script action.
     *
     * @param previousScriptActionData The data from the previous script action.
     */
    public void runScript(ScriptActionData previousScriptActionData) {
        if (blueprint.getActionType() == null) {
            Logger.warn("Script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename()
                    + "' does not have a valid action! Every action must define a valid action for the script to work.");
            return;
        }

        ScriptActionData scriptActionData = new ScriptActionData(scriptTargets, runtimeOwner.getScriptZone(), previousScriptActionData);
        scriptTask(scriptActionData);
    }

    /**
     * Executes the script action upon landing, using data from a previous script action.
     *
     * @param previousScriptActionData The data from the previous script action.
     * @param landingLocation          The location where the action should be executed.
     */
    public void runScript(ScriptActionData previousScriptActionData, Location landingLocation) {
        ScriptActionData scriptActionData = new ScriptActionData(scriptTargets, runtimeOwner.getScriptZone(), previousScriptActionData, landingLocation);
        scriptTask(scriptActionData);
    }

    /**
     * Schedules and executes the script action, handling delays and repeats.
     *
     * @param scriptActionData The data for the script action.
     */
    private void scriptTask(ScriptActionData scriptActionData) {
        if (powerSuppressed(scriptActionData)) return;
        scriptTargets.cacheTargets(scriptActionData);
        if (finalScriptTargets != null) {
            finalScriptTargets.cacheTargets(scriptActionData);
        }

        if (blueprint.getWait().getValue() > 0) {
            new ScheduledAction(scriptActionData) {
                @Override
                protected void runAction() {
                    cancel();
                    runScriptTask(scriptActionData);
                }
            }.schedule(blueprint.getWait().getValue(), 1L);
        } else {
            runScriptTask(scriptActionData);
        }
    }

    /**
     * Executes the script action, handling repeating tasks if necessary.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runScriptTask(ScriptActionData scriptActionData) {
        if (powerSuppressed(scriptActionData)) return;
        if (blueprint.getRepeatEvery().getValue() > 0) {
            // If it's a repeating task, schedule it accordingly.
            new ScheduledAction(scriptActionData) {
                int counter = 0;

                @Override
                protected void runAction() {
                    counter++;

                    if (blueprint.getTimes().getValue() > 0 && counter > blueprint.getTimes().getValue()) {
                        cancel();
                        return;
                    }

                    if (blueprint.getTimes().getValue() < 0 && !scriptActionData.getEliteEntity().isValid()) {
                        cancel();
                        return;
                    }

                    //Cancel if the entity's world is no longer loaded (e.g. world/chunk unloaded)
                    Location entityLocation = scriptActionData.bossLocation();
                    if (entityLocation == null || entityLocation.getWorld() == null) {
                        cancel();
                        return;
                    }

                    // Cancel if a zone shape's center has lost its world (e.g. the
                    // referenced world was unloaded and its weak reference got cleared).
                    // Without this, ScriptZone#filterByElite/Player/Living would log
                    // "World is null" once per shape per tick forever while this task
                    // keeps ticking with no useful work.
                    if (zoneOriginWorldLost(scriptActionData)) {
                        Logger.warn("Cancelling repeating script action '"
                                + blueprint.getScriptName() + "' in '"
                                + blueprint.getScriptFilename()
                                + "' — zone shape origin world is null.");
                        cancel();
                        return;
                    }

                    if (blueprint.getConditionsBlueprint() != null
                            && !scriptConditions.meetsActionConditions(scriptActionData)) {
                        cancel();
                        return;
                    }

                    runActions(scriptActionData);
                }
            }.schedule(0, blueprint.getRepeatEvery().getValue());
        } else {
            if (blueprint.getConditionsBlueprint() != null
                    && !scriptConditions.meetsActionConditions(scriptActionData)) {
                return;
            }
            runActions(scriptActionData);
        }
    }

    private boolean zoneOriginWorldLost(ScriptActionData data) {
        if (!blueprint.getScriptTargets().isZoneTarget()) return false;
        ScriptActionData zoneData = scriptTargets.resolveZoneData(data);
        return zoneData.getScriptZone().originWorldLost(zoneData);
    }

    /**
     * Routes the action type to the corresponding action execution method.
     *
     * @param scriptActionData The data for the current action.
     */
    private void runActions(ScriptActionData scriptActionData) {
        if (powerSuppressed(scriptActionData)) return;
        if (blueprint.getActionType() == null) {
            Logger.warn("Failed to determine action type in script '"
                    + blueprint.getScriptName() + "' for file '" + blueprint.getScriptFilename() + "'");
            return;
        }

        switch (blueprint.getActionType()) {
            case TELEPORT -> runTeleport(scriptActionData);
            case MESSAGE -> runMessage(scriptActionData);
            case ACTION_BAR_MESSAGE -> runActionBarMessage(scriptActionData);
            case TITLE_MESSAGE -> runTitleMessage(scriptActionData);
            case BOSS_BAR_MESSAGE -> runBossBarMessage(scriptActionData);
            case POTION_EFFECT -> runPotionEffect(scriptActionData);
            case DAMAGE -> runDamage(scriptActionData);
            case SET_ON_FIRE -> runSetOnFire(scriptActionData);
            case VISUAL_FREEZE -> runVisualFreeze(scriptActionData);
            case PLACE_BLOCK -> runPlaceBlock(scriptActionData);
            case RUN_COMMAND_AS_PLAYER -> runPlayerCommand(scriptActionData);
            case RUN_COMMAND_AS_CONSOLE -> runConsoleCommand(scriptActionData);
            case STRIKE_LIGHTNING -> worldActions.runStrikeLightning(scriptActionData);
            case SPAWN_PARTICLE -> worldActions.runSpawnParticle(scriptActionData);
            case SET_MOB_AI -> worldActions.runSetMobAI(scriptActionData);
            case SET_MOB_AWARE -> worldActions.runSetMobAware(scriptActionData);
            case PLAY_SOUND -> worldActions.runPlaySound(scriptActionData);
            case PUSH -> worldActions.runPush(scriptActionData);
            case SUMMON_REINFORCEMENT -> worldActions.runSummonReinforcement(scriptActionData);
            case RUN_SCRIPT -> runAdditionalScripts(scriptActionData);
            case SPAWN_FIREWORKS -> worldActions.runSpawnFireworks(scriptActionData);
            case MAKE_INVULNERABLE -> worldActions.runMakeInvulnerable(scriptActionData);
            case TAG -> worldActions.runTag(scriptActionData);
            case UNTAG -> worldActions.runUntag(scriptActionData);
            case SET_TIME -> worldActions.runSetTime(scriptActionData);
            case SET_WEATHER -> worldActions.runSetWeather(scriptActionData);
            case PLAY_ANIMATION -> runPlayAnimation(scriptActionData);
            case SPAWN_FALLING_BLOCK -> runSpawnFallingBlock(scriptActionData);
            case MODIFY_DAMAGE -> runModifyDamage(scriptActionData);
            case SUMMON_ENTITY -> runSummonEntity(scriptActionData);
            case NAVIGATE -> runNavigate(scriptActionData);
            case SCALE -> runScale(scriptActionData);
            case SET_FACING, SET_MATCH_FACING -> setFacing(scriptActionData);
            case HEAL -> runHeal(scriptActionData);
            case REMOVE_ELITE -> runRemoveElite(scriptActionData);
            default -> Logger.warn("Unknown action type '"
                    + blueprint.getActionType() + "' in script '"
                    + blueprint.getScriptName() + "' for file '" + blueprint.getScriptFilename() + "'");
        }

        if (!blueprint.getActionType().equals(ActionType.RUN_SCRIPT)) {
            runAdditionalScripts(scriptActionData);
        }
    }

    private boolean powerSuppressed(ScriptActionData scriptActionData) {
        return scriptActionData == null
                || scriptActionData.getEliteEntity() == null
                || (closed && !canFinishAfterDeath(scriptActionData))
                || scriptActionData.getEliteEntity().getPowerSuppression().isSuppressed();
    }

    /**
     * After a death, death scripts may finish their finite chains, and a non-repeating action that was
     * already waiting may still run, as it did before 10.9.5. Content such as The Quarry summons the boss
     * that opens the next room from a waited action, so dropping it at death softlocked the dungeon.
     * Nothing runs past {@link #MAX_POST_DEATH_TICKS}.
     */
    private boolean canFinishAfterDeath(ScriptActionData data) {
        if (!finishDeathActions || data == null) return false;
        boolean repeats = blueprint.getRepeatEvery().getValue() > 0;
        boolean admitted = data.originatesFromDeath() || (data.queuedBeforeOwnerDeath() && !repeats);
        if (!admitted || data.repeatsActionInChain() || !sourceWorldIsLoaded(data)
                || (repeats && blueprint.getTimes().getValue() <= 0)) return false;
        if (!postDeathWindowExpired()) return true;
        warnPostDeathCap();
        return false;
    }

    private boolean postDeathWindowExpired() {
        if (ownerDeathTick < 0) return false;
        long elapsed = GameClock.getCurrentTick() - ownerDeathTick;
        // A negative span means the clock restarted with the plugin; nothing from before may continue.
        return elapsed < 0 || elapsed >= MAX_POST_DEATH_TICKS;
    }

    private void warnPostDeathCap() {
        String key = blueprint.getScriptFilename() + "|" + blueprint.getScriptName() + "|" + blueprint.getActionType();
        if (!postDeathCapWarnings.add(key)) return;
        Logger.warn("Stopped action " + blueprint.getActionType() + " in script '" + blueprint.getScriptName()
                + "' of '" + blueprint.getScriptFilename() + "' because its boss died more than "
                + MAX_POST_DEATH_TICKS + " ticks ago. Actions may run for at most " + MAX_POST_DEATH_TICKS
                + " ticks after their boss dies. This warning is shown once per action.");
    }

    private boolean sourceWorldIsLoaded(ScriptActionData data) {
        Location location = data.bossLocation();
        return location != null && location.getWorld() != null
                && Bukkit.getWorld(location.getWorld().getUID()) != null;
    }

    /** Marks a pending invocation that outlives the death and pins where the boss died for its targets. */
    private void keepThroughDeath(ScriptActionData data) {
        if (data == null || data.getEliteEntity() == null) return;
        boolean queuedBeforeDeath = !data.originatesFromDeath() && blueprint.getRepeatEvery().getValue() <= 0;
        data.survivedOwnerDeath(data.getEliteEntity().getLocation(), queuedBeforeDeath);
    }

    /** Landing callbacks still belong to the action that launched them, even after its owner resumes. */
    boolean canRunContinuation(ScriptActionData data) {
        return !powerSuppressed(data);
    }

    /**
     * A phase switch keeps the logical boss alive, so entity validity cannot own these callbacks.
     * Cancel them with this action; temporary-state restoration tasks retain their existing lifetime.
     * On death, work admitted by {@link #canFinishAfterDeath} keeps running inside the post-death window.
     */
    void close(boolean finishDeathActions) {
        boolean firstDeathClose = finishDeathActions && !closed;
        this.finishDeathActions = finishDeathActions && (!closed || this.finishDeathActions);
        closed = true;
        if (firstDeathClose) ownerDeathTick = GameClock.getCurrentTick();
        for (ScheduledAction action : new ArrayList<>(scheduledActions)) {
            if (this.finishDeathActions) keepThroughDeath(action.data);
            if (!canFinishAfterDeath(action.data)) action.cancel();
        }
    }

    private abstract class ScheduledAction extends BukkitRunnable {
        private final ScriptActionData data;

        private ScheduledAction(ScriptActionData data) {
            this.data = data;
        }

        final void schedule(long delay, long period) {
            if (closed && !canFinishAfterDeath(data)) return;
            scheduledActions.add(this);
            try {
                runTaskTimer(MetadataHandler.PLUGIN, delay, period);
            } catch (RuntimeException | Error failure) {
                scheduledActions.remove(this);
                throw failure;
            }
        }

        @Override
        public final void run() {
            if (closed && !canFinishAfterDeath(data)) {
                cancel();
                return;
            }
            if (powerSuppressed(data)) return;
            try {
                runAction();
            } catch (RuntimeException | Error failure) {
                cancel();
                throw failure;
            }
        }

        protected abstract void runAction();

        @Override
        public synchronized void cancel() throws IllegalStateException {
            try {
                super.cancel();
            } finally {
                scheduledActions.remove(this);
            }
        }
    }

    /**
     * Retrieves and validates the target living entities based on the script conditions.
     *
     * @param scriptActionData The data for the script action.
     * @return A collection of validated living entities.
     */
    protected Collection<LivingEntity> getTargets(ScriptActionData scriptActionData) {
        Collection<LivingEntity> livingTargets = scriptConditions.validateEntities(scriptActionData, scriptTargets.getTargetEntities(scriptActionData));
        if (closed) livingTargets = withoutDeadBoss(livingTargets, scriptActionData);
        scriptTargets.setAnonymousTargets(new ArrayList<>(livingTargets), scriptActionData);
        if (blueprint.isDebug()) {
            livingTargets.forEach(livingTarget -> Logger.showLocation(livingTarget.getLocation()));
        }
        return livingTargets;
    }

    /**
     * Effects aimed at the boss itself are skipped once it is dead. Location-based actions still use its
     * body's position, and SET_WEATHER only reads the target's world, so it keeps the body.
     */
    private Collection<LivingEntity> withoutDeadBoss(Collection<LivingEntity> targets, ScriptActionData data) {
        if (blueprint.getActionType() == ActionType.SET_WEATHER || data.getEliteEntity() == null) return targets;
        LivingEntity body = data.getEliteEntity().getUnsyncedLivingEntity();
        if (body == null || body.isValid()) return targets;
        UUID bodyId = body.getUniqueId();
        List<LivingEntity> remaining = new ArrayList<>(targets);
        remaining.removeIf(target -> target == body || target.getUniqueId().equals(bodyId));
        return remaining;
    }

    /**
     * Retrieves and validates the target locations based on the script conditions.
     *
     * @param scriptActionData The data for the script action.
     * @return A collection of validated locations.
     */
    protected Collection<Location> getLocationTargets(ScriptActionData scriptActionData) {
        Collection<Location> locationTargets = scriptConditions.validateLocations(scriptActionData, scriptTargets.getTargetLocations(scriptActionData));
        scriptTargets.setAnonymousTargets(new ArrayList<>(locationTargets), scriptActionData);
        if (blueprint.isDebug()) {
            locationTargets.forEach(Logger::showLocation);
        }
        return locationTargets;
    }

    /**
     * Retrieves and validates the final target locations based on the script conditions.
     *
     * @param scriptActionData The data for the script action.
     * @return A collection of validated final locations.
     */
    protected Collection<Location> getFinalLocationTargets(ScriptActionData scriptActionData) {
        if (finalScriptTargets == null) {
            return Collections.emptyList();
        }
        Collection<Location> locationTargets = scriptConditions.validateLocations(scriptActionData, finalScriptTargets.getTargetLocations(scriptActionData));
        finalScriptTargets.setAnonymousTargets(new ArrayList<>(locationTargets), scriptActionData);
        if (blueprint.isDebug()) {
            locationTargets.forEach(Logger::showLocation);
        }
        return locationTargets;
    }

    ScriptParticles scriptParticles() {
        return scriptParticles;
    }

    ScriptRuntimeOwner runtimeOwner() {
        return runtimeOwner;
    }

    /**
     * Teleports targets to the destination specified in the final script targets.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runTeleport(ScriptActionData scriptActionData) {
        Collection<LivingEntity> targets = getTargets(scriptActionData);
        Collection<Location> destinations = getFinalLocationTargets(scriptActionData);

        if (destinations.isEmpty()) {
            Logger.warn("Failed to get teleport destination for script '" + blueprint.getScriptName() + "' because there is no set FinalTarget!");
            return;
        }

        Location destination = destinations.iterator().next();

        targets.forEach(target -> {
            try {
                if (target instanceof Player player && PlayerData.getMatchInstance(player) != null) {
                    if (com.magmaguy.elitemobs.instanced.InstanceEffectPolicy.canAffect(scriptActionData.getEliteEntity(), player))
                        com.magmaguy.elitemobs.instanced.InstancePlayerMovement.teleportForMatch(
                                player, destination, PlayerData.getMatchInstance(player), false);
                } else target.teleport(destination);
            } catch (Exception e) {
                Logger.warn("Failed to teleport entity '" + target.getName() + "' in script '" + blueprint.getScriptName() + "': " + e.getMessage());
            }
        });
    }

    /**
     * Sends a chat message to the target entities.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runMessage(ScriptActionData scriptActionData) {
        String message = ChatColorConverter.convert(parsePlaceholders(scriptActionData, blueprint.getSValue()));
        getTargets(scriptActionData).forEach(target -> target.sendMessage(message));
    }

    /**
     * Sends a title message to the target players.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runTitleMessage(ScriptActionData scriptActionData) {
        if (blueprint.getTitle().isEmpty() && blueprint.getSubtitle().isEmpty()) {
            Logger.warn("TITLE_MESSAGE action does not have any titles or subtitles for script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            return;
        }
        String title = ChatColorConverter.convert(parsePlaceholders(scriptActionData, blueprint.getTitle()));
        String subtitle = ChatColorConverter.convert(parsePlaceholders(scriptActionData, blueprint.getSubtitle()));
        getTargets(scriptActionData).forEach(target -> {
            if (target instanceof Player player) {
                player.sendTitle(title, subtitle, blueprint.getFadeIn().getValue(), blueprint.getDuration().getValue(), blueprint.getFadeOut().getValue());
            } else {
                Logger.warn("TITLE_MESSAGE actions must target players! Problematic script: '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            }
        });
    }

    /**
     * Sends an action bar message to the target players.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runActionBarMessage(ScriptActionData scriptActionData) {
        if (blueprint.getSValue().isEmpty()) {
            Logger.warn("ACTION_BAR_MESSAGE action does not have a sValue for script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            return;
        }
        String message = ChatColorConverter.convert(parsePlaceholders(scriptActionData, blueprint.getSValue()));
        getTargets(scriptActionData).forEach(target -> {
            if (target instanceof Player player) {
                ActionBarCompositor.show(player, ActionBarCompositor.Source.SCRIPT, message);
            } else {
                Logger.warn("ACTION_BAR_MESSAGE actions must target players! Problematic script: '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            }
        });
    }

    /**
     * Displays a boss bar message to the target players.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runBossBarMessage(ScriptActionData scriptActionData) {
        if (blueprint.getSValue().isEmpty()) {
            Logger.warn("BOSS_BAR_MESSAGE action does not have a valid sValue for script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            return;
        }
        String message = ChatColorConverter.convert(parsePlaceholders(scriptActionData, blueprint.getSValue()));
        BossBar bossBar = Bukkit.createBossBar(message, blueprint.getBarColor(), blueprint.getBarStyle());
        Set<Player> viewers = new HashSet<>();
        for (LivingEntity target : getTargets(scriptActionData)) {
            if (target instanceof Player player) {
                BossBarOrderManager.show(player, bossBar);
                viewers.add(player);
            } else {
                Logger.warn("BOSS_BAR_MESSAGE actions must target players! Problematic script: '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            }
        }
        if (!viewers.isEmpty()) {
            int configuredDuration = blueprint.getDuration().getValue();
            int duration = configuredDuration > 0 ? configuredDuration : DEFAULT_BOSS_BAR_DURATION_TICKS;
            Bukkit.getScheduler().runTaskLater(MetadataHandler.PLUGIN, () -> {
                viewers.forEach(player -> BossBarOrderManager.hide(player, bossBar));
                bossBar.removeAll();
            }, duration);
        }
    }

    /**
     * Applies a potion effect to the target entities.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runPotionEffect(ScriptActionData scriptActionData) {
        PotionEffect effect = new PotionEffect(blueprint.getPotionEffectType(), blueprint.getDuration().getValue(), blueprint.getAmplifier().getValue());
        getTargets(scriptActionData).forEach(target -> {
            if (com.magmaguy.elitemobs.instanced.InstanceEffectPolicy.canAffect(scriptActionData.getEliteEntity(), target)) {
                target.addPotionEffect(effect);
            }
        });
    }

    /**
     * Runs additional scripts specified in the blueprint.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runAdditionalScripts(ScriptActionData scriptActionData) {
        if (blueprint.getScripts() == null || blueprint.getScripts().isEmpty()) {
            if (blueprint.getActionType().equals(ActionType.RUN_SCRIPT)) {
                Logger.warn("No scripts found to run in RUN_SCRIPT action in script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            }
            return;
        }

        if (blueprint.isOnlyRunOneScript()) {
            String scriptName = blueprint.getScripts().get(ThreadLocalRandom.current().nextInt(blueprint.getScripts().size()));
            ScriptExecutable script = eliteScriptMap.get(scriptName);
            if (script != null) {
                script.check(scriptActionData.getEliteEntity(), scriptActionData.getDirectTarget(), scriptActionData);
            } else {
                Logger.warn("Failed to find script '" + scriptName + "' for script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            }
        } else {
            for (String scriptName : blueprint.getScripts()) {
                ScriptExecutable script = eliteScriptMap.get(scriptName);
                if (script != null) {
                    script.check(scriptActionData.getEliteEntity(), scriptActionData.getDirectTarget(), scriptActionData);
                } else {
                    Logger.warn("Failed to find script '" + scriptName + "' for script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
                }
            }
        }
    }
    private static final int MAX_SCRIPT_DAMAGE_DEPTH = 3; // Allow up to 3 levels of script damage

    /**
     * Resets the state of all invulnerable players by removing their invulnerability.
     */
    public static void shutdown() {
        TimedScriptStateManager.shutdown();
        // Permanent script invulnerability is untracked, so nothing above restored it.
        invulnerablePlayers.forEach(uuid -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) player.setInvulnerable(false);
        });
        invulnerablePlayers.clear();
        scriptDamageDepth.remove();
        postDeathCapWarnings.clear();
    }

    /**
     * Damages the target entities with depth limiting to prevent infinite recursion.
     */
    private void runDamage(ScriptActionData scriptActionData) {
        // Check current recursion depth
        int currentDepth = scriptDamageDepth.get();
        if (currentDepth >= MAX_SCRIPT_DAMAGE_DEPTH) {
            Logger.warn("Maximum script damage depth (" + MAX_SCRIPT_DAMAGE_DEPTH +
                    ") reached in script '" + blueprint.getScriptName() +
                    "' in file '" + blueprint.getScriptFilename() +
                    "'. Preventing infinite recursion.");
            return;
        }

        double damageAmount = blueprint.getAmount().getValue();
        double multiplier = blueprint.getMultiplier().getValue();

        try {
            // Increment depth before processing
            scriptDamageDepth.set(currentDepth + 1);

            getTargets(scriptActionData).forEach(target -> {
                if (target instanceof Player) {
                    CombatDamageContext.runEliteToPlayerMultiplier(multiplier, () -> {
                        if (scriptActionData.getEliteEntity().getLivingEntity() != null) {
                            target.damage(damageAmount, scriptActionData.getEliteEntity().getLivingEntity());
                        } else {
                            target.damage(damageAmount);
                        }
                    });
                } else {
                    if (scriptActionData.getEliteEntity().getLivingEntity() != null) {
                        target.damage(damageAmount, scriptActionData.getEliteEntity().getLivingEntity());
                    } else {
                        target.damage(damageAmount);
                    }
                }
            });
        } finally {
            // Always restore the previous depth
            scriptDamageDepth.set(currentDepth);

            // Clean up ThreadLocal if we're back to base level
            if (currentDepth == 0) {
                scriptDamageDepth.remove();
            }
        }
    }

    /**
     * Sets the target entities on fire for a specified duration.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runSetOnFire(ScriptActionData scriptActionData) {
        int duration = blueprint.getDuration().getValue();
        getTargets(scriptActionData).stream()
                .filter(target -> com.magmaguy.elitemobs.instanced.InstanceEffectPolicy.canAffect(scriptActionData.getEliteEntity(), target))
                .forEach(target -> target.setFireTicks(duration));
    }

    /**
     * Applies a visual freeze effect to the target entities.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runVisualFreeze(ScriptActionData scriptActionData) {
        int freezeTicks = blueprint.getAmount().getValue().intValue();
        getTargets(scriptActionData).stream()
                .filter(target -> com.magmaguy.elitemobs.instanced.InstanceEffectPolicy.canAffect(scriptActionData.getEliteEntity(), target))
                .forEach(target -> target.setFreezeTicks(target.getFreezeTicks() + freezeTicks));
    }

    /**
     * Places a block at the target locations, optionally temporarily.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runPlaceBlock(ScriptActionData scriptActionData) {
        getLocationTargets(scriptActionData).forEach(location -> {
            Block block = location.getBlock();
            if (blueprint.getDuration().getValue() > 0) {
                EntityTracker.addTemporaryBlock(block, blueprint.getDuration().getValue(), blueprint.getMaterial());
            } else {
                block.setType(blueprint.getMaterial());
            }
        });
    }

    /**
     * Runs a command as the target players.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runPlayerCommand(ScriptActionData scriptActionData) {
        String command = parsePlaceholders(scriptActionData, blueprint.getSValue());
        getTargets(scriptActionData).forEach(target -> {
            if (target instanceof Player player) {
                // Replace $targetName with the specific target player's name for per-target commands
                String targetCommand = command.replace("$targetName", player.getName());
                player.performCommand(targetCommand);
            } else {
                Logger.warn("RUN_COMMAND_AS_PLAYER action must target players! Problematic script: '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            }
        });
    }

    /**
     * Runs a command as the console.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runConsoleCommand(ScriptActionData scriptActionData) {
        String command = parsePlaceholders(scriptActionData, blueprint.getSValue());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }

    /**
     * Parses placeholders in a string with actual values from the script action data.
     * <p>
     * Supported placeholders:
     * <ul>
     *   <li>$playerName - Name of the player who triggered the event (direct target)</li>
     *   <li>$playerX, $playerY, $playerZ - Player's coordinates</li>
     *   <li>$bossName - Name of the elite mob running the script</li>
     *   <li>$bossX, $bossY, $bossZ - Boss's coordinates</li>
     *   <li>$bossLevel - Level of the elite mob</li>
     *   <li>$bossWorldName - World name where the boss is located</li>
     * </ul>
     *
     * @param scriptActionData The script action data containing context.
     * @param template         The string template with placeholders.
     * @return The parsed string with placeholders replaced.
     */
    private String parsePlaceholders(ScriptActionData scriptActionData, String template) {
        if (template == null || template.isEmpty()) return template;
        // Every placeholder starts with '$'; without one the replacements below change nothing.
        if (template.indexOf('$') < 0) return template;

        EliteEntity eliteEntity = scriptActionData.getEliteEntity();
        LivingEntity directTarget = scriptActionData.getDirectTarget();

        // Get player from direct target (the entity that triggered the event, e.g., player who hit the boss)
        Player player = (directTarget instanceof Player) ? (Player) directTarget : null;
        String playerName = player != null ? player.getName() : "Unknown";
        Location playerLocation = player != null ? player.getLocation() : new Location(Bukkit.getWorlds().get(0), 0, 0, 0);

        // Get boss info
        String bossName = eliteEntity != null ? eliteEntity.getName() : "Unknown";
        Location bossLocation = eliteEntity != null && eliteEntity.getLocation() != null
                ? eliteEntity.getLocation()
                : new Location(Bukkit.getWorlds().get(0), 0, 0, 0);
        int bossLevel = eliteEntity != null ? eliteEntity.getLevel() : 0;
        String bossWorldName = bossLocation.getWorld() != null ? bossLocation.getWorld().getName() : "Unknown";

        return template
                .replace("$playerName", playerName)
                .replace("$playerX", String.valueOf(playerLocation.getX()))
                .replace("$playerY", String.valueOf(playerLocation.getY()))
                .replace("$playerZ", String.valueOf(playerLocation.getZ()))
                .replace("$bossName", bossName)
                .replace("$bossX", String.valueOf(bossLocation.getX()))
                .replace("$bossY", String.valueOf(bossLocation.getY()))
                .replace("$bossZ", String.valueOf(bossLocation.getZ()))
                .replace("$bossLevel", String.valueOf(bossLevel))
                .replace("$bossWorldName", bossWorldName);
    }

    /**
     * Plays an animation on the target custom boss entities.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runPlayAnimation(ScriptActionData scriptActionData) {
        getTargets(scriptActionData).forEach(target -> {
            EliteEntity eliteEntity = scriptActionData.eliteOf(target);
            if (eliteEntity instanceof CustomBossEntity customBossEntity && customBossEntity.getCustomModel() != null) {
                customBossEntity.getCustomModel().playAnimationByName(blueprint.getSValue());
            }
        });
    }

    /**
     * Spawns falling blocks at the target locations.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runSpawnFallingBlock(ScriptActionData scriptActionData) {
        getLocationTargets(scriptActionData).forEach(location -> {
            try {
                FallingBlock fallingBlock = location.getWorld().spawnFallingBlock(location, blueprint.getMaterial().createBlockData());
                fallingBlock.setDropItem(false);
                fallingBlock.setHurtEntities(false);

                Vector velocity = blueprint.getScriptRelativeVectorBlueprint() != null
                        ? new ScriptRelativeVector(blueprint.getScriptRelativeVectorBlueprint(), runtimeOwner, location).getVector(scriptActionData)
                        : blueprint.getVValue();

                if (velocity != null) {
                    fallingBlock.setVelocity(velocity);
                }

                ScriptListener.fallingBlocks.put(fallingBlock, new FallingEntityDataPair(this, scriptActionData));
            } catch (Exception e) {
                Logger.warn("Failed to spawn falling block at location '" + location + "' in script '" + blueprint.getScriptName() + "': " + e.getMessage());
            }
        });
    }

    /**
     * Modifies the damage of an EliteDamageEvent.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runModifyDamage(ScriptActionData scriptActionData) {
        if (scriptActionData.getEvent() instanceof EliteDamageEvent eliteDamageEvent) {
            double newDamage = eliteDamageEvent.getDamage() * blueprint.getMultiplier().getValue();
            eliteDamageEvent.setDamage(newDamage);
        }
    }

    /**
     * Summons entities at the target locations.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runSummonEntity(ScriptActionData scriptActionData) {
        EntityType entityType;
        try {
            entityType = EntityType.valueOf(blueprint.getSValue().toUpperCase());
        } catch (IllegalArgumentException e) {
            Logger.warn("Invalid entity type '" + blueprint.getSValue() + "' in script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            return;
        }

        Class<? extends Entity> entityClass = entityType.getEntityClass();
        if (entityClass == null) {
            Logger.warn("getEntityClass() returned null for EntityType " + entityType + " in script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "'");
            return;
        }

        Collection<Location> locationTargets = getLocationTargets(scriptActionData);
        if (locationTargets.isEmpty()) return;

        locationTargets.forEach(location -> {
            if (location == null || location.getWorld() == null) return;

            Vector velocity = blueprint.getScriptRelativeVectorBlueprint() != null
                    ? new ScriptRelativeVector(blueprint.getScriptRelativeVectorBlueprint(), runtimeOwner, location).getVector(scriptActionData)
                    : blueprint.getVValue();

            boolean isProjectile = Projectile.class.isAssignableFrom(entityClass);
            boolean hasLivingEntity = scriptActionData.getEliteEntity().getLivingEntity() != null;

            try {
                Entity entity;
                if (hasLivingEntity && isProjectile) {
                    entity = scriptActionData.getEliteEntity().getLivingEntity().launchProjectile(entityClass.asSubclass(Projectile.class), velocity);
                    ((Projectile) entity).setShooter(scriptActionData.getEliteEntity().getLivingEntity());
                    if (velocity != null && entity instanceof Fireball fireball) {
                        fireball.setDirection(velocity);
                    }
                } else {
                    entity = location.getWorld().spawn(location, entityClass);
                    if (velocity != null) {
                        entity.setVelocity(velocity);
                    }
                }

                if (blueprint.getDuration().getValue() != null && blueprint.getDuration().getValue() > 0 && entity != null) {
                    new BukkitRunnable() {
                        @Override
                        public void run() {
                            if (entity != null && entity.isValid())
                                entity.remove();
                        }
                    }.runTaskLater(MetadataHandler.PLUGIN, blueprint.getDuration().getValue());
                }

                if (!blueprint.getLandingScripts().isEmpty()) {
                    FallingEntityDataPair dataPair = new FallingEntityDataPair(this, scriptActionData);
                    new BukkitRunnable() {
                        final int maxTicks = 20 * 60 * 5;
                        int counter = 0;

                        @Override
                        public void run() {
                            if (!entity.isValid() || entity.isOnGround() || counter > maxTicks) {
                                ScriptListener.runEvent(dataPair, entity.getLocation());
                                cancel();
                            }
                            counter++;
                        }
                    }.runTaskTimer(MetadataHandler.PLUGIN, 1, 1);
                }
            } catch (Exception e) {
                Logger.warn("Failed to summon entity in script '" + blueprint.getScriptName() + "' in file '" + blueprint.getScriptFilename() + "': " + e.getMessage());
            }
        });
    }

    /**
     * Navigates the target custom boss entities to a destination.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runNavigate(ScriptActionData scriptActionData) {
        Collection<LivingEntity> targets = getTargets(scriptActionData);

        if (finalScriptTargets == null) {
            Logger.warn("Failed to get navigation destination for script '" + blueprint.getScriptName() + "' because there is no set FinalTarget!");
            return;
        }

        Collection<Location> destinations = getFinalLocationTargets(scriptActionData);
        if (destinations.isEmpty()) return;

        Location destination = destinations.iterator().next();
        double speed = blueprint.getVelocity().getValue();
        boolean avoidObstacles = blueprint.getBValue() != null && blueprint.getBValue();
        int duration = blueprint.getDuration().getValue();

        targets.forEach(target -> {
            EliteEntity eliteEntity = scriptActionData.eliteOf(target);
            if (eliteEntity instanceof CustomBossEntity customBossEntity) {
                Navigation.navigateTo(customBossEntity, speed, destination, avoidObstacles, duration);
            }
        });
    }

    /**
     * Scales the target entities for a specified duration.
     *
     * @param scriptActionData The data for the script action.
     */
    private void runScale(ScriptActionData scriptActionData) {
        double scaleValue = blueprint.getScale().getValue();
        int duration = blueprint.getDuration().getValue();

        getTargets(scriptActionData).forEach(target -> {
            AttributeInstance attribute = AttributeManager.getAttributeInstance(target, "generic_scale");
            if (attribute != null) {
                TimedScriptStateManager.apply(
                        target.getUniqueId(), "generic_scale", scaleValue, duration,
                        attribute::getBaseValue, attribute::setBaseValue);
            }
        });
    }

    private void setFacing(ScriptActionData scriptActionData) {
        Vector direction = blueprint.getScriptRelativeVectorBlueprint() != null
                ? new ScriptRelativeVector(blueprint.getScriptRelativeVectorBlueprint(), runtimeOwner, scriptActionData.bossLocation()).getVector(scriptActionData)
                : blueprint.getVValue();

        if (direction == null) {
            Logger.warn("Tried to set direction in " + getBlueprint().getScriptFilename() + " but no configuration for vvalue or relative vector are set in " + blueprint.getScriptName() + " !");
            return;
        }

        boolean matchOnly = blueprint.getActionType() == ActionType.SET_MATCH_FACING;
        getTargets(scriptActionData).forEach(target -> {
            Location location = target.getLocation();
            if (matchOnly) {
                if (target instanceof Player player && runtimeOwner instanceof EliteScript script
                        && script.getOwnerEntity() == scriptActionData.getEliteEntity()
                        && direction.lengthSquared() > 0 && Double.isFinite(direction.lengthSquared()))
                    com.magmaguy.elitemobs.instanced.InstancePlayerMovement.teleportFromScript(
                            script, player, location.setDirection(direction));
            } else {
                location.setDirection(direction);
                target.teleport(location);
            }
        });
    }


    private void runHeal(ScriptActionData scriptActionData) {
        double healAmount = blueprint.getAmount().getValue();
        getTargets(scriptActionData).forEach(target -> {
            EliteEntity eliteEntity = scriptActionData.eliteOf(target);
            if (eliteEntity != null) {
                // your existing Elite‐only heal
                eliteEntity.heal(healAmount);
            } else {
                // The current maximum counts armor skill hearts and gear; the base value alone would cut players down.
                double hp = target.getHealth();
                double maxHp = Math.max(hp, AttributeManager.getAttributeValue(target, "generic_max_health"));
                double newHp = Math.min(hp + healAmount, maxHp);
                if (newHp != hp) target.setHealth(newHp);
            }
        });
    }

    private void runRemoveElite(ScriptActionData scriptActionData) {
        getTargets(scriptActionData).forEach(target -> {
            EliteEntity eliteEntity = scriptActionData.eliteOf(target);
            if (eliteEntity != null) {
                eliteEntity.remove(RemovalReason.OTHER);
            }
        });
    }

}
