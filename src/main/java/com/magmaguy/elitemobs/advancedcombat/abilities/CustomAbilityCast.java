package com.magmaguy.elitemobs.advancedcombat.abilities;

import com.magmaguy.elitemobs.advancedcombat.addon.CustomClassAbilities;
import com.magmaguy.elitemobs.advancedcombat.damage.AdvancedDamageScaling;
import com.magmaguy.elitemobs.api.classability.ClassAbilityCast;
import com.magmaguy.elitemobs.api.classability.ClassAbilityCastResult;
import com.magmaguy.elitemobs.api.classability.ClassAbilityHostileEffect;
import com.magmaguy.elitemobs.api.classability.ClassAbilitySlot;
import com.magmaguy.elitemobs.combatsystem.ClassAbilityGearDebug;
import com.magmaguy.elitemobs.combatsystem.CombatDamageContext;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

/**
 * One cast of an addon ability. It hands the handler the engine's own targeting, authorization and
 * damage path, and owns the cast's scheduled work so the engine can cancel it with the caster.
 */
final class CustomAbilityCast implements ClassAbilityCast, CustomClassAbilities.Session {
    private final Plugin plugin;
    private final CustomClassAbilities registry;
    private final CustomClassAbilities.Bound bound;
    private final Player caster;
    private final CastContext cast;
    private final AbilitySemantics semantics;
    private final AbilityTargeting targeting;
    private final ClassAbilityDamage damage;
    private final BooleanSupplier casterStillCasting;
    private final Set<BukkitTask> tasks = new HashSet<>();
    private final List<Runnable> cleanups = new ArrayList<>();
    private boolean inHandler;
    private int runningTasks;
    private boolean cancelled;
    private double handlerDamage;

    CustomAbilityCast(
            Plugin plugin,
            CustomClassAbilities registry,
            CustomClassAbilities.Bound bound,
            Player caster,
            CastContext cast,
            AbilitySemantics semantics,
            AbilityTargeting targeting,
            ClassAbilityDamage damage,
            BooleanSupplier casterStillCasting) {
        this.plugin = plugin;
        this.registry = registry;
        this.bound = bound;
        this.caster = caster;
        this.cast = cast;
        this.semantics = semantics;
        this.targeting = targeting;
        this.damage = damage;
        this.casterStillCasting = casterStillCasting;
    }

    /** Runs the handler. Anything but a success leaves no pending work behind. */
    AbilityResult execute() {
        String abilityId = bound.spec().id();
        ClassAbilityCastResult outcome;
        inHandler = true;
        try {
            outcome = bound.registration().handler().cast(this);
        } catch (RuntimeException failure) {
            plugin.getLogger().log(Level.SEVERE, "Custom class ability " + abilityId + " from "
                    + bound.registration().owner().getName() + " failed", failure);
            outcome = ClassAbilityCastResult.UNAVAILABLE;
        } finally {
            inHandler = false;
        }
        if (outcome == null) {
            plugin.getLogger().warning("Custom class ability " + abilityId + " from "
                    + bound.registration().owner().getName() + " returned no result");
            outcome = ClassAbilityCastResult.UNAVAILABLE;
        }
        // The handler may have unregistered its own ability, which already cancelled this cast.
        if (outcome != ClassAbilityCastResult.SUCCESS) {
            cancel();
            return AbilityResult.failure(abilityId, switch (outcome) {
                case NO_VALID_TARGET -> AbilityFailureReason.NO_VALID_TARGET;
                case PATH_BLOCKED -> AbilityFailureReason.PATH_BLOCKED;
                default -> AbilityFailureReason.INVALID_PLAYER;
            });
        }
        AbilityContribution contribution = new AbilityContribution(handlerDamage, 0, 0, 0, 0, 0, 0);
        return pending()
                ? AbilityResult.scheduled(abilityId, contribution)
                : AbilityResult.success(abilityId, contribution);
    }

    @Override
    public Player caster() {
        return caster;
    }

    @Override
    public NamespacedKey abilityKey() {
        return bound.registration().key();
    }

    @Override
    public String formId() {
        return bound.formId();
    }

    @Override
    public ClassAbilitySlot slot() {
        return switch (bound.slot()) {
            case MOBILITY -> ClassAbilitySlot.MOBILITY;
            case SIGNATURE -> ClassAbilitySlot.SIGNATURE;
            case UTILITY -> ClassAbilitySlot.UTILITY;
        };
    }

    @Override
    public int classLevel() {
        return cast.effectiveLevel();
    }

    @Override
    public double gearMultiplier(LivingEntity target) {
        if (!valid(target)) return 0D;
        return AdvancedDamageScaling.classAbilityGearMultiplier(
                EntityTracker.getEliteMobEntity(target), cast.effectiveLevel(), cast.gear());
    }

    @Override
    public boolean active() {
        return !cancelled && (inHandler || runningTasks > 0 || pending());
    }

    @Override
    public boolean canTarget(LivingEntity candidate) {
        return active() && valid(candidate) && semantics.canTargetEnemy(caster, candidate, bound.spec());
    }

    @Override
    public Optional<LivingEntity> aimedEnemy(double range) {
        if (!active()) return Optional.empty();
        return targeting.aimedEnemy(caster, bound.spec(), range);
    }

    @Override
    public List<LivingEntity> enemiesNear(Location center, double radius) {
        Objects.requireNonNull(center, "center");
        if (!active()) return List.of();
        return targeting.enemiesNear(caster, center, radius, bound.spec());
    }

    @Override
    public Location aimedLocation(double range) {
        return targeting.aimedLocation(caster, range);
    }

    @Override
    public double damage(LivingEntity target, double multiplier) {
        return damage(target, multiplier, CombatDamageContext.ClassAbilityDamageDomain.SINGLE_TARGET_DIRECT);
    }

    @Override
    public double areaDamage(LivingEntity target, double multiplier) {
        return damage(target, multiplier, CombatDamageContext.ClassAbilityDamageDomain.AREA_DIRECT);
    }

    private double damage(
            LivingEntity target,
            double multiplier,
            CombatDamageContext.ClassAbilityDamageDomain domain) {
        if (!Double.isFinite(multiplier) || multiplier < 0D)
            throw new IllegalArgumentException("multiplier must be finite and non-negative");
        if (!active() || multiplier == 0D || !valid(target)
                || !semantics.canApplyEnemyEffect(caster, target, bound.spec(), AbilityEffect.DAMAGE)) return 0D;
        EliteEntity elite = EntityTracker.getEliteMobEntity(target);
        double amount = AdvancedDamageScaling.classAbility(elite, cast.effectiveLevel(), multiplier, cast.gear());
        ClassAbilityGearDebug.report(caster, bound.spec().id(), elite, cast.effectiveLevel(), cast.gear());
        double dealt = damage.apply(caster, null, target, amount, domain);
        if (dealt <= 0D) return 0D;
        semantics.observe(AbilityRuntimeObservation.effect(
                AbilityRuntimeObservation.Kind.DAMAGE,
                caster.getUniqueId(), target.getUniqueId(), bound.spec().id(),
                dealt, 0, AbilityEffect.DAMAGE));
        if (inHandler) handlerDamage += dealt;
        else semantics.recordContribution(caster, bound.spec().id(),
                new AbilityContribution(dealt, 0, 0, 0, 0, 0, 0));
        return dealt;
    }

    @Override
    public boolean authorizeEffect(LivingEntity target, ClassAbilityHostileEffect effect) {
        Objects.requireNonNull(effect, "effect");
        return active() && valid(target)
                && semantics.canApplyEnemyEffect(caster, target, bound.spec(), internal(effect));
    }

    @Override
    public BukkitTask runLater(long delayTicks, Runnable work) {
        return schedule(work, delayTicks, -1L);
    }

    @Override
    public BukkitTask runTimer(long delayTicks, long periodTicks, Runnable work) {
        if (periodTicks < 1L) throw new IllegalArgumentException("periodTicks must be at least 1");
        return schedule(work, delayTicks, periodTicks);
    }

    private BukkitTask schedule(Runnable work, long delayTicks, long periodTicks) {
        Objects.requireNonNull(work, "work");
        if (!active()) throw new IllegalStateException("This class ability cast has ended");
        CastTask runnable = new CastTask(work, periodTicks < 1L);
        long delay = Math.max(0L, delayTicks);
        BukkitTask task = periodTicks < 1L
                ? runnable.runTaskLater(plugin, delay)
                : runnable.runTaskTimer(plugin, delay, periodTicks);
        runnable.task = task;
        tasks.add(task);
        registry.track(this);
        return task;
    }

    @Override
    public void onCancel(Runnable cleanup) {
        cleanups.add(Objects.requireNonNull(cleanup, "cleanup"));
    }

    @Override
    public UUID casterId() {
        return caster.getUniqueId();
    }

    @Override
    public CustomClassAbilities.Registration registration() {
        return bound.registration();
    }

    /** True while a scheduled task has yet to run. Tasks the addon cancelled itself do not count. */
    @Override
    public boolean pending() {
        tasks.removeIf(BukkitTask::isCancelled);
        return !tasks.isEmpty();
    }

    @Override
    public void cancel() {
        if (cancelled) return;
        boolean interrupted = pending();
        cancelled = true;
        for (BukkitTask task : new ArrayList<>(tasks)) task.cancel();
        tasks.clear();
        registry.untrack(this);
        if (!interrupted) return;
        for (Runnable cleanup : cleanups) {
            try {
                cleanup.run();
            } catch (RuntimeException failure) {
                plugin.getLogger().log(Level.SEVERE, "Cleanup of custom class ability "
                        + bound.spec().id() + " failed", failure);
            }
        }
    }

    private void settle() {
        if (!cancelled && runningTasks == 0 && !inHandler && !pending()) registry.untrack(this);
    }

    private static boolean valid(LivingEntity entity) {
        return entity != null && entity.isValid() && !entity.isDead() && entity.getHealth() > 0D;
    }

    private static AbilityEffect internal(ClassAbilityHostileEffect effect) {
        return switch (effect) {
            case KNOCKBACK -> AbilityEffect.KNOCKBACK;
            case PULL -> AbilityEffect.PULL;
            case LAUNCH -> AbilityEffect.LAUNCH;
            case SLOW -> AbilityEffect.SLOW;
            case WEAKEN -> AbilityEffect.WEAKEN;
            case GLOW -> AbilityEffect.GLOW;
            case ROOT -> AbilityEffect.ROOT;
            case FEAR -> AbilityEffect.FEAR;
            case INTERRUPT -> AbilityEffect.INTERRUPT;
            case BURN -> AbilityEffect.BURN;
        };
    }

    /** A failing task ends the whole cast: partial gameplay work must never be replayed. */
    private final class CastTask extends BukkitRunnable {
        private final Runnable work;
        private final boolean once;
        private BukkitTask task;

        private CastTask(Runnable work, boolean once) {
            this.work = work;
            this.once = once;
        }

        @Override
        public void run() {
            if (cancelled) return;
            if (!casterStillCasting.getAsBoolean() || !registry.isCurrent(bound.registration())) {
                CustomAbilityCast.this.cancel();
                return;
            }
            runningTasks++;
            try {
                work.run();
            } catch (RuntimeException failure) {
                plugin.getLogger().log(Level.SEVERE, "Stopped failed custom class ability "
                        + bound.spec().id(), failure);
                CustomAbilityCast.this.cancel();
            } finally {
                runningTasks--;
                if (once) tasks.remove(task);
                settle();
            }
        }
    }
}
