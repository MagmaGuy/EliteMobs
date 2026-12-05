package com.magmaguy.elitemobs.advancedcombat.presentation;

import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityEffect;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityFamily;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityLevelScaling;
import com.magmaguy.elitemobs.advancedcombat.abilities.ActiveAbilityLevelScaling;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityMechanic;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityTuning;
import com.magmaguy.elitemobs.advancedcombat.abilities.FixedAbilitySpec;
import com.magmaguy.elitemobs.advancedcombat.abilities.FrenzyScalingPolicy;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilityDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassLineage;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static com.magmaguy.elitemobs.advancedcombat.presentation.ClassText.ui;

/** Builds the short action-bar receipt for one committed class ability. */
public final class ClassAbilityActivationFeedback {
    private static final double DEFAULT_STRENGTH_MULTIPLIER = 1.15D;
    private static final double DEFAULT_PROTECTION_MULTIPLIER = .80D;

    private ClassAbilityActivationFeedback() {
    }

    public static String message(
            ClassLineage lineage,
            AbilitySlot slot,
            FixedAbilitySpec spec,
            int effectiveLevel) {
        return message(lineage, slot, spec, effectiveLevel, spec.resourceCost());
    }

    public static String message(
            ClassLineage lineage,
            AbilitySlot slot,
            FixedAbilitySpec spec,
            int effectiveLevel,
            double spentResource) {
        if (!Double.isFinite(spentResource) || spentResource < 0D)
            throw new IllegalArgumentException("Spent resource must be finite and non-negative");
        Objects.requireNonNull(lineage, "lineage");
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(spec, "spec");
        AbilityDefinition ability = ability(lineage, slot);
        if (!ability.id().equals(spec.id()))
            throw new IllegalArgumentException("Ability definition and mechanic do not match");

        StringBuilder message = new StringBuilder(ClassPresentationTheme.resourceGradient(
                lineage.resourceType(), ClassText.abilityName(ability) + "!"));
        if (slot != AbilitySlot.MOBILITY) {
            String summary = summary(spec, effectiveLevel);
            if (!summary.isBlank()) message.append(" &f").append(summary);
        }
        message.append(" &c-").append(number(spentResource))
                .append(" &f").append(ClassText.resourceName(lineage.resourceType()));
        return message.toString();
    }

    /** Receipt for an addon ability: its name and the spend. EliteMobs cannot describe its effects. */
    public static String customMessage(ClassLineage lineage, String abilityName, double spentResource) {
        if (!Double.isFinite(spentResource) || spentResource < 0D)
            throw new IllegalArgumentException("Spent resource must be finite and non-negative");
        Objects.requireNonNull(lineage, "lineage");
        Objects.requireNonNull(abilityName, "abilityName");
        return ClassPresentationTheme.resourceGradient(lineage.resourceType(), abilityName + "!")
                + " &c-" + number(spentResource) + " &f" + ClassText.resourceName(lineage.resourceType());
    }

    static String summary(FixedAbilitySpec spec, int effectiveLevel) {
        AbilityTuning tuning = spec.tuning();
        double levelScale = AbilityLevelScaling.multiplier(effectiveLevel);
        int levelDuration = ActiveAbilityLevelScaling.durationTicks(
                tuning.durationTicks(), effectiveLevel);
        List<String> outcomes = new ArrayList<>(3);
        boolean missingHealthScaling = spec.executionTraits().mechanics()
                .contains(AbilityMechanic.MISSING_HEALTH_SCALING);

        // A death guard's whole point is the death it refuses, so that leads the receipt.
        if (spec.executionTraits().mechanics().contains(AbilityMechanic.DEATH_GUARD))
            outcomes.add(lasting(ui(spec.executionTraits().mechanics().contains(AbilityMechanic.WARD_ANCHOR)
                    ? ClassUiText.RECEIPT_WARD_DEATH_GUARD : ClassUiText.RECEIPT_DEATH_GUARD),
                    Math.max(20, levelDuration)));
        boolean rapidStrikes = spec.executionTraits().mechanics().contains(AbilityMechanic.RAPID_STRIKES);
        if (spec.family() == AbilityFamily.SUMMON) {
            outcomes.add(lasting(ui(ClassUiText.RECEIPT_SUMMON), tuning.durationTicks()));
        } else if (spec.effects().contains(AbilityEffect.DAMAGE) && tuning.damageMultiplier() > 0D) {
            int deliveries = Math.max(1, tuning.repetitions()) * Math.max(1, tuning.projectileCount());
            String factor = number(tuning.damageMultiplier() * levelScale) + "x";
            String damage;
            if (spec.executionTraits().mechanics().contains(AbilityMechanic.EXPANDING_PULSES)) {
                damage = ui(ClassUiText.RECEIPT_EXPANDING_HIT, "$factor", factor);
            } else if (spec.executionTraits().mechanics()
                    .contains(AbilityMechanic.PROJECTILE_BOMBARDMENT)) {
                damage = ui(ClassUiText.RECEIPT_ARROWS, "$count", deliveries, "$factor", factor);
            } else if (rapidStrikes) {
                damage = ui(ClassUiText.RECEIPT_STRIKES, "$count", deliveries, "$factor", factor);
            } else {
                damage = deliveries > 1
                        ? ui(ClassUiText.RECEIPT_HITS, "$count", deliveries, "$factor", factor)
                        : ui(ClassUiText.RECEIPT_DAMAGE_FACTOR, "$factor", factor);
            }
            if (tuning.repetitions() > 1 && !rapidStrikes) damage = spread(damage, tuning.durationTicks());
            outcomes.add(damage);
        }
        if (spec.effects().contains(AbilityEffect.HEAL) && tuning.healingFraction() > 0D) {
            String heal = ui(ClassUiText.RECEIPT_HEAL, "$percent", percent(tuning.healingFraction() * levelScale));
            if (tuning.repetitions() > 1) heal = spread(heal, tuning.durationTicks());
            outcomes.add(heal);
        }
        if (spec.executionTraits().mechanics().contains(AbilityMechanic.HEAL_ECHO)) {
            double echoFraction = ActiveAbilityLevelScaling.amount(.55D, effectiveLevel);
            outcomes.add(lasting(ui(ClassUiText.RECEIPT_HEAL_ECHO, "$percent", percent(echoFraction)), levelDuration));
        }
        if (spec.effects().contains(AbilityEffect.SPELL_STRENGTH)) {
            double multiplier = tuning.modifierMultiplier() > 1D
                    ? tuning.modifierMultiplier()
                    : DEFAULT_STRENGTH_MULTIPLIER;
            multiplier = ActiveAbilityLevelScaling.modifier(multiplier, effectiveLevel);
            outcomes.add(lasting(ui(ClassUiText.RECEIPT_SPELL_DAMAGE, "$percent", percent(multiplier - 1D)),
                    levelDuration));
        }
        if (spec.effects().contains(AbilityEffect.SELF_VULNERABLE)) {
            double multiplier = tuning.modifierMultiplier() > 1D
                    ? tuning.modifierMultiplier()
                    : 1.15D;
            multiplier = ActiveAbilityLevelScaling.modifier(multiplier, effectiveLevel);
            outcomes.add(lasting(ui(ClassUiText.RECEIPT_DAMAGE_TAKEN, "$percent", percent(multiplier - 1D)),
                    levelDuration));
        }
        if (spec.effects().contains(AbilityEffect.SHIELD) && tuning.shieldFraction() > 0D)
            outcomes.add(lasting(ui(ClassUiText.RECEIPT_SHIELD, "$percent", percent(tuning.shieldFraction() * levelScale)),
                    levelDuration));
        if (spec.effects().contains(AbilityEffect.STRENGTH)) {
            double multiplier = tuning.modifierMultiplier() > 1D
                    ? tuning.modifierMultiplier()
                    : DEFAULT_STRENGTH_MULTIPLIER;
            multiplier = ActiveAbilityLevelScaling.modifier(multiplier, effectiveLevel);
            if (missingHealthScaling)
                outcomes.add(ui(ClassUiText.RECEIPT_DAMAGE_UP_TO, "$percent", percent(multiplier - 1D)));
            else outcomes.add(lasting(ui(ClassUiText.RECEIPT_DAMAGE_BONUS, "$percent", percent(multiplier - 1D)),
                    levelDuration));
        }
        if (spec.effects().contains(AbilityEffect.PARTY_DAMAGE_MARK) && tuning.modifierMultiplier() > 1D) {
            double multiplier = ActiveAbilityLevelScaling.modifier(
                    tuning.modifierMultiplier(), effectiveLevel);
            outcomes.add(lasting(ui(ClassUiText.RECEIPT_MARKED_DAMAGE, "$percent", percent(multiplier - 1D)),
                    levelDuration));
        }
        if (spec.effects().contains(AbilityEffect.SELF_PROTECT)
                || spec.effects().contains(AbilityEffect.ALLY_PROTECT)) {
            double multiplier = tuning.modifierMultiplier() > 0D && tuning.modifierMultiplier() < 1D
                    ? tuning.modifierMultiplier()
                    : DEFAULT_PROTECTION_MULTIPLIER;
            multiplier = ActiveAbilityLevelScaling.modifier(multiplier, effectiveLevel);
            outcomes.add(lasting(ui(ClassUiText.RECEIPT_DAMAGE_REDUCTION, "$percent", percent(1D - multiplier)),
                    levelDuration));
        }
        if (spec.effects().contains(AbilityEffect.LIFESTEAL)) {
            boolean timedWindow = spec.executionTraits().mechanics()
                    .contains(AbilityMechanic.LIFESTEAL_WINDOW);
            String lifesteal = ui(ClassUiText.RECEIPT_LIFESTEAL);
            outcomes.add(timedWindow ? lasting(lifesteal, levelDuration) : lifesteal);
        }
        if (spec.effects().contains(AbilityEffect.CLEANSE)) outcomes.add(ui(ClassUiText.RECEIPT_CLEANSE));
        double displacement = ActiveAbilityLevelScaling.displacement(
                tuning.displacement(), effectiveLevel);
        if (displacement > 0D) {
            if (spec.effects().contains(AbilityEffect.KNOCKBACK))
                outcomes.add(ui(ClassUiText.RECEIPT_KNOCKBACK, "$distance", number(displacement)));
            else if (spec.effects().contains(AbilityEffect.PULL))
                outcomes.add(ui(ClassUiText.RECEIPT_PULL, "$distance", number(displacement)));
            else if (spec.effects().contains(AbilityEffect.LAUNCH))
                outcomes.add(ui(ClassUiText.RECEIPT_LAUNCH, "$distance", number(displacement)));
        }
        if (spec.effects().contains(AbilityEffect.SPEED)) {
            if (missingHealthScaling)
                outcomes.add(lasting(ui(ClassUiText.RECEIPT_SPEED_AS_HP_FALLS, "$percent",
                        percent(FrenzyScalingPolicy.BASE_MAXIMUM_SPEED_ADJUSTMENT * levelScale)), levelDuration));
            else outcomes.add(lasting(ui(ClassUiText.RECEIPT_SPEED), levelDuration));
        }
        boolean slowFalling = spec.effects().contains(AbilityEffect.SLOW_FALLING);
        boolean jumpBoost = spec.effects().contains(AbilityEffect.JUMP_BOOST);
        if (slowFalling || jumpBoost)
            outcomes.add(lasting(ui(slowFalling && jumpBoost ? ClassUiText.RECEIPT_SLOW_FALLING_JUMP_BOOST
                    : slowFalling ? ClassUiText.RECEIPT_SLOW_FALLING : ClassUiText.RECEIPT_JUMP_BOOST), levelDuration));
        if (spec.effects().contains(AbilityEffect.NIGHT_VISION))
            outcomes.add(lasting(ui(ClassUiText.RECEIPT_NIGHT_VISION), Math.max(400, levelDuration)));
        if (spec.effects().contains(AbilityEffect.BURN)) {
            int burnDuration = Math.max(20, Math.min(200, levelDuration));
            outcomes.add(lasting(ui(ClassUiText.RECEIPT_BURN), burnDuration));
        }
        List<String> controls = new ArrayList<>(6);
        if (spec.effects().contains(AbilityEffect.ROOT)) controls.add(ui(ClassUiText.RECEIPT_ROOT));
        if (spec.effects().contains(AbilityEffect.FEAR)) controls.add(ui(ClassUiText.RECEIPT_FEAR));
        if (spec.effects().contains(AbilityEffect.INTERRUPT)) controls.add(ui(ClassUiText.RECEIPT_DISRUPT));
        if (spec.effects().contains(AbilityEffect.TAUNT)) controls.add(ui(ClassUiText.RECEIPT_TAUNT));
        if (spec.effects().contains(AbilityEffect.SLOW)) controls.add(ui(ClassUiText.RECEIPT_SLOWNESS));
        if (spec.effects().contains(AbilityEffect.GLOW)) controls.add(ui(ClassUiText.RECEIPT_REVEAL));
        if (spec.effects().contains(AbilityEffect.WEAKEN)) {
            double multiplier = ActiveAbilityLevelScaling.modifier(
                    tuning.weakenMultiplier(), effectiveLevel);
            String weakening = controls.isEmpty()
                    ? ui(ClassUiText.RECEIPT_WEAKEN_LEAD, "$percent", percent(1D - multiplier))
                    : ui(ClassUiText.RECEIPT_WEAKEN, "$percent", percent(1D - multiplier));
            controls.add(weakening);
        }
        if (!controls.isEmpty())
            outcomes.add(lasting(controls.stream()
                    .reduce((left, right) -> ui(ClassUiText.RECEIPT_CONTROL_JOIN, "$left", left, "$right", right))
                    .orElseThrow(), levelDuration));

        return outcomes.stream().limit(2)
                .reduce((left, right) -> ui(ClassUiText.RECEIPT_OUTCOME_JOIN, "$left", left, "$right", right))
                .orElseGet(() -> ui(ClassUiText.RECEIPT_ACTIVATE));
    }

    private static AbilityDefinition ability(ClassLineage lineage, AbilitySlot slot) {
        return switch (slot) {
            case MOBILITY -> lineage.mobility();
            case SIGNATURE -> lineage.signature();
            case UTILITY -> lineage.utility();
        };
    }

    private static String percent(double fraction) {
        return Math.round(fraction * 100D + 1.0E-9D) + "%";
    }

    /** {@code effect for 5s}; the effect alone when it has no duration. */
    private static String lasting(String effect, int ticks) {
        if (ticks <= 0) return effect;
        return ui(ClassUiText.RECEIPT_FOR, "$effect", effect, "$duration", seconds(ticks));
    }

    /** {@code effect over 5s}; the effect alone when it has no duration. */
    private static String spread(String effect, int ticks) {
        if (ticks <= 0) return effect;
        return ui(ClassUiText.RECEIPT_OVER, "$effect", effect, "$duration", seconds(ticks));
    }

    private static String seconds(int ticks) {
        return number(ticks / 20D) + ui(ClassUiText.RECEIPT_SECONDS);
    }

    private static String number(double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0E-9D)
            return Long.toString(Math.round(value));
        return String.format(Locale.ROOT, "%.2f", value)
                .replaceAll("0+$", "")
                .replaceAll("\\.$", "");
    }
}
