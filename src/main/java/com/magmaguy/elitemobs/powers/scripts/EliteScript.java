package com.magmaguy.elitemobs.powers.scripts;

import com.magmaguy.elitemobs.api.EliteMobSpawnEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.powers.PowersConfig;
import com.magmaguy.elitemobs.config.powers.PowersConfigFields;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.powers.meta.ElitePower;
import com.magmaguy.elitemobs.powers.scripts.caching.EliteScriptBlueprint;
import com.magmaguy.elitemobs.powers.scripts.caching.ScriptCooldownsBlueprint;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class EliteScript extends ElitePower implements Cloneable, ScriptRuntimeOwner, ScriptExecutable {
    private final EliteScriptBlueprint scriptBlueprint;
    protected ScriptActions scriptActions;
    //Parse from power file
    private ScriptEvents scriptEvents;
    @Getter
    private ScriptZone scriptZone;
    private ScriptConditions scriptConditions;
    @Getter
    protected Map<String, ScriptExecutable> eliteScriptMap;
    @Setter
    //Set by halt action
    private boolean halt = false;
    private boolean closed = false;
    private boolean finishDeathActions = false;

    public EliteScript(EliteScriptBlueprint scriptBlueprint, Map<String, ScriptExecutable> eliteScriptMap, EliteEntity eliteEntity) {
        super(scriptBlueprint.getCustomConfigFields());
        this.scriptBlueprint = scriptBlueprint;
        this.eliteScriptMap = eliteScriptMap;
        this.scriptEvents = new ScriptEvents(scriptBlueprint.getScriptEventsBlueprint());
        this.scriptConditions = new ScriptConditions(scriptBlueprint.getScriptConditionsBlueprint(), this, false);
        this.scriptZone = new ScriptZone(scriptBlueprint.getScriptZoneBlueprint(), this);
        initializeCustomEvents(eliteEntity);
        this.scriptActions = new ScriptActions(scriptBlueprint.getScriptActionsBlueprint(), eliteScriptMap, this);
        ScriptCooldownsBlueprint cooldowns = scriptBlueprint.getScriptCooldownsBlueprint();
        setGlobalCooldownTime(cooldowns.getGlobalCooldown().getValue());
        setPowerCooldownTime(cooldowns.getLocalCooldown().getValue());
        eliteScriptMap.put(scriptBlueprint.getScriptName(), this);
    }

    /** Only an action from the current boss file or an installed power may authorize movement. */
    public final boolean isActiveContentPower() {
        if (closed || !(getOwnerEntity() instanceof CustomBossEntity boss)) return false;
        var fields = scriptBlueprint.getCustomConfigFields();
        if (fields instanceof PowersConfigFields power)
            return PowersConfig.getPowers().get(power.getFilename()) == power
                    && power.getEliteScriptBlueprints().contains(scriptBlueprint);
        return fields != null && boss.getCustomBossesConfigFields() == fields
                && boss.getCustomBossesConfigFields().getEliteScript().contains(scriptBlueprint);
    }

    //Parse from boss config
    public static List<EliteScript> generateBossScripts(List<EliteScriptBlueprint> blueprints, EliteEntity eliteEntity) {
        //The map is declared here because it needs to be shared inside of all scripts in the same file so they can be referenced.
        HashMap<String, ScriptExecutable> powerMap = new HashMap();
        return blueprints.stream().map(eliteScriptBlueprint -> new EliteScript(eliteScriptBlueprint, powerMap, eliteEntity)).collect(Collectors.toList());
    }

    /**
     * Used by events that call scripts
     *
     * @param event
     * @param eliteEntity
     * @param player
     */
    public void check(Event event, EliteEntity eliteEntity, Player player) {
        if (suppressed(eliteEntity)) return;
        //If the script uses the cooldown system then it should respect if the boss is in a global or local cooldown state
        //If the script does not define a local or global cooldown then it is considered to ignore cooldowns. This is an
        //important bypass for a lot of behavior like teleporting at specific triggers regardless of state
        if ((getPowerCooldownTime() > 0 || getGlobalCooldownTime() > 0) &&
                super.isInCooldown(eliteEntity)) return;
        //Check if the event is relevant to the script
        if (!scriptEvents.isTargetEvent(event.getClass())) return;
        //Check if the event conditions are met
        if (scriptConditions != null && !scriptConditions.meetsPreActionConditions(eliteEntity, player)) return;
        //Let's do some actions
        scriptActions.runScripts(eliteEntity, player, event);
        //Cooldowns time
        doCooldownTicks(eliteEntity);
    }

    /**
     * Used by elite damaged by elite event
     *
     * @param event
     * @param eliteEntity
     * @param damager
     */
    public void check(Event event, EliteEntity eliteEntity, LivingEntity damager) {
        if (suppressed(eliteEntity)) return;
        //If the script uses the cooldown system then it should respect if the boss is in a global or local cooldown state
        //If the script does not define a local or global cooldown then it is considered to ignore cooldowns. This is an
        //important bypass for a lot of behavior like teleporting at specific triggers regardless of state
        if ((getPowerCooldownTime() > 0 || getGlobalCooldownTime() > 0) &&
                super.isInCooldown(eliteEntity)) return;
        //Check if the event is relevant to the script
        if (!scriptEvents.isTargetEvent(event.getClass())) return;
        //Check if the event conditions are met
        if (scriptConditions != null && !scriptConditions.meetsPreActionConditions(eliteEntity, damager)) return;
        //Let's do some actions
        scriptActions.runScripts(eliteEntity, damager, event);
        //Cooldowns time
        doCooldownTicks(eliteEntity);
    }

    /**
     * Used by scripts that call other scripts as the trigger
     *
     * @param eliteEntity
     * @param directTarget
     */
    public void check(EliteEntity eliteEntity, LivingEntity directTarget, ScriptActionData previousScriptActionData) {
        if (suppressed(eliteEntity, previousScriptActionData)) return;
        //Check if the event conditions are met
        if (scriptConditions != null && !scriptConditions.meetsPreActionConditions(eliteEntity, directTarget))
            return;
        //Let's do some actions
        scriptActions.runScripts(previousScriptActionData);
        //Cooldowns time
        doCooldownTicks(eliteEntity);
    }

    /**
     * Used by scripts that call specific scripts when a projectile or falling block lands
     *
     * @param landingLocation Location where the projectile or block landed
     */
    public void check(Location landingLocation, ScriptActionData previousScriptActionData) {
        if (suppressed(previousScriptActionData.getEliteEntity(), previousScriptActionData)) return;
        //Check if the event conditions are met
        if (scriptConditions != null && !scriptConditions.meetsPreActionConditions(previousScriptActionData.getEliteEntity(), null))
            return;
        //Let's do some actions
        scriptActions.runScripts(previousScriptActionData, landingLocation);
        //Cooldowns time
        doCooldownTicks(previousScriptActionData.getEliteEntity());
    }

    public void initializeCustomEvents(EliteEntity eliteEntity) {
        if (closed) {
            scriptActions.close(false);
            scriptZone = new ScriptZone(scriptBlueprint.getScriptZoneBlueprint(), this);
            scriptActions = new ScriptActions(scriptBlueprint.getScriptActionsBlueprint(), eliteScriptMap, this);
            finishDeathActions = false;
            closed = false;
        }
        if (scriptEvents.getScriptEventsBlueprint().isZoneListener()) {
            scriptZone.setZoneListener(true);
            scriptZone.startZoneListener(eliteEntity);
        }
    }

    @Override
    public void closeRuntime() {
        closeRuntime(RemovalReason.OTHER);
    }

    /**
     * On death, death scripts and finite non-repeating actions that were already waiting may finish,
     * for at most {@link ScriptAction#MAX_POST_DEATH_TICKS}. Every other removal stops all action work.
     */
    public void closeRuntime(RemovalReason removalReason) {
        finishDeathActions = removalReason == RemovalReason.DEATH && (!closed || finishDeathActions);
        closed = true;
        try {
            if (scriptActions != null) scriptActions.close(finishDeathActions);
        } finally {
            if (scriptZone != null) scriptZone.shutdown();
        }
    }

    private boolean suppressed(EliteEntity eliteEntity) {
        return suppressed(eliteEntity, null);
    }

    private boolean suppressed(EliteEntity eliteEntity, ScriptActionData previousData) {
        return eliteEntity == null || eliteEntity.getPowerSuppression().isSuppressed()
                || (closed && !(finishDeathActions && previousData != null && previousData.mayRunAfterOwnerDeath()));
    }

    public static class EliteScriptEvents implements Listener {
        @EventHandler
        public void onSpawn(EliteMobSpawnEvent event) {
            if (event.getEliteMobEntity() instanceof CustomBossEntity customBossEntity) {
                customBossEntity.getElitePowers().forEach(elitePower -> {
                    if (elitePower instanceof EliteScript eliteScript)
                        eliteScript.initializeCustomEvents(event.getEliteMobEntity());
                });
            }
        }
    }
}
