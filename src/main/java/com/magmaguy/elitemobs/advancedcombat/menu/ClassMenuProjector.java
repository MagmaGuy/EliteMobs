package com.magmaguy.elitemobs.advancedcombat.menu;

import com.magmaguy.elitemobs.advancedcombat.addon.CustomClassAbilities;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilityDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassCatalog;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassLineage;
import com.magmaguy.elitemobs.advancedcombat.classes.PassiveDefinition;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import com.magmaguy.elitemobs.advancedcombat.passives.PassiveCondition;
import com.magmaguy.elitemobs.advancedcombat.passives.PassiveMechanics;
import com.magmaguy.elitemobs.advancedcombat.passives.PassiveMechanicTrait;
import com.magmaguy.elitemobs.advancedcombat.passives.PassiveProfile;
import com.magmaguy.elitemobs.advancedcombat.passives.PassiveTrait;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.elitemobs.advancedcombat.progression.FormProgressSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.ProfileSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.ProgressionCapReason;
import com.magmaguy.elitemobs.advancedcombat.progression.UnlockBlocker;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.SkillXPCalculator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToIntFunction;

import static com.magmaguy.elitemobs.advancedcombat.presentation.ClassText.ui;

/** Converts authoritative class state into one UI-neutral tree snapshot. */
final class ClassMenuProjector {
    private ClassMenuProjector() {
    }

    static ClassMenuView project(
            ClassCatalog catalog,
            ProfileSnapshot profile,
            ToIntFunction<SkillType> skillLevels) {
        Objects.requireNonNull(catalog, "catalog");
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(skillLevels, "skillLevels");

        String activeFormId = profile.activeLineage() == null
                ? null : profile.activeLineage().activeFormId();
        String selectedFormId = profile.selectedFormId();
        Map<String, ClassMenuView.FormView> forms = new LinkedHashMap<>();
        for (ClassFormDefinition definition : catalog.forms()) {
            forms.put(definition.id(), projectForm(
                    catalog, profile, definition, skillLevels, selectedFormId, activeFormId));
        }

        boolean runLocked = profile.lockedRunSelection() != null;

        return new ClassMenuView(
                runLocked,
                catalog.roots().stream().map(root -> forms.get(root.id())).toList(),
                forms);
    }

    private static ClassMenuView.FormView projectForm(
            ClassCatalog catalog,
            ProfileSnapshot profile,
            ClassFormDefinition form,
            ToIntFunction<SkillType> skillLevels,
            String selectedFormId,
            String activeFormId) {
        FormProgressSnapshot progress = Objects.requireNonNull(
                profile.forms().get(form.id()), "Missing progression for " + form.id());
        ClassLineage lineage = catalog.lineageOf(form.id());
        List<ClassMenuView.FoundationRequirement> requirements = form.foundationSkills().asList().stream()
                .map(skill -> new ClassMenuView.FoundationRequirement(
                        ClassText.skillName(skill), skillLevels.applyAsInt(skill), form.requiredFoundationSkillLevel()))
                .toList();
        List<ClassMenuView.BlockerView> blockers = progress.unlockBlockers().stream()
                .map(blocker -> blockerView(catalog, blocker))
                .toList();
        int displayedEffectiveLevel = progress.unlocked()
                ? progress.effectiveLevel()
                : form.band().effectiveStart();
        Map<String, Integer> contributionLevels = lineage.passiveContributionLevels(displayedEffectiveLevel);
        List<ClassMenuView.PassiveView> passives = new ArrayList<>();
        for (ClassFormDefinition lineageForm : lineage.forms()) {
            PassiveDefinition passive = lineageForm.passive();
            int contributionLevel = contributionLevels.get(lineageForm.id());
            passives.add(new ClassMenuView.PassiveView(
                    ClassText.formName(lineageForm),
                    ClassText.passiveDescription(passive),
                    contributionLevel,
                    !progress.unlocked(),
                    passiveStats(lineageForm.id(), contributionLevel)));
        }

        return new ClassMenuView.FormView(
                form.id(),
                ClassText.formName(form),
                form.band(),
                progress.unlocked(),
                !progress.unlocked() && !profile.optionalLockedRunId().isPresent()
                        && progress.unlockBlockers().stream().allMatch(blocker ->
                        blocker.kind() == UnlockBlocker.Kind.CLASS_CHALLENGE && blocker.formId().equals(form.id())),
                com.magmaguy.elitemobs.advancedcombat.challenges.ClassChallengeInstance.fee(form),
                form.id().equals(selectedFormId),
                form.id().equals(activeFormId),
                ClassText.formName(lineage.root()),
                catalog.progressionPathOf(form.id()).stream().map(ClassText::formName).toList(),
                form.parentId(),
                catalog.childrenOf(form.id()).stream()
                        .map(child -> new ClassMenuView.FormLink(child.id()))
                        .toList(),
                progress.effectiveLevel(),
                progress.effectiveCap(),
                xpSummary(form, progress),
                requirements,
                blockers,
                lineage.resourceType(),
                ClassText.resourceName(lineage.resourceType()),
                ClassText.resourceDescription(lineage.resourceType()),
                ability(form, AbilitySlot.MOBILITY, lineage.mobility()),
                ability(form, AbilitySlot.SIGNATURE, form.signature()),
                ability(form, AbilitySlot.UTILITY, form.utility()),
                passives);
    }

    /** An addon ability bound over the slot is shown in place of the built-in one. */
    private static ClassMenuView.AbilityView ability(
            ClassFormDefinition form, AbilitySlot slot, AbilityDefinition definition) {
        CustomClassAbilities.Bound custom = CustomClassAbilities.get().bound(form.id(), slot);
        if (custom != null)
            return new ClassMenuView.AbilityView(
                    custom.registration().displayName(), custom.registration().description());
        return new ClassMenuView.AbilityView(
                ClassText.abilityName(definition), ClassText.abilityDescription(definition));
    }

    private static ClassMenuView.BlockerView blockerView(ClassCatalog catalog, UnlockBlocker blocker) {
        if (blocker.optionalReason().isPresent()) {
            return new ClassMenuView.BlockerView(
                    ClassText.formName(catalog.require(blocker.formId())),
                    0,
                    0,
                    null,
                    ClassText.blockerReason(blocker));
        }
        if (blocker.kind() == UnlockBlocker.Kind.FOUNDATION_SKILL) {
            return new ClassMenuView.BlockerView(
                    ClassText.skillName(blocker.skillType()),
                    blocker.requiredLevel(),
                    blocker.currentLevel(),
                    null);
        }
        ClassFormDefinition requiredForm = catalog.require(blocker.formId());
        return new ClassMenuView.BlockerView(
                ClassText.formName(requiredForm),
                requiredForm.band().toEffectiveLevel(blocker.requiredLevel()),
                blocker.currentLevel() == 0 ? 0 : requiredForm.band().toEffectiveLevel(blocker.currentLevel()),
                catalog.lineageOf(requiredForm.id()).resourceType());
    }

    static List<ClassMenuView.PassiveStat> passiveStats(
            String formId,
            int contributionLevel) {
        PassiveProfile.Contribution always = BuiltInClassContent.passiveRegistry()
                .require(formId)
                .atContributionLevel(contributionLevel);
        List<ConditionalContribution> conditional = new ArrayList<>();
        for (PassiveTrait trait : BuiltInClassContent.passiveRegistry().traits(formId)) {
            PassiveProfile.Contribution contribution = trait.profile()
                    .atContributionLevel(contributionLevel);
            if (trait.unconditional()) always = always.plus(contribution);
            else conditional.add(new ConditionalContribution(
                    conditionSuffix(trait), contribution));
        }
        PassiveMechanics alwaysMechanics = PassiveMechanics.NEUTRAL;
        List<ConditionalMechanics> conditionalMechanics = new ArrayList<>();
        for (PassiveMechanicTrait trait : BuiltInClassContent.passiveRegistry()
                .mechanicTraits(formId)) {
            PassiveMechanics contribution = trait.atContributionLevel(contributionLevel);
            if (trait.unconditional()) alwaysMechanics = alwaysMechanics.combine(contribution);
            else conditionalMechanics.add(new ConditionalMechanics(
                    conditionSuffix(trait.conditions()), contribution));
        }

        List<ClassMenuView.PassiveStat> stats = new ArrayList<>();
        addContribution(stats, always, null);
        addMechanics(stats, alwaysMechanics, null);
        for (ConditionalContribution contribution : conditional)
            addContribution(stats, contribution.contribution(), contribution.suffix());
        for (ConditionalMechanics contribution : conditionalMechanics)
            addMechanics(stats, contribution.mechanics(), contribution.suffix());
        return List.copyOf(stats);
    }

    private static void addContribution(
            List<ClassMenuView.PassiveStat> stats,
            PassiveProfile.Contribution contribution,
            String suffix) {
        addStat(stats, ClassUiText.STAT_DAMAGE, suffix, contribution.outgoingDamage());
        addStat(stats, ClassUiText.STAT_DAMAGE_TAKEN, suffix, contribution.incomingDamage());
        addStat(stats, ClassUiText.STAT_SPEED, suffix, contribution.movementSpeed());
        addStat(stats, ClassUiText.STAT_HEALING, suffix, contribution.healingDone());
        addStat(stats, ClassUiText.STAT_ABILITY_COST_REDUCTION, suffix, contribution.abilityCostReduction());
        addStat(stats, ClassUiText.STAT_HEALING_RECEIVED, suffix, contribution.healingReceived());
    }

    private static String conditionSuffix(PassiveTrait trait) {
        return conditionSuffix(trait.conditions());
    }

    /** The conditions joined into one phrase; empty for a stat that always applies. */
    private static String conditionSuffix(Set<PassiveCondition> conditions) {
        return conditions.stream()
                .map(ClassMenuProjector::conditionText)
                .sorted()
                .reduce(ClassText::and)
                .orElseThrow();
    }

    private static void addMechanics(
            List<ClassMenuView.PassiveStat> stats,
            PassiveMechanics mechanics,
            String suffix) {
        addMultiplierStat(stats, ClassUiText.STAT_BURST_HEALING, suffix, mechanics.burstHealingMultiplier());
        addMultiplierStat(stats, ClassUiText.STAT_PERIODIC_HEALING, suffix, mechanics.periodicHealingMultiplier());
        addMultiplierStat(stats, ClassUiText.STAT_HEALING_AGAINST_GROUPS, suffix,
                mechanics.groupedEnemyHealingMultiplier());
        addMultiplierStat(stats, ClassUiText.STAT_PERIODIC_DURATION, suffix, mechanics.periodicDurationMultiplier());
        addMultiplierStat(stats, ClassUiText.STAT_SHIELD_STRENGTH, suffix, mechanics.shieldStrengthMultiplier());
        addMultiplierStat(stats, ClassUiText.STAT_DAMAGE_TAKEN_THROUGH_LINKS, suffix,
                mechanics.redirectedDamageMultiplier());
        addMultiplierStat(stats, ClassUiText.STAT_CONTROL_DURATION, suffix, mechanics.controlDurationMultiplier());
        addMultiplierStat(stats, ClassUiText.STAT_CONTROL_POWER, suffix, mechanics.controlPotencyMultiplier());
        addStat(stats, ClassUiText.STAT_ABILITY_COST_REDUCTION, suffix, 1D - mechanics.abilityCostMultiplier());
        addStat(stats, ClassUiText.STAT_CONTROL_RESISTANCE, suffix, mechanics.controlResistanceFraction());
        addStat(stats, ClassUiText.STAT_PARTY_SPEED, suffix, mechanics.partyMovementSpeedAdjustment());
    }

    private static void addMultiplierStat(
            List<ClassMenuView.PassiveStat> stats,
            ClassUiText label,
            String condition,
            double multiplier) {
        addStat(stats, label, condition, multiplier - 1D);
    }

    private static String conditionText(PassiveCondition condition) {
        return ui(switch (condition) {
            case ALWAYS -> ClassUiText.CONDITION_ALWAYS;
            case HEALTH_BELOW_75 -> ClassUiText.CONDITION_HEALTH_BELOW_75;
            case HEALTH_BELOW_50 -> ClassUiText.CONDITION_HEALTH_BELOW_50;
            case HEALTH_BELOW_25 -> ClassUiText.CONDITION_HEALTH_BELOW_25;
            case MOVING -> ClassUiText.CONDITION_MOVING;
            case STANDING -> ClassUiText.CONDITION_STANDING;
            case DRAWING_RANGED_WEAPON -> ClassUiText.CONDITION_DRAWING_RANGED_WEAPON;
            case RECENTLY_HIT -> ClassUiText.CONDITION_RECENTLY_HIT;
            case NOT_RECENTLY_HIT -> ClassUiText.CONDITION_NOT_RECENTLY_HIT;
            case GROUPED -> ClassUiText.CONDITION_GROUPED;
            case SOLO -> ClassUiText.CONDITION_SOLO;
            case TARGET_WOUNDED -> ClassUiText.CONDITION_TARGET_WOUNDED;
            case TARGET_HEALTHY -> ClassUiText.CONDITION_TARGET_HEALTHY;
            case TARGET_BOSS -> ClassUiText.CONDITION_TARGET_BOSS;
            case TARGET_ORDINARY -> ClassUiText.CONDITION_TARGET_ORDINARY;
            case TARGET_CONTROLLED -> ClassUiText.CONDITION_TARGET_CONTROLLED;
            case TARGET_UNCONTROLLED -> ClassUiText.CONDITION_TARGET_UNCONTROLLED;
            case TARGET_ISOLATED -> ClassUiText.CONDITION_TARGET_ISOLATED;
            case TARGET_GROUPED -> ClassUiText.CONDITION_TARGET_GROUPED;
            case CLOSE_RANGE -> ClassUiText.CONDITION_CLOSE_RANGE;
            case LONG_RANGE -> ClassUiText.CONDITION_LONG_RANGE;
            case CRITICAL_HIT -> ClassUiText.CONDITION_CRITICAL_HIT;
            case RANGED_ATTACK -> ClassUiText.CONDITION_RANGED_ATTACK;
            case CLASS_ABILITY_DAMAGE -> ClassUiText.CONDITION_CLASS_ABILITY_DAMAGE;
            case AREA_CLASS_ABILITY_DAMAGE -> ClassUiText.CONDITION_AREA_CLASS_ABILITY_DAMAGE;
            case TRAP_CLASS_ABILITY_DAMAGE -> ClassUiText.CONDITION_TRAP_CLASS_ABILITY_DAMAGE;
            case BLAST_CLASS_ABILITY_DAMAGE -> ClassUiText.CONDITION_BLAST_CLASS_ABILITY_DAMAGE;
            case SPELL_DAMAGE -> ClassUiText.CONDITION_SPELL_DAMAGE;
            case RECENT_ELITE_KILL -> ClassUiText.CONDITION_RECENT_ELITE_KILL;
            case WARD_BROKEN -> ClassUiText.CONDITION_WARD_BROKEN;
        });
    }

    private record ConditionalContribution(
            String suffix,
            PassiveProfile.Contribution contribution) {
    }

    private record ConditionalMechanics(
            String suffix,
            PassiveMechanics mechanics) {
    }

    /** {@code condition} is the phrase from {@link #conditionSuffix}, or null for a stat that always applies. */
    private static void addStat(
            List<ClassMenuView.PassiveStat> stats,
            ClassUiText stat,
            String condition,
            double fraction) {
        if (Math.abs(fraction) <= 1.0E-9D) return;
        String label = condition == null
                ? ui(stat)
                : ui(ClassUiText.STAT_WITH_CONDITION, "$stat", ui(stat), "$condition", condition);
        boolean lowerIsBetter = stat == ClassUiText.STAT_DAMAGE_TAKEN || stat == ClassUiText.STAT_DAMAGE_TAKEN_THROUGH_LINKS;
        stats.add(new ClassMenuView.PassiveStat(label, fraction, lowerIsBetter));
    }

    private static String xpSummary(ClassFormDefinition form, FormProgressSnapshot progress) {
        if (!progress.unlocked()) return ui(ClassUiText.XP_UNAVAILABLE);
        if (progress.xp() >= progress.xpAtCap()) {
            if (progress.capReason() == ProgressionCapReason.BAND_COMPLETE) {
                return ui(ClassUiText.XP_CAPPED_BAND);
            }
            String skills = progress.limitingSkills().stream()
                    .map(ClassText::skillName).reduce(ClassText::and).orElse("");
            return ui(ClassUiText.XP_CAPPED_SKILLS, "$needed", skills);
        }
        long curveBaseline = SkillXPCalculator.totalXPForLevel(form.band().effectiveStart());
        long currentLevelStart = SkillXPCalculator.totalXPForLevel(progress.effectiveLevel()) - curveBaseline;
        long nextLevelXp = SkillXPCalculator.xpToNextLevel(progress.effectiveLevel());
        return ui(ClassUiText.XP_PROGRESS, "$xp", Math.max(0, progress.xp() - currentLevelStart), "$next", nextLevelXp);
    }
}
