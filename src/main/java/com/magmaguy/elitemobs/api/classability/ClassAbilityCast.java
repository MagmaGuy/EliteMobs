package com.magmaguy.elitemobs.api.classability;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Optional;

/**
 * One cast of a custom ability: who cast it, from which form and slot, and the EliteMobs services
 * the ability may use.
 *
 * <p>A cast is {@linkplain #active() active} while its handler runs and for as long as it has a
 * task scheduled through {@link #runLater} or {@link #runTimer}. An ability that finishes later,
 * such as a projectile that lands in the addon's own listener, keeps its cast active by scheduling
 * its expiry. Once a cast has ended, targeting finds nothing, {@link #damage} deals nothing,
 * {@link #authorizeEffect} refuses and scheduling throws, so an ability cannot keep dealing class
 * damage after EliteMobs cancelled it.</p>
 */
public interface ClassAbilityCast {

    Player caster();

    /** Whether this cast may still act. See the class description. */
    boolean active();

    /** Key the ability was registered under. */
    NamespacedKey abilityKey();

    /** Id of the caster's active class form, the one this ability is bound to. */
    String formId();

    ClassAbilitySlot slot();

    /** The caster's effective class level at cast time, 1 to 100. Damage scales with it. */
    int classLevel();

    /**
     * The factor the caster's cast-time gear gives this cast's damage against {@code target}: the
     * main-hand weapon's level against the elite (0.5 with no weapon, 1.0 matched, up to 1.25),
     * times {@code 1 + 0.06 x sqrt(Sharpness and Power levels worn)}, times the class weapon
     * affinity (1.1 class weapon, 0.8 off-class). Already included in {@link #damage}; read it to
     * scale your own effects or to show it. 0 when the target is not an elite.
     */
    double gearMultiplier(LivingEntity target);

    /**
     * Whether the caster may act on this entity with a class ability right now. Class abilities
     * only ever affect EliteMobs elites the caster is allowed to fight.
     */
    boolean canTarget(LivingEntity candidate);

    /** The targetable elite under the caster's crosshair within {@code range} blocks, not behind terrain. */
    Optional<LivingEntity> aimedEnemy(double range);

    /** Targetable elites within {@code radius} blocks of {@code center}, nearest first. */
    List<LivingEntity> enemiesNear(Location center, double radius);

    /** Where the caster's line of sight ends: the first block hit, or the point {@code range} blocks out. */
    Location aimedLocation(double range);

    /**
     * Deals single-target class ability damage. {@code multiplier} is the ability's strength: 1.0
     * is one basic hit with the caster's main-hand weapon and gear at their class level against this
     * elite, the same unit built-in abilities are tuned in. The weapon's level against the elite, the
     * Sharpness and Power worn in all six slots and the class weapon affinity are read once, when the
     * cast starts, and kept for every hit of the cast, including work scheduled with
     * {@link #runLater}; {@link #gearMultiplier} gives that factor. The hit is attributed to the
     * caster and passes through target authorization, the cancellable
     * {@code ClassAbilityAffectEliteEvent}, class passives, elite defenses and the normal EliteMobs
     * damage events, so resource gain, threat and kill credit follow as for built-in abilities.
     *
     * @return the health actually removed; 0 when the target is not allowed or the hit was cancelled
     */
    double damage(LivingEntity target, double multiplier);

    /** As {@link #damage}, for a hit that is part of an area effect, which some passives treat differently. */
    double areaDamage(LivingEntity target, double multiplier);

    /**
     * Asks EliteMobs whether this cast may apply a hostile non-damage effect to the target. Runs the
     * same target authorization, displacement immunity and cancellable
     * {@code ClassAbilityAffectEliteEvent} as built-in abilities. Apply the effect only on true.
     */
    boolean authorizeEffect(LivingEntity target, ClassAbilityHostileEffect effect);

    /**
     * Runs {@code work} once, {@code delayTicks} from now, as part of this cast. EliteMobs cancels
     * the task instead of running it when the caster dies, quits, changes world or class or leaves
     * class combat, when the ability or its owner is unregistered, and when EliteMobs shuts down.
     * A task that throws ends the cast the same way.
     *
     * @throws IllegalStateException when the cast has ended
     */
    BukkitTask runLater(long delayTicks, Runnable work);

    /** Repeating form of {@link #runLater}. Cancel the returned task when the effect is over. */
    BukkitTask runTimer(long delayTicks, long periodTicks, Runnable work);

    /**
     * Registers cleanup that runs once if this cast is cancelled while it still has scheduled
     * tasks, for example to remove an entity the ability spawned. It does not run when the tasks
     * finish or are cancelled by the addon itself.
     */
    void onCancel(Runnable cleanup);
}
