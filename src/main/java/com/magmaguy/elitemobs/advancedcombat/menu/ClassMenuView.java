package com.magmaguy.elitemobs.advancedcombat.menu;

import com.magmaguy.elitemobs.advancedcombat.classes.ClassBand;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassResourceType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** UI-neutral projection shared by Java dialogs and inventory menus. */
record ClassMenuView(
        boolean runLocked,
        List<FormView> roots,
        Map<String, FormView> forms) {

    ClassMenuView {
        roots = List.copyOf(roots);
        forms = Map.copyOf(new LinkedHashMap<>(forms));
    }

    FormView requireForm(String formId) {
        FormView form = forms.get(formId);
        if (form == null) throw new IllegalArgumentException("Unknown projected form: " + formId);
        return form;
    }

    record FormView(
            String id,
            String displayName,
            ClassBand band,
            boolean unlocked,
            boolean challengeEligible,
            double challengeFee,
            boolean selected,
            boolean active,
            String trainerName,
            List<String> lineage,
            String parentId,
            List<FormLink> children,
            int effectiveLevel,
            int effectiveCap,
            String xpSummary,
            List<FoundationRequirement> requirements,
            List<BlockerView> blockers,
            ClassResourceType resourceType,
            String resourceName,
            String resourceDescription,
            AbilityView mobility,
            AbilityView signature,
            AbilityView utility,
            List<PassiveView> passives) {

        FormView {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(displayName, "displayName");
            Objects.requireNonNull(band, "band");
            Objects.requireNonNull(trainerName, "trainerName");
            lineage = List.copyOf(lineage);
            children = List.copyOf(children);
            Objects.requireNonNull(xpSummary, "xpSummary");
            requirements = List.copyOf(requirements);
            blockers = List.copyOf(blockers);
            Objects.requireNonNull(resourceType, "resourceType");
            Objects.requireNonNull(resourceName, "resourceName");
            Objects.requireNonNull(resourceDescription, "resourceDescription");
            Objects.requireNonNull(mobility, "mobility");
            Objects.requireNonNull(signature, "signature");
            Objects.requireNonNull(utility, "utility");
            passives = List.copyOf(passives);
        }
    }

    record FormLink(String id) {
    }

    record FoundationRequirement(String displayName, int currentLevel, int requiredLevel) {
        boolean met() {
            return currentLevel >= requiredLevel;
        }
    }

    /** {@code classResource} is the required class's resource, which colours its name; null for a skill or content. */
    record BlockerView(
            String displayName,
            int requiredLevel,
            int currentLevel,
            ClassResourceType classResource,
            String reason) {
        BlockerView(
                String displayName,
                int requiredLevel,
                int currentLevel,
                ClassResourceType classResource) {
            this(displayName, requiredLevel, currentLevel, classResource, null);
        }

        BlockerView {
            Objects.requireNonNull(displayName, "displayName");
            if (requiredLevel < 0 || currentLevel < 0)
                throw new IllegalArgumentException("Blocker levels must be non-negative");
        }

        boolean classRequirement() {
            return classResource != null;
        }

        boolean contentRequirement() {
            return reason != null;
        }
    }

    record AbilityView(String displayName, String description) {
    }

    record PassiveView(
            String sourceFormName,
            String description,
            int contributionLevel,
            boolean preview,
            List<PassiveStat> stats) {
        PassiveView {
            Objects.requireNonNull(sourceFormName, "sourceFormName");
            Objects.requireNonNull(description, "description");
            if (contributionLevel < 1)
                throw new IllegalArgumentException("Passive contribution level must be positive");
            stats = List.copyOf(stats);
        }
    }

    /** {@code lowerIsBetter} marks a stat, such as damage taken, that helps the player when it goes down. */
    record PassiveStat(String label, double fraction, boolean lowerIsBetter) {
        PassiveStat {
            Objects.requireNonNull(label, "label");
            if (!Double.isFinite(fraction))
                throw new IllegalArgumentException("Passive stat must be finite");
        }
    }
}
