package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.api.PlayerDamagedByEliteMobEvent;
import com.magmaguy.elitemobs.api.PlayerDataLoadedEvent;
import com.magmaguy.elitemobs.api.classability.ClassAbilityUseResult;
import com.magmaguy.elitemobs.api.instanced.MatchStartEvent;
import com.magmaguy.elitemobs.api.instanced.MatchLeaveEvent;
import com.magmaguy.elitemobs.combatsystem.combattag.PlayerCombatState;
import com.magmaguy.elitemobs.config.AdvancedCombatSystemConfig;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityContribution;
import com.magmaguy.elitemobs.advancedcombat.abilities.ClassAbilityDamage;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityCommitEffects;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityFailureReason;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityMechanicModifiers;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityResult;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityRuntimeSignal;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityRuntimeEvidenceLedger;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityRuntimeObservation;
import com.magmaguy.elitemobs.advancedcombat.abilities.BukkitClassAbilityEngine;
import com.magmaguy.elitemobs.advancedcombat.abilities.ClassAbilityEngine;
import com.magmaguy.elitemobs.advancedcombat.abilities.EliteMobsAbilitySemantics;
import com.magmaguy.elitemobs.advancedcombat.abilities.FixedAbilityRegistry;
import com.magmaguy.elitemobs.advancedcombat.abilities.FixedAbilitySpec;
import com.magmaguy.elitemobs.advancedcombat.addon.CustomClassAbilities;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassCatalog;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassLineage;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassResourceType;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import com.magmaguy.elitemobs.advancedcombat.input.ClassAbilityInput;
import com.magmaguy.elitemobs.advancedcombat.input.ClassAbilityInputRouter;
import com.magmaguy.elitemobs.advancedcombat.minions.ClassMinionManager;
import com.magmaguy.elitemobs.advancedcombat.participation.ClassParticipationTracker;
import com.magmaguy.elitemobs.advancedcombat.passives.ClassPassiveRuntime;
import com.magmaguy.elitemobs.advancedcombat.passives.FixedPassiveRegistry;
import com.magmaguy.elitemobs.advancedcombat.passives.PassiveAggregate;
import com.magmaguy.elitemobs.advancedcombat.passives.PassiveMechanics;
import com.magmaguy.elitemobs.advancedcombat.progression.ActiveLineageSnapshot;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassHudPresentation;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassSkillTutorial;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.elitemobs.advancedcombat.progression.AwardResult;
import com.magmaguy.elitemobs.advancedcombat.progression.ClassProgressionModule;
import com.magmaguy.elitemobs.advancedcombat.progression.ClassContentAvailability;
import com.magmaguy.elitemobs.advancedcombat.progression.ClassProgressionSetResult;
import com.magmaguy.elitemobs.advancedcombat.progression.ClassProgressionForgetResult;
import com.magmaguy.elitemobs.advancedcombat.progression.FoundationLevelSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.ProfileSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.ClassProgressionModule.ActiveProfileSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.FormProgressSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.ProgressionReadiness;
import com.magmaguy.elitemobs.advancedcombat.progression.ProgressionCapReason;
import com.magmaguy.elitemobs.advancedcombat.progression.RunLockResult;
import com.magmaguy.elitemobs.advancedcombat.progression.SelectionResult;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassAbilityActivationFeedback;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassPresentationTheme;
import com.magmaguy.elitemobs.advancedcombat.resources.ClassResourceController;
import com.magmaguy.elitemobs.advancedcombat.weapons.AdvancedMagicWeaponIntegration;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.playerdata.database.JdbcClassProgressionStore;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.presentation.actionbar.ActionBarCompositor;
import com.magmaguy.elitemobs.skills.CombatLevelDisplay;
import com.magmaguy.elitemobs.skills.PlayerIdentityLabelRenderer;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.easyminecraftgoals.thirdparty.BedrockChecker;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Deep module boundary for [Beta] Advanced Combat System classes.
 *
 * <p>Bukkit adapters submit player intent here; this object alone coordinates progression,
 * run locks, resources, passives, threat, contribution and presentation. Active abilities have
 * no cooldowns: resource costs are the only pacing.</p>
 */
public final class AdvancedCombatModule implements Listener, ClassAbilityInput, AutoCloseable {

    private static final long CAP_WARNING_INTERVAL_NANOS = 15_000_000_000L;

    private static AdvancedCombatModule instance;

    private final PlayerCombatState combatState;
    private final ClassCatalog catalog = BuiltInClassContent.catalog();
    private final ClassProgressionModule progression;
    private final ClassResourceController resources =
            new ClassResourceController(BuiltInClassContent.resourceDefinitions());
    private final ClassParticipationTracker participation = new ClassParticipationTracker();
    private final ClassHudPresentation hudPresentation = new ClassHudPresentation();
    private final ClassSkillTutorial skillTutorial = new ClassSkillTutorial();
    private final Set<UUID> practicingPlayers = new java.util.HashSet<>();
    private final AbilityRuntimeEvidenceLedger abilityEvidence = new AbilityRuntimeEvidenceLedger();
    private final FixedAbilityRegistry abilityRegistry = BuiltInClassContent.abilityRegistry();
    private final CustomClassAbilities customAbilities = CustomClassAbilities.get();
    private final FixedPassiveRegistry passiveRegistry;
    private final ClassPassiveRuntime passiveRuntime;
    private int reconciliationTicks;
    private final Predicate<Player> passiveActive;
    private final ClassAbilityEngine abilityEngine;
    private final ClassAbilityInputRouter inputRouter;
    private final ClassWeaponAffinity weaponAffinity = new ClassWeaponAffinity();
    private final AdvancedMagicWeaponIntegration magicWeaponIntegration;
    private final Map<UUID, UUID> observedRunIds = new HashMap<>();
    private final Map<UUID, Long> lastCapWarning = new HashMap<>();
    private final Set<UUID> progressionFailureWarnings = new LinkedHashSet<>();
    private BukkitTask updateTask;

    private AdvancedCombatModule(PlayerCombatState combatState) {
        this(combatState, availability -> new ClassProgressionModule(BuiltInClassContent.catalog(), playerId -> {
            if (!PlayerData.isDataLoaded(playerId)) return Optional.empty();
            Map<SkillType, Integer> levels = new EnumMap<>(SkillType.class);
            for (SkillType skillType : SkillType.values())
                levels.put(skillType, PlayerData.getSkillLevel(playerId, skillType));
            return Optional.of(new FoundationLevelSnapshot(playerId, levels));
        }, new JdbcClassProgressionStore(), availability), AdvancedCombatRuntime::isActive);
    }

    AdvancedCombatModule(PlayerCombatState combatState,
                             Function<ClassContentAvailability, ClassProgressionModule> progressionFactory,
                             Predicate<Player> passiveActive) {
        this(combatState, progressionFactory, passiveActive, ClassAbilityDamage.NATIVE);
    }

    AdvancedCombatModule(PlayerCombatState combatState,
                             Function<ClassContentAvailability, ClassProgressionModule> progressionFactory,
                             Predicate<Player> passiveActive, ClassAbilityDamage.Delivery damageDelivery) {
        this.combatState = Objects.requireNonNull(combatState, "combatState");
        this.passiveActive = Objects.requireNonNull(passiveActive, "passiveActive");
        this.magicWeaponIntegration = new AdvancedMagicWeaponIntegration(MetadataHandler.PLUGIN);
        this.progression = Objects.requireNonNull(
                progressionFactory.apply(magicWeaponIntegration::unavailableReason), "progression");
        this.passiveRegistry = BuiltInClassContent.passiveRegistry();
        this.passiveRuntime = new ClassPassiveRuntime(this::passivesFor, passiveActive);
        EliteMobsAbilitySemantics semantics = new EliteMobsAbilitySemantics(
                this::applyThreat,
                this::recordAbilityContribution,
                passiveRuntime::healingDoneMultiplier,
                resources::grant,
                this::activeFormIds,
                this::clearThreatLeases,
                this::abilityMechanicModifiers,
                (player, signal, ticks) -> {
                    if (signal == AbilityRuntimeSignal.WARD_BROKEN)
                        passiveRuntime.signalWardBroken(player, ticks);
                }, abilityEvidence::record);
        this.abilityEngine = new BukkitClassAbilityEngine(
                MetadataHandler.PLUGIN,
                abilityRegistry,
                semantics,
                this::activeMinionProfile,
                new ClassMinionManager.MinionDamageEvaluator() {
                    @Override
                    public double evaluate(
                            Player owner,
                            EliteEntity target,
                            double rawDamage,
                            com.magmaguy.elitemobs.combatsystem.CombatDamageContext.ClassAbilityDamageDomain domain) {
                        return rawDamage * passiveRuntime.outgoingClassAbilityDamageMultiplier(
                                owner, target, domain);
                    }

                    @Override
                    public double healingDoneMultiplier(Player owner) {
                        return passiveRuntime.healingDoneMultiplier(owner);
                    }
                }, damageDelivery);
        this.inputRouter = new ClassAbilityInputRouter(MetadataHandler.PLUGIN, this);
    }

    public static AdvancedCombatModule initialize(PlayerCombatState combatState) {
        if (instance != null) throw new IllegalStateException("[Beta] Advanced Combat System module is already initialized");
        AdvancedCombatModule module = new AdvancedCombatModule(combatState);
        instance = module;
        ClassAbilityEligibility.install(
                module::controlsAlwaysAvailable,
                module.inputRouter::controlsEnabled);
        module.magicWeaponIntegration.start();
        module.startGameplay();
        PlayerIdentityLabelRenderer.installClassLabelProvider(module::classLabel);
        AdvancedCombatRuntime.installHudProvider(module::renderHud);
        for (Player player : Bukkit.getOnlinePlayers())
            if (PlayerData.isDataLoaded(player.getUniqueId())) module.load(player);
        return module;
    }

    public static boolean isInitialized() {
        return instance != null;
    }

    void startGameplay() {
        if (updateTask != null) throw new IllegalStateException("Combat gameplay is already started");
        Bukkit.getPluginManager().registerEvents(this, MetadataHandler.PLUGIN);
        Bukkit.getPluginManager().registerEvents(passiveRuntime, MetadataHandler.PLUGIN);
        passiveRuntime.registerKnockback(MetadataHandler.PLUGIN);
        Bukkit.getPluginManager().registerEvents(inputRouter, MetadataHandler.PLUGIN);
        Bukkit.getPluginManager().registerEvents(weaponAffinity, MetadataHandler.PLUGIN);
        updateTask = Bukkit.getScheduler().runTaskTimer(MetadataHandler.PLUGIN, this::tick, 1L, 1L);
    }

    /** Stable observation seam for the external every-class behavior probe. */
    public static List<AbilityRuntimeObservation> drainAbilityEvidence(UUID playerId) {
        return instance == null ? List.of() : instance.abilityEvidence.drain(playerId);
    }

    public static AdvancedCombatModule get() {
        if (instance == null) throw new IllegalStateException("[Beta] Advanced Combat System is not initialized");
        return instance;
    }

    public static boolean isAbilityGestureOpen(UUID playerId) {
        return instance != null && instance.inputRouter != null && instance.inputRouter.isGestureOpen(playerId);
    }

    /** Read-only presentation snapshot; callers never receive the mutable resource controller. */
    public static Optional<ClassResourceController.Snapshot> resourceSnapshot(UUID playerId) {
        return instance == null ? Optional.empty() : instance.resources.snapshot(playerId);
    }

    /** Read-only presentation of the same cost and affordability check used when casting. */
    public static Optional<AbilityResourceSnapshot> abilityResourceSnapshot(Player player, AbilitySlot slot) {
        return activeClassLineageSnapshot(player.getUniqueId()).map(lineage -> {
            FixedAbilitySpec spec = instance.abilitySpec(lineage, slot);
            double cost = instance.abilityCost(player, spec);
            return new AbilityResourceSnapshot(spec.id(), cost, instance.resources.canAfford(player, cost));
        });
    }

    public record AbilityResourceSnapshot(String abilityId, double cost, boolean affordable) { }

    /**
     * The active class as the overhead label shows it, including a class locked for an instance run, or null
     * without a class, while progression loads, or when Advanced Combat is not running. Safe off the main thread.
     */
    public static ClassIdentity activeClassIdentity(UUID playerId) {
        AdvancedCombatModule module = instance;
        return module == null ? null : module.classIdentity(playerId);
    }

    /** {@code label} keeps its {@code &} colour codes; {@code name} is the plain class display name. */
    public record ClassIdentity(String id, String name, int level, String label) { }

    /** Active form, including the selection locked for an instance run. */
    public static Optional<FormProgressSnapshot> classProgressSnapshot(UUID playerId) {
        return instance == null ? Optional.empty() : instance.progression.activeSnapshot(playerId).map(ActiveProfileSnapshot::activeForm);
    }

    public static void shutdownIfInitialized() {
        if (instance != null) instance.close();
    }

    public ClassCatalog catalog() {
        return catalog;
    }

    /** The same effective lineage used for activation, including an instance's locked class. */
    public static Optional<ClassLineage> activeClassLineageSnapshot(UUID playerId) {
        return instance == null ? Optional.empty() : instance.progression.activeSnapshot(playerId)
                .flatMap(ActiveProfileSnapshot::optionalActiveLineage)
                .map(active -> instance.catalog.lineageOf(active.activeFormId()));
    }

    public Optional<ProfileSnapshot> profile(UUID playerId) {
        return progression.snapshot(playerId);
    }

    public boolean canChallenge(Player player, String formId) {
        return progression.canChallenge(player.getUniqueId(), formId);
    }

    public boolean completeChallenge(Player player, String formId) {
        if (!progression.completeChallenge(player.getUniqueId(), formId)) return false;
        com.magmaguy.elitemobs.quests.objectives.ClassUnlockObjective.refresh(player);
        return true;
    }

    /** Refreshes the awarded selection after the trial has removed its participant. */
    public void onClassTrialEnded(Player player) {
        reconcileRunLock(player);
        reconcileAfterClassSelection(player);
    }

    public boolean mechanicsActive(Player player) {
        return inputRouter.controlsEnabled(player);
    }

    @Override
    public boolean hasActiveClass(Player player) {
        return progression.activeSnapshot(player.getUniqueId())
                .flatMap(ActiveProfileSnapshot::optionalActiveLineage)
                .isPresent();
    }

    /** The ability controls this player's client uses, for hints and the text HUD. */
    private String controls(Player player) {
        return fLayerSupported(player) ? ClassSkillTutorial.controls() : ClassSkillTutorial.bedrockControls();
    }

    /** The command form of the outside-content control toggle, for players without an F key. */
    public void toggleOutsideControls(Player player) {
        inputRouter.toggleOutsideControls(player);
    }

    @Override
    public boolean fLayerSupported(Player player) {
        return !BedrockChecker.isBedrock(player);
    }

    /** Weapon affinities of the active form; empty without an active class. */
    public Set<SkillType> activeClassWeaponAffinities(Player player) {
        return progression.activeSnapshot(player.getUniqueId())
                .flatMap(ActiveProfileSnapshot::optionalActiveLineage)
                .map(active -> Set.copyOf(
                        catalog.require(active.activeFormId()).weaponAffinities()))
                .orElse(Set.of());
    }

    @Override
    public boolean controlsAlwaysAvailable(Player player) {
        return isWaitingForMatch(player) || AdvancedCombatScope.covers(player);
    }

    private static boolean isWaitingForMatch(Player player) {
        var match = PlayerData.getMatchInstance(player);
        return match != null && match.isWaitingPlayer(player);
    }

    @Override
    public boolean outsideControlsAllowed() {
        return AdvancedCombatSystemConfig.isAllowClassAbilitiesOutsideEliteMobsWorlds();
    }

    @Override
    public void onControlModeChanged(Player player) {
        reconcilePlayer(player);
    }

    @Override
    public String abilityName(Player player, AbilitySlot slot) {
        return progression.activeSnapshot(player.getUniqueId())
                .flatMap(ActiveProfileSnapshot::optionalActiveLineage)
                .map(active -> effectiveAbilityName(catalog.lineageOf(active.activeFormId()), slot))
                .orElseGet(() -> switch (slot) {
                    case MOBILITY -> ClassText.ui(ClassUiText.MOBILITY);
                    case SIGNATURE -> ClassText.ui(ClassUiText.SIGNATURE);
                    case UTILITY -> ClassText.ui(ClassUiText.UTILITY);
                });
    }

    public SelectionResult selectForm(Player player, String formId) {
        if (!mayChangeRunSelection(player))
            return new SelectionResult(SelectionResult.Status.LOCKED_FORM,
                    progression.snapshot(player.getUniqueId()).orElse(null));
        SelectionResult result = progression.selectForm(player.getUniqueId(), formId);
        if (result.accepted()) {
            reconcileAfterClassSelection(player);
        }
        return result;
    }

    public ClassProgressionSetResult setClassLevelForAdministration(
            Player player,
            String formId,
            int effectiveLevel) {
        ClassProgressionSetResult result = progression.setLineageForAdministration(
                player.getUniqueId(), formId, effectiveLevel);
        if (result.applied()) {
            reconcileAfterClassSelection(player);
        }
        return result;
    }

    /** Resets one subtree and immediately releases any affected active class mechanics. */
    public ClassProgressionForgetResult forgetClassForAdministration(Player player, String formId) {
        if (PlayerData.getMatchInstance(player) != null)
            return new ClassProgressionForgetResult(ClassProgressionForgetResult.Status.RUN_LOCKED, 0, false);
        reconcileRunLock(player);
        ClassProgressionForgetResult result = progression.forgetForAdministration(player.getUniqueId(), formId);
        if (result.status() == ClassProgressionForgetResult.Status.APPLIED && result.selectionCleared())
            reconcileAfterClassSelection(player);
        return result;
    }

    /** Loot-debug fixture: scales every class tree to the requested effective level. */
    public int scaleAllClassesForAdministration(Player player, int effectiveLevel) {
        int formsAtLevel = progression.setAllLineagesForAdministration(
                player.getUniqueId(), Math.max(1, Math.min(100, effectiveLevel)));
        if (formsAtLevel > 0) reconcileAfterClassSelection(player);
        return formsAtLevel;
    }

    /** Debug loadouts scale every class branch; a refusal is reported instead of silently leaving classes locked. */
    public static void scaleClassesForDebugLoadout(Player player, int effectiveLevel) {
        if (!isInitialized()) {
            Logger.sendMessage(player, ClassText.ui(ClassUiText.DEBUG_SCALE_DISABLED));
            return;
        }
        AdvancedCombatModule module = get();
        int formsAtLevel = module.scaleAllClassesForAdministration(player, effectiveLevel);
        if (formsAtLevel > 0) {
            Logger.sendMessage(player, ClassText.ui(ClassUiText.DEBUG_SCALE_DONE,
                    "$forms", formsAtLevel, "$level", effectiveLevel));
            return;
        }
        UUID playerId = player.getUniqueId();
        if (module.progression.lockedRunId(playerId).isPresent())
            Logger.sendMessage(player, ClassText.ui(ClassUiText.DEBUG_SCALE_RUN_LOCKED));
        else if (module.progression.snapshot(playerId).isEmpty())
            Logger.sendMessage(player, ClassText.ui(ClassUiText.DEBUG_SCALE_NOT_LOADED));
        else
            Logger.sendMessage(player, ClassText.ui(ClassUiText.DEBUG_SCALE_UNCHANGED, "$level", effectiveLevel));
    }

    public SelectionResult clearSelectedForm(Player player) {
        if (!mayChangeRunSelection(player))
            return new SelectionResult(SelectionResult.Status.LOCKED_FORM,
                    progression.snapshot(player.getUniqueId()).orElse(null));
        SelectionResult result = progression.clearSelectedForm(player.getUniqueId());
        if (result.accepted()) {
            reconcileAfterClassSelection(player);
        }
        return result;
    }

    @Override
    public AbilityResult useAbility(Player player, AbilitySlot slot) {
        return attemptAbility(player, slot).result();
    }

    /**
     * Casts like {@link #useAbility}, the path every built-in input takes, and says why a cast did not happen.
     * Backs {@code EliteClassAbilityService#castAbility}.
     */
    public ClassAbilityUseResult castAbility(Player player, AbilitySlot slot) {
        return attemptAbility(player, slot).outcome();
    }

    private record AbilityAttempt(AbilityResult result, ClassAbilityUseResult outcome) {
        static AbilityAttempt refused(AbilityResult result, ClassAbilityUseResult outcome) {
            return new AbilityAttempt(result, outcome);
        }
    }

    private AbilityAttempt attemptAbility(Player player, AbilitySlot slot) {
        if (com.magmaguy.elitemobs.transport.TransportModule.isInTransit(player)) {
            sendFeedback(player, ClassText.ui(ClassUiText.SKILLS_IN_TRANSPORT));
            return AbilityAttempt.refused(AbilityResult.failure("transport." + slot.name().toLowerCase(Locale.ROOT),
                    AbilityFailureReason.INVALID_PLAYER), ClassAbilityUseResult.IN_TRANSIT);
        }
        Optional<ActiveProfileSnapshot> optionalProfile = progression.activeSnapshot(player.getUniqueId());
        boolean hasActiveClass = optionalProfile.isPresent() && optionalProfile.get().activeLineage() != null;
        if (optionalProfile.isEmpty() || !inputRouter.controlsEnabled(player, hasActiveClass)) {
            sendFeedback(player, ClassText.ui(ClassUiText.CONTROLS_INACTIVE));
            return AbilityAttempt.refused(AbilityResult.failure("unavailable." + slot.name().toLowerCase(Locale.ROOT),
                    AbilityFailureReason.INVALID_PLAYER),
                    hasActiveClass ? ClassAbilityUseResult.NOT_ALLOWED_HERE : ClassAbilityUseResult.NO_CLASS);
        }
        ActiveProfileSnapshot profile = optionalProfile.get();
        ActiveLineageSnapshot active = profile.activeLineage();
        if (active == null) {
            sendFeedback(player, ClassText.ui(ClassUiText.SELECT_CLASS_FIRST));
            return AbilityAttempt.refused(AbilityResult.failure("unselected." + slot.name().toLowerCase(Locale.ROOT),
                    AbilityFailureReason.INVALID_PLAYER), ClassAbilityUseResult.NO_CLASS);
        }

        ClassLineage lineage = catalog.lineageOf(active.activeFormId());
        // An addon binding for this form slot replaces the built-in ability; the checks, the cost
        // and the spend below are the same for both.
        CustomClassAbilities.Bound custom = customAbilities.bound(lineage.activeForm().id(), slot);
        FixedAbilitySpec abilitySpec = custom != null
                ? custom.spec() : abilityRegistry.require(abilityId(lineage, slot));
        String abilityName = custom != null
                ? custom.registration().displayName() : abilityName(lineage, slot);
        double abilityCost = abilityCost(player, abilitySpec, active);
        reconcilePlayer(player, optionalProfile);
        boolean practicing = isWaitingForMatch(player);
        if (!resources.canAfford(player, abilityCost)) {
            observeFailedCast(player, abilitySpec);
            ClassResourceController.Snapshot resource = resources.snapshot(player.getUniqueId()).orElse(null);
            String amount = resource == null ? "0" : String.valueOf((int) Math.floor(resource.amount()));
            sendFeedback(player, notEnoughResource(resourceName(lineage.resourceType()), amount, (int) abilityCost));
            return AbilityAttempt.refused(AbilityResult.failure(
                    custom != null ? abilitySpec.id() : abilityId(lineage, slot), AbilityFailureReason.INVALID_PLAYER),
                    ClassAbilityUseResult.NOT_ENOUGH_RESOURCE);
        }

        AbilityResult result = abilityEngine.execute(player, lineage, slot, active.activeEffectiveLevel());
        if (!result.successful()) {
            observeFailedCast(player, abilitySpec);
            sendFeedback(player, failureMessage(abilityName, result.failureReason(), abilitySpec));
            return AbilityAttempt.refused(result, useResult(result.failureReason()));
        }
        if (!resources.trySpend(player, abilityCost))
            throw new IllegalStateException("Class resource changed during a main-thread ability execution");
        AbilityCommitEffects commitEffects = AbilityCommitEffects.resolve(
                abilitySpec, active.activeEffectiveLevel());
        if (commitEffects.resourceGrant() > 0D)
            resources.grant(player, commitEffects.resourceGrant());
        abilityEvidence.record(new AbilityRuntimeObservation(
                AbilityRuntimeObservation.Kind.RESOURCE_SPENT,
                player.getUniqueId(), null, abilitySpec.id(),
                practicing ? 0D : abilityCost, 0, 1,
                Set.of(), abilitySpec.executionTraits().mechanics()));
        if (commitEffects.resourceGrant() > 0D) {
            abilityEvidence.record(new AbilityRuntimeObservation(
                    AbilityRuntimeObservation.Kind.RESOURCE_GAINED,
                    player.getUniqueId(), null, abilitySpec.id(),
                    practicing ? 0D : commitEffects.resourceGrant(), 0, 1,
                    Set.of(), abilitySpec.executionTraits().mechanics()));
        }
        abilityEvidence.record(new AbilityRuntimeObservation(
                AbilityRuntimeObservation.Kind.RESOURCE_DELTA,
                player.getUniqueId(), null, abilitySpec.id(),
                practicing ? 0D : commitEffects.resourceGrant() - abilityCost,
                0, 1, Set.of(), abilitySpec.executionTraits().mechanics()));
        recordAbilityContribution(player, result.abilityId(), result.contribution());
        sendFeedback(player, custom != null
                ? ClassAbilityActivationFeedback.customMessage(
                lineage, abilityName, practicing ? 0D : abilityCost)
                : ClassAbilityActivationFeedback.message(
                lineage, slot, abilitySpec, active.activeEffectiveLevel(), practicing ? 0D : abilityCost));
        skillTutorial.successfulCast(player, progression, slot, fLayerSupported(player));
        return new AbilityAttempt(result, ClassAbilityUseResult.CAST);
    }

    /**
     * The API's reason for an ability that ran its checks and then could not act. INVALID_PLAYER is UNAVAILABLE:
     * an addon handler's own UNAVAILABLE arrives as INVALID_PLAYER, and the service refuses offline or dead players
     * before casting.
     */
    static ClassAbilityUseResult useResult(AbilityFailureReason reason) {
        return switch (reason) {
            case NO_VALID_TARGET, NO_CORPSE, NO_LOW_HEALTH_ALLY, NO_WOUNDED_TARGET, NO_ELITE_TARGET,
                 NO_LARGE_TARGET, NO_BOSS_TARGET -> ClassAbilityUseResult.NO_VALID_TARGET;
            case PATH_BLOCKED, UNSAFE_DESTINATION -> ClassAbilityUseResult.PATH_BLOCKED;
            case NONE -> ClassAbilityUseResult.CAST;
            default -> ClassAbilityUseResult.UNAVAILABLE;
        };
    }

    /** The spec a form slot casts right now: an addon binding first, the built-in ability otherwise. */
    private FixedAbilitySpec abilitySpec(ClassLineage lineage, AbilitySlot slot) {
        CustomClassAbilities.Bound custom = customAbilities.bound(lineage.activeForm().id(), slot);
        return custom != null ? custom.spec() : abilityRegistry.require(abilityId(lineage, slot));
    }

    private String effectiveAbilityName(ClassLineage lineage, AbilitySlot slot) {
        CustomClassAbilities.Bound custom = customAbilities.bound(lineage.activeForm().id(), slot);
        return custom != null ? custom.registration().displayName() : abilityName(lineage, slot);
    }

    private void observeFailedCast(Player player, FixedAbilitySpec spec) {
        abilityEvidence.record(new AbilityRuntimeObservation(
                AbilityRuntimeObservation.Kind.CAST_FAILED,
                player.getUniqueId(), null, spec.id(), 0D, 0, 1,
                Set.of(), spec.executionTraits().mechanics()));
    }

    /** Passive cost efficiency replaces the removed cooldown system as the only cast pacing. */
    private double abilityCost(Player player, FixedAbilitySpec spec) {
        return abilityCost(player, spec, progression.activeSnapshot(player.getUniqueId())
                .map(ActiveProfileSnapshot::activeLineage).orElse(null));
    }

    private double abilityCost(Player player, FixedAbilitySpec spec, ActiveLineageSnapshot active) {
        double multiplier = passiveRuntime.mechanics(player).abilityCostMultiplier();
        double reduction = (active == null ? PassiveAggregate.NEUTRAL
                : PassiveAggregate.resolve(catalog.lineageOf(active.activeFormId()), active, passiveRegistry))
                .abilityCostReductionFraction();
        return Math.max(1D, spec.resourceCost() * multiplier * (1D - reduction));
    }

    /** Same raw reward for every contributor; damage share never enters this method. */
    public AwardResult awardClassXp(Player player, long rawReward) {
        if (!AdvancedCombatRuntime.isActive(player))
            return new AwardResult(AwardResult.Status.NO_SELECTED_FORM, null, rawReward, 0,
                    Math.max(0, rawReward), 0, 0, 0, 0, 0, 0, 0, List.of());
        AwardResult result = progression.award(player.getUniqueId(), rawReward);
        if (result.changed()) {
            if (result.currentLocalLevel() > result.previousLocalLevel()) {
                ClassFormDefinition form = catalog.require(result.formId());
                player.sendMessage(ChatColorConverter.convert(ClassText.ui(ClassUiText.LEVEL_UP,
                        "$class", ClassText.formName(form), "$level", result.currentEffectiveLevel())));
            }
            CombatLevelDisplay.updateDisplay(player);
        }
        if (result.status() == AwardResult.Status.AT_CAP
                || result.status() == AwardResult.Status.PARTIALLY_APPLIED
                || (result.status() == AwardResult.Status.APPLIED
                && result.currentLocalLevel() >= result.localCap()))
            warnAtCap(player, result);
        return result;
    }

    public Set<Player> meaningfulParticipants(EliteEntity elite) {
        return participation.participants(elite);
    }

    private void load(Player player) {
        PlayerData loadedData = PlayerData.getPlayerData(player.getUniqueId());
        if (loadedData == null || !PlayerData.isDataLoaded(player.getUniqueId())) return;
        progression.load(player.getUniqueId()).whenComplete((snapshot, failure) ->
                Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
                    if (!player.isOnline() || Bukkit.getPlayer(player.getUniqueId()) != player || instance != this
                            || PlayerData.getPlayerData(player.getUniqueId()) != loadedData) return;
                    if (failure != null) {
                        progressionFailureWarnings.add(player.getUniqueId());
                        Logger.warn("Could not load [Beta] Advanced Combat System class data for " + player.getName()
                                + ": " + rootCause(failure).getMessage());
                        player.sendMessage(ChatColorConverter.convert(ClassText.ui(ClassUiText.CLASS_DATA_LOAD_FAILED)));
                        return;
                    }
                    progressionFailureWarnings.remove(player.getUniqueId());
                    com.magmaguy.elitemobs.quests.objectives.ClassUnlockObjective.refresh(player);
                    CombatLevelDisplay.updateDisplay(player);
                    reconcileRunLock(player);
                    reconcilePlayer(player);
                }));
    }

    private void tick() {
        Collection<? extends Player> onlinePlayers = Bukkit.getOnlinePlayers();
        passiveRuntime.tickItemUse(onlinePlayers);
        if (reconciliationTicks > 0) {
            reconciliationTicks--;
            return;
        }
        reconciliationTicks = 19;
        resources.tick(onlinePlayers, combatState::isInCombat);
        for (Player player : onlinePlayers) {
            if (!progression.isReady(player.getUniqueId())) {
                ProgressionReadiness readiness = progression.readiness(player.getUniqueId());
                reconcilePlayer(player);
                if (readiness == ProgressionReadiness.FAILED
                        && progressionFailureWarnings.add(player.getUniqueId())) {
                    Throwable failure = progression.failure(player.getUniqueId()).orElse(null);
                    Logger.warn("[Beta] Advanced Combat System class progression became unavailable for "
                            + player.getName() + (failure == null ? "." : ": " + rootCause(failure).getMessage()));
                    player.sendMessage(ChatColorConverter.convert(ClassText.ui(ClassUiText.CLASS_DATA_UNAVAILABLE)));
                }
                if (readiness == ProgressionReadiness.UNLOADED
                        && PlayerData.isDataLoaded(player.getUniqueId())) load(player);
                continue;
            }
            reconcileRunLock(player);
            reconcilePlayer(player);
        }
    }

    private void reconcileRunLock(Player player) {
        UUID playerId = player.getUniqueId();
        DungeonInstance dungeonInstance = PlayerData.getMatchInstance(player) instanceof DungeonInstance instance
                ? instance
                : null;
        UUID runId = dungeonInstance == null ? null : player.getWorld().getUID();
        if (PlayerData.getMatchInstance(player) instanceof
                com.magmaguy.elitemobs.advancedcombat.challenges.ClassChallengeInstance trial)
            runId = trial.runId();
        UUID lockedRunId = progression.lockedRunId(playerId).orElse(null);
        UUID previousRunId = runId == null
                ? observedRunIds.remove(playerId)
                : observedRunIds.put(playerId, runId);

        // A run lock intentionally survives logout. Reconcile against the actual current instance,
        // not only this session's observation map, so logging out while an instance closes cannot
        // strand the player on a stale class forever.
        if (lockedRunId != null && !lockedRunId.equals(runId)) {
            progression.unlockRun(playerId, lockedRunId);
            abilityEngine.deactivate(player);
            resources.close(player);
            lockedRunId = null;
        }
        if (runId != null && lockedRunId == null && !runId.equals(previousRunId)) {
            RunLockResult result = progression.lockRun(playerId, runId);
            if (result.status() == RunLockResult.Status.NO_SELECTED_FORM)
                player.sendMessage(ChatColorConverter.convert(ClassText.ui(ClassUiText.RUN_NO_CLASS)));
        }
    }

    private void reconcilePlayer(Player player) {
        reconcilePlayer(player, progression.activeSnapshot(player.getUniqueId()));
    }

    private void reconcilePlayer(Player player, Optional<ActiveProfileSnapshot> optional) {
        ActiveLineageSnapshot active = optional.map(ActiveProfileSnapshot::activeLineage).orElse(null);
        boolean controlsActive = inputRouter.controlsEnabled(player, active != null);
        if (!controlsActive) {
            endLobbyPractice(player);
            // Reconciliation ends an existing class session, not a classless ally's lifecycle.
            // Repeated idle cleanup would invalidate incoming flights and delayed support casts.
            if (resources.snapshot(player.getUniqueId()).isPresent()) abilityEngine.deactivate(player);
            resources.close(player);
            passiveRuntime.reconcile(player, false);
            return;
        }
        ClassResourceType resourceType = catalog.lineageOf(active.activeFormId()).resourceType();
        UUID runToken = optional.get().lockedRunId();
        if (!resources.isOpen(player.getUniqueId(), resourceType, runToken))
            resources.open(player, resourceType, runToken);
        passiveRuntime.reconcile(player, passiveActive.test(player));
        boolean waiting = isWaitingForMatch(player);
        if (waiting) {
            practicingPlayers.add(player.getUniqueId());
            resources.setPracticeMode(player, true);
            ActionBarCompositor.show(player, ActionBarCompositor.Source.CONTEXT_HINT,
                    ChatColorConverter.convert(controls(player)));
        } else endLobbyPractice(player);
        skillTutorial.prompt(player, progression, waiting, fLayerSupported(player));
    }

    private void endLobbyPractice(Player player) {
        resources.setPracticeMode(player, false);
        if (!practicingPlayers.remove(player.getUniqueId())) return;
        abilityEngine.deactivate(player);
        hudPresentation.discard(player.getUniqueId());
        ActionBarCompositor.clear(player, ActionBarCompositor.Source.CONTEXT_HINT);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMatchStart(MatchStartEvent event) {
        event.getInstance().getPlayers().forEach(this::endLobbyPractice);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMatchLeave(MatchLeaveEvent event) {
        endLobbyPractice(event.getPlayer());
    }

    private void reconcileAfterClassSelection(Player player) {
        // A selection is a hard ability-state boundary. Source-scoped fields, links and delayed
        // callbacks from the previous class must not survive merely because the player remains in
        // the same [Beta] Advanced Combat System world.
        abilityEngine.deactivate(player);
        reconcilePlayer(player);
        CombatLevelDisplay.updateDisplay(player);
    }

    private boolean mayChangeRunSelection(Player player) {
        if (PlayerData.getMatchInstance(player) instanceof DungeonInstance
                || PlayerData.getMatchInstance(player) instanceof
                com.magmaguy.elitemobs.advancedcombat.challenges.ClassChallengeInstance) {
            player.sendMessage(ChatColorConverter.convert(ClassText.ui(ClassUiText.RUN_SELECTION_LOCKED)));
            return false;
        }
        if (combatState.isInCombat(player.getUniqueId())) {
            player.sendMessage(ChatColorConverter.convert(ClassText.ui(ClassUiText.COMBAT_SELECTION_LOCKED)));
            return false;
        }
        return true;
    }

    private Optional<String> classLabel(UUID playerId) {
        return Optional.ofNullable(classIdentity(playerId)).map(ClassIdentity::label);
    }

    /** One source for the overhead label and the class placeholders, so the two cannot disagree. */
    private ClassIdentity classIdentity(UUID playerId) {
        ActiveLineageSnapshot active = progression.activeSnapshot(playerId)
                .map(ActiveProfileSnapshot::activeLineage)
                .orElse(null);
        if (active == null) return null;
        ClassFormDefinition form = catalog.require(active.activeFormId());
        int level = active.activeEffectiveLevel();
        String name = ClassText.formName(form);
        return new ClassIdentity(form.id(), name, level, ClassIdentityLabelFormatter.format(name, level));
    }

    private String renderHud(Player player) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        double health = player.getHealth();
        double maximumHealth = maxHealth == null ? health : maxHealth.getValue();
        String healthDisplay = AdvancedCombatRuntime.healthLine(CombatHealthFormatter.format(health),
                CombatHealthFormatter.format(maximumHealth));
        Optional<ActiveProfileSnapshot> optional = progression.activeSnapshot(player.getUniqueId());
        if (optional.isEmpty() || optional.get().activeLineage() == null)
            return hudPresentation.render(player.getUniqueId(),
                    new ClassHudPresentation.Vitals(health, maximumHealth,
                            player.getAbsorptionAmount(), 0D, 0D, null),
                    healthDisplay, ClassText.ui(ClassUiText.HUD_NO_CLASS), System.nanoTime());

        ActiveProfileSnapshot profile = optional.get();
        ActiveLineageSnapshot active = profile.activeLineage();
        ClassLineage lineage = catalog.lineageOf(active.activeFormId());
        ClassResourceController.Snapshot resource = resources.snapshot(player.getUniqueId()).orElse(null);
        double amount = resource == null ? 0D : resource.amount();
        double maximum = resource == null
                ? BuiltInClassContent.resourceDefinitions().get(lineage.resourceType()).maximum()
                : resource.maximum();
        String controls = controls(player);
        String compact = healthDisplay + " &8| &e" + resourceName(lineage.resourceType())
                + " " + Math.round(amount) + "/" + Math.round(maximum);
        if (isWaitingForMatch(player)) return compact;
        String reminder = "&b[" + active.activeEffectiveLevel() + "] "
                + ClassText.formName(lineage.activeForm()) + " &8| " + controls;
        return hudPresentation.render(player.getUniqueId(),
                new ClassHudPresentation.Vitals(health, maximumHealth,
                        player.getAbsorptionAmount(), amount, maximum, active.activeFormId()),
                compact, reminder, System.nanoTime());
    }

    private PassiveAggregate passivesFor(UUID playerId) {
        Optional<ActiveProfileSnapshot> optional = progression.activeSnapshot(playerId);
        if (optional.isEmpty() || optional.get().activeLineage() == null) return PassiveAggregate.NEUTRAL;
        ActiveLineageSnapshot active = optional.get().activeLineage();
        return PassiveAggregate.resolve(
                catalog.lineageOf(active.activeFormId()), active, passiveRegistry);
    }

    private AbilityMechanicModifiers abilityMechanicModifiers(Player player) {
        PassiveMechanics mechanics = passiveRuntime.mechanics(player);
        return new AbilityMechanicModifiers(
                mechanics.burstHealingMultiplier(),
                mechanics.periodicHealingMultiplier(),
                mechanics.groupedEnemyHealingMultiplier(),
                mechanics.periodicDurationMultiplier(),
                mechanics.shieldStrengthMultiplier(),
                mechanics.redirectedDamageMultiplier(),
                mechanics.controlDurationMultiplier(),
                mechanics.controlPotencyMultiplier());
    }

    private List<String> activeFormIds(Player player) {
        Optional<ActiveProfileSnapshot> optional = progression.activeSnapshot(player.getUniqueId());
        if (optional.isEmpty() || optional.get().activeLineage() == null) return List.of();
        return List.copyOf(catalog.lineageOf(
                optional.get().activeLineage().activeFormId()).formIds());
    }

    private Optional<ClassMinionManager.OwnerProfile> activeMinionProfile(Player player) {
        if (player == null || !ClassAbilityEligibility.isEligible(player)) return Optional.empty();
        return progression.activeSnapshot(player.getUniqueId())
                .flatMap(ActiveProfileSnapshot::optionalActiveLineage)
                .map(active -> new ClassMinionManager.OwnerProfile(
                        active.activeFormId(), active.activeEffectiveLevel()));
    }

    private void applyThreat(com.magmaguy.elitemobs.advancedcombat.abilities.AbilitySemantics.ThreatRequest request) {
        List<EliteEntity> affected = new ArrayList<>();
        for (LivingEntity enemy : request.enemies()) {
            EliteEntity elite = com.magmaguy.elitemobs.entitytracker.EntityTracker.getEliteMobEntity(enemy);
            if (elite == null) continue;
            elite.addThreat(request.caster(), request.amountPerEnemy());
            elite.forceTarget(request.caster(), request.forcedTargetTicks());
            affected.add(elite);
        }
        if (!affected.isEmpty()) {
            resources.onTaunt(request.caster(), affected.size());
            participation.recordThreat(request.caster(), affected);
        }
    }

    private void clearThreatLeases(Player player) {
        UUID playerId = player.getUniqueId();
        for (EliteEntity elite : com.magmaguy.elitemobs.entitytracker.EntityTracker
                .getEliteMobEntities().values())
            elite.clearForcedTarget(playerId);
    }

    private void recordAbilityContribution(Player caster, String abilityId, AbilityContribution contribution) {
        if (contribution == null || !contribution.isMeaningful()) return;
        // Damage resource gain comes from the canonical EliteMobDamagedByPlayerEvent carrying the
        // final applied value. Counting the ability result as well would award Fury twice.
        if (contribution.effectiveHealing() > 0D)
            resources.onEffectiveHealing(caster, contribution.effectiveHealing());
        if (contribution.mitigatedDamage() > 0D)
            resources.onDamagePrevented(caster, contribution.mitigatedDamage());
        if (contribution.effectiveHealing() > 0D || contribution.mitigatedDamage() > 0D)
            participation.recordSupport(caster);
    }

    private void warnAtCap(Player player, AwardResult result) {
        long now = System.nanoTime();
        Long previous = lastCapWarning.get(player.getUniqueId());
        if (previous != null && now - previous < CAP_WARNING_INTERVAL_NANOS) return;
        lastCapWarning.put(player.getUniqueId(), now);
        ClassFormDefinition form = catalog.require(result.formId());
        String message;
        if (result.capReason() == ProgressionCapReason.BAND_COMPLETE) {
            String choices = catalog.childrenOf(form.id()).stream()
                    .map(ClassText::formName)
                    .reduce((left, right) -> ClassText.ui(ClassUiText.OR, "$left", left, "$right", right))
                    .orElse("");
            message = choices.isBlank()
                    ? ClassText.ui(ClassUiText.XP_PAUSED_FINAL_CAP,
                    "$class", ClassText.formName(form), "$level", result.currentEffectiveLevel())
                    : ClassText.ui(ClassUiText.XP_PAUSED_CHOOSE, "$class", ClassText.formName(form),
                    "$level", result.currentEffectiveLevel(), "$choices", choices);
        } else {
            String skills = result.limitingSkills().isEmpty()
                    ? ClassText.ui(ClassUiText.XP_PAUSED_REQUIRED_SKILLS)
                    : result.limitingSkills().stream().map(ClassText::skillName).reduce(ClassText::and).orElseThrow();
            message = ClassText.ui(ClassUiText.XP_PAUSED_SKILLS, "$class", ClassText.formName(form),
                    "$level", result.currentEffectiveLevel(), "$needed", skills);
        }
        player.sendMessage(ChatColorConverter.convert(message));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamagesElite(EliteMobDamagedByPlayerEvent event) {
        if (com.magmaguy.elitemobs.combatsystem.CombatDamageContext.isDamageTransferActive()) return;
        if (!mechanicsActive(event.getPlayer()) || event.getDamage() <= 0D) return;
        resources.onDamageDealt(event.getPlayer(), event.getDamage());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamagesNonElite(EntityDamageByEntityEvent event) {
        // Fires for every entity hit on the server: rule out non-player damagers before any target lookups.
        Player attacker = event.getDamager() instanceof Player player ? player
                : event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter ? shooter : null;
        if (attacker == null) return;
        if (!(event.getEntity() instanceof LivingEntity target) || target instanceof ArmorStand
                || target.hasMetadata("NPC") || EntityTracker.getNPCEntity(target) != null
                || event.getFinalDamage() <= 0D) return;
        // Elite hits already award resources through their normalized combat event.
        if (EntityTracker.getEliteMobEntity(target) != null) return;
        if (attacker.equals(target) || !mechanicsActive(attacker)) return;
        resources.onDamageDealt(attacker, event.getFinalDamage());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEliteDamagesPlayer(PlayerDamagedByEliteMobEvent event) {
        if (!mechanicsActive(event.getPlayer()) || event.getDamage() <= 0D) return;
        resources.onDamageReceived(event.getPlayer(), event.getDamage());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTakesDamage(org.bukkit.event.entity.EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player
                && mechanicsActive(player) && event.getFinalDamage() > 0D)
            resources.observeDamage(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEliteDeath(EliteMobDeathEvent event) {
        participation.clear(event.getEliteEntity());
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerDataLoaded(PlayerDataLoadedEvent event) {
        load(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        hudPresentation.discard(player.getUniqueId());
        abilityEngine.deactivate(player);
        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            if (!player.isOnline() || instance != this) return;
            reconcilePlayer(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        hudPresentation.discard(player.getUniqueId());
        abilityEngine.deactivate(player);
        resources.discard(player);
        passiveRuntime.discard(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        try {
            endLobbyPractice(player);
            skillTutorial.discard(playerId);
            hudPresentation.discard(playerId);
            boolean retainRunState = progression.lockedRunId(playerId).isPresent();
            abilityEngine.deactivate(player);
            if (retainRunState) resources.suspend(player);
            else resources.discard(player);
            passiveRuntime.discard(player);
            participation.discard(playerId);
            observedRunIds.remove(playerId);
            lastCapWarning.remove(playerId);
            progressionFailureWarnings.remove(playerId);
            String playerName = player.getName();
            java.util.concurrent.CompletableFuture<Void> flush = progression.flush(playerId);
            progression.unload(playerId);
            flush.whenComplete((ignored, failure) -> {
                if (failure != null)
                    Logger.warn("Could not flush [Beta] Advanced Combat System class progression for "
                            + playerName + ": " + rootCause(failure).getMessage());
            });
        } finally {
            // Deactivation emits lifecycle evidence, so discard after its last observation.
            abilityEvidence.discard(playerId);
        }
    }

    @Override
    public void close() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
        HandlerList.unregisterAll(this);
        passiveRuntime.shutdown();
        inputRouter.shutdown();
        HandlerList.unregisterAll(inputRouter);
        magicWeaponIntegration.close();
        for (Player player : Bukkit.getOnlinePlayers()) abilityEngine.deactivate(player);
        abilityEngine.close();
        resources.shutdown();
        hudPresentation.clear();
        skillTutorial.clear();
        for (Player player : Bukkit.getOnlinePlayers())
            ActionBarCompositor.clear(player, ActionBarCompositor.Source.CONTEXT_HINT);
        practicingPlayers.clear();
        participation.clearAll();
        observedRunIds.clear();
        lastCapWarning.clear();
        progressionFailureWarnings.clear();
        abilityEvidence.clear();
        AdvancedCombatRuntime.clearHudProvider();
        PlayerIdentityLabelRenderer.clearClassLabelProvider();
        for (Player player : Bukkit.getOnlinePlayers()) CombatLevelDisplay.updateDisplay(player);
        try {
            progression.closeAsync().join();
        } catch (CompletionException exception) {
            Logger.warn("Could not flush [Beta] Advanced Combat System class progression during shutdown: "
                    + rootCause(exception).getMessage());
        }
        weaponAffinity.shutdown();
        ClassAbilityEligibility.clear();
        if (instance == this) instance = null;
    }

    private static final long CONTROL_TOGGLE_NOTICE_DELAY_TICKS = 100L;

    /** Announces the outside-content control toggle to players with an unlocked class. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoinControlToggleNotice(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(MetadataHandler.PLUGIN, () -> {
            if (!player.isOnline() || !AdvancedCombatSystemConfig.isEnabled()) return;
            if (!AdvancedCombatSystemConfig.isShowJoinMessage()) return;
            if (!outsideControlsAllowed()) return;
            // With the mode in every world there is no outside-content toggle to announce.
            if (AdvancedCombatScope.everywhere()) return;
            if (!progression.snapshot(player.getUniqueId())
                    .map(profile -> profile.forms().values().stream().anyMatch(FormProgressSnapshot::unlocked))
                    .orElse(false)) return;
            player.sendMessage(ChatColorConverter.convert(controlToggleNotice(fLayerSupported(player))));
        }, CONTROL_TOGGLE_NOTICE_DELAY_TICKS);
    }

    /** The join notice for the outside-content control toggle, before colour conversion. */
    static String controlToggleNotice(boolean fLayerSupported) {
        return ClassText.ui(fLayerSupported ? ClassUiText.CONTROLS_NOTICE_JAVA : ClassUiText.CONTROLS_NOTICE_BEDROCK,
                "$system", ClassPresentationTheme.gradient(ClassPresentationTheme.ELITE,
                        ClassText.ui(ClassUiText.SYSTEM_NAME)));
    }

    /** The action-bar refusal when the active class cannot pay for an ability. */
    static String notEnoughResource(String resourceName, String amount, int cost) {
        return ClassText.ui(ClassUiText.NOT_ENOUGH_RESOURCE,
                "$resource", resourceName, "$amount", amount, "$cost", cost);
    }

    private static void sendFeedback(Player player, String message) {
        ActionBarCompositor.show(
                player,
                ActionBarCompositor.Source.SKILL_FEEDBACK,
                ChatColorConverter.convert(message));
    }

    private static String failureMessage(String abilityName, AbilityFailureReason reason, FixedAbilitySpec spec) {
        double reach = spec.tuning().range() > 0D ? spec.tuning().range() : spec.tuning().radius();
        return failureMessage(abilityName, reason, reach);
    }

    /** Why an ability refused to fire, before colour conversion; {@code reach} 0 means "in range". */
    static String failureMessage(String abilityName, AbilityFailureReason reason, double reach) {
        String within = reach > 0D
                ? ClassText.ui(ClassUiText.FAILURE_WITHIN_BLOCKS, "$blocks", Math.round(reach))
                : ClassText.ui(ClassUiText.FAILURE_IN_RANGE);
        ClassUiText line = switch (reason) {
            case NO_VALID_TARGET -> ClassUiText.FAILURE_NO_VALID_TARGET;
            case NO_CORPSE -> ClassUiText.FAILURE_NO_CORPSE;
            case PATH_BLOCKED -> ClassUiText.FAILURE_PATH_BLOCKED;
            case UNSAFE_DESTINATION -> ClassUiText.FAILURE_UNSAFE_DESTINATION;
            case NOT_MOVING -> ClassUiText.FAILURE_NOT_MOVING;
            case NO_ELITE_TARGET -> ClassUiText.FAILURE_NO_ELITE_TARGET;
            case NO_LARGE_TARGET -> ClassUiText.FAILURE_NO_LARGE_TARGET;
            case NO_BOSS_TARGET -> ClassUiText.FAILURE_NO_BOSS_TARGET;
            case NO_LOW_HEALTH_ALLY -> ClassUiText.FAILURE_NO_LOW_HEALTH_ALLY;
            case NO_WOUNDED_TARGET -> ClassUiText.FAILURE_NO_WOUNDED_TARGET;
            case ENGINE_CLOSED, WRONG_THREAD, ABILITY_NOT_REGISTERED -> ClassUiText.FAILURE_INTERNAL;
            case INVALID_LEVEL, INVALID_PLAYER, NONE -> ClassUiText.FAILURE_UNAVAILABLE;
        };
        return ClassText.ui(line, "$reach", within, "$ability", abilityName);
    }

    private static String abilityId(ClassLineage lineage, AbilitySlot slot) {
        return switch (slot) {
            case MOBILITY -> lineage.mobility().id();
            case SIGNATURE -> lineage.signature().id();
            case UTILITY -> lineage.utility().id();
        };
    }

    private static String abilityName(ClassLineage lineage, AbilitySlot slot) {
        return switch (slot) {
            case MOBILITY -> ClassText.abilityName(lineage.mobility());
            case SIGNATURE -> ClassText.abilityName(lineage.signature());
            case UTILITY -> ClassText.abilityName(lineage.utility());
        };
    }

    private static String resourceName(ClassResourceType type) {
        return ClassText.resourceName(type);
    }

    private static Throwable rootCause(Throwable throwable) {
        Throwable cause = throwable;
        while (cause.getCause() != null) cause = cause.getCause();
        return cause;
    }
}
