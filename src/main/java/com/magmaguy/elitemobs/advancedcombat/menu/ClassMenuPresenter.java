package com.magmaguy.elitemobs.advancedcombat.menu;


import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassSkillTutorial;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import static com.magmaguy.elitemobs.advancedcombat.presentation.ClassText.ui;

/** Owns concise copy and navigation so both presentation adapters stay in sync. */
final class ClassMenuPresenter {
    private static final int BODY_WIDTH = 420;
    private static final int BUTTON_WIDTH = 205;

    private ClassMenuPresenter() {
    }

    static ClassMenuPresentation overview(ClassMenuView view) {
        ClassMenuView.FormView activeForm = view.forms().values().stream()
                .filter(ClassMenuView.FormView::active)
                .findFirst()
                .orElse(null);
        String activeClass = activeForm == null
                ? ui(ClassUiText.NO_ACTIVE_CLASS)
                : ClassMenuStyle.themed(activeForm, activeForm.displayName());
        List<String> body = new ArrayList<>();
        body.add(ClassMenuStyle.section(ClassMenuStyle.GOLD, ui(ClassUiText.ACTIVE_CLASS_LABEL)) + " " + activeClass);
        for (ClassMenuView.FormView root : view.roots()) {
            if (root.band() == com.magmaguy.elitemobs.advancedcombat.classes.ClassBand.STARTER)
                body.add(ui(ClassUiText.START_AS, "$class", root.displayName(), "$level", root.band().effectiveEnd()));
        }

        List<ClassMenuPresentation.ActionView> actions = new ArrayList<>();
        for (ClassMenuView.FormView root : view.roots()) {
            actions.add(formAction(root, ClassMenuPresentation.ActionKind.FORM));
        }
        actions.add(new ClassMenuPresentation.ActionView(
                ClassMenuPresentation.ActionKind.CONTROLS,
                ClassMenuStyle.section(ClassMenuStyle.TEAL, ui(ClassUiText.ABILITY_CONTROLS)),
                ui(ClassUiText.CONTROLS_TOOLTIP),
                new ClassMenuAction.OpenControls()));
        if (activeForm != null) {
            actions.add(new ClassMenuPresentation.ActionView(
                    ClassMenuPresentation.ActionKind.DEACTIVATE,
                    ClassMenuStyle.section(ClassMenuStyle.RED, ui(ClassUiText.DEACTIVATE_CLASS)),
                    ui(ClassUiText.DEACTIVATE_TOOLTIP),
                    new ClassMenuAction.DeactivateClass()));
        }
        return new ClassMenuPresentation(
                ClassMenuStyle.title(ui(ClassUiText.CLASSES_TITLE)), body, 2, BUTTON_WIDTH, actions);
    }

    static ClassMenuPresentation form(ClassMenuView view, ClassMenuView.FormView form, boolean showAllClasses) {
        List<String> body = new ArrayList<>();
        if (form.lineage().size() > 1) {
            body.add(ui(ClassUiText.PATH_LABEL) + " &8• " + String.join(" &8> ", form.lineage().stream()
                    .map(name -> ClassMenuStyle.themed(form, name))
                    .toList()));
        }
        if (form.unlocked()) {
            body.add(ClassMenuStyle.state(form) + " &8• " + ui(ClassUiText.LEVEL_PROGRESS,
                    "$level", form.effectiveLevel(), "$cap", form.effectiveCap()));
            body.add(ui(ClassUiText.XP_LABEL) + " &8• &f" + form.xpSummary());
        } else {
            body.add(ClassMenuStyle.state(form));
        }
        body.add(skillsLine(form));
        if (!form.unlocked()) {
            for (ClassMenuView.BlockerView blocker : form.blockers())
                body.add(ClassMenuStyle.blockerText(blocker));
            body.addAll(List.of(ClassMenuStyle.trialInstructions(form).split("\n")));
        }
        body.add(ClassMenuStyle.themed(form, form.resourceName())
                + " &8• &7" + form.resourceDescription());
        body.add("");
        body.add(abilityLine(ClassMenuStyle.BLUE, ui(ClassUiText.MOBILITY), form.mobility()));
        body.add(abilityLine(ClassMenuStyle.ORANGE, ui(ClassUiText.SIGNATURE), form.signature()));
        body.add(abilityLine(ClassMenuStyle.GREEN, ui(ClassUiText.UTILITY), form.utility()));
        for (ClassMenuView.PassiveView passive : form.passives()) {
            body.addAll(ClassMenuBonusText.lines(form, passive));
        }
        if (view.runLocked() && !form.selected()) {
            body.add("");
            body.add(ui(ClassUiText.RUN_LOCKED));
        }

        List<ClassMenuPresentation.ActionView> actions = new ArrayList<>();
        if (form.parentId() != null && (showAllClasses || !form.band().isRoot())) {
            ClassMenuView.FormView parent = view.requireForm(form.parentId());
            actions.add(new ClassMenuPresentation.ActionView(
                    ClassMenuPresentation.ActionKind.PARENT,
                    "← " + ClassMenuStyle.themed(parent, parent.displayName()),
                    ui(ClassUiText.BACK_TOOLTIP),
                    new ClassMenuAction.OpenForm(parent.id(), showAllClasses)));
        }
        for (ClassMenuView.FormLink childLink : form.children()) {
            ClassMenuView.FormView child = view.requireForm(childLink.id());
            // Crossing into another kit shows its public preview, not this trainer's trial enrollment.
            actions.add(formAction(child, ClassMenuPresentation.ActionKind.FORM,
                    showAllClasses || child.band().isRoot()));
        }
        if (form.unlocked() && !form.selected() && !view.runLocked()) {
            actions.add(new ClassMenuPresentation.ActionView(
                    ClassMenuPresentation.ActionKind.SELECT,
                    ClassMenuStyle.section(ClassMenuStyle.GREEN, ui(ClassUiText.ACTIVATE, "$class", form.displayName())),
                    ui(ClassUiText.ACTIVATE_TOOLTIP),
                    new ClassMenuAction.SelectForm(form.id(), showAllClasses)));
        }
        if (!showAllClasses && form.challengeEligible() && !view.runLocked()) {
            String fee = com.magmaguy.elitemobs.economy.EconomyHandler.formatCurrency(form.challengeFee());
            actions.add(new ClassMenuPresentation.ActionView(
                    ClassMenuPresentation.ActionKind.SELECT,
                    ui(ClassUiText.CHALLENGE_LABEL, "$fee", fee),
                    ui(ClassUiText.CHALLENGE_TOOLTIP, "$level", form.band().skillUnlockLevel(),
                            "$fee", fee, "$class", form.displayName()),
                    new ClassMenuAction.Challenge(form.id(), form.challengeFee())));
        }
        if (showAllClasses) actions.add(new ClassMenuPresentation.ActionView(
                ClassMenuPresentation.ActionKind.OVERVIEW,
                "← " + ClassMenuStyle.section(ClassMenuStyle.GOLD, ui(ClassUiText.ALL_CLASSES)),
                ui(ClassUiText.ALL_CLASSES_TOOLTIP),
                new ClassMenuAction.OpenOverview()));

        return new ClassMenuPresentation(
                ClassMenuStyle.themed(form, form.displayName()), body, 2, BUTTON_WIDTH, actions);
    }

    /** {@code javaKeys} is whether the viewer's client has the F-key layer; Bedrock clients do not. */
    static ClassMenuPresentation controls(ClassMenuView view, boolean javaKeys) {
        ClassMenuView.FormView active = view.forms().values().stream()
                .filter(ClassMenuView.FormView::active)
                .findFirst()
                .orElse(null);
        String mobility = active == null ? ui(ClassUiText.MOBILITY) : active.mobility().displayName();
        String signature = active == null ? ui(ClassUiText.SIGNATURE) : active.signature().displayName();
        String utility = active == null ? ui(ClassUiText.UTILITY) : active.utility().displayName();
        List<String> body = List.of(
                ClassMenuStyle.section(ClassMenuStyle.BLUE,
                        javaKeys ? ui(ClassUiText.JAVA_CHORD_MOBILITY) : ClassSkillTutorial.bedrockChord(AbilitySlot.MOBILITY))
                        + " &8• &f" + mobility,
                ClassMenuStyle.section(ClassMenuStyle.ORANGE,
                        javaKeys ? ui(ClassUiText.JAVA_CHORD_SIGNATURE) : ClassSkillTutorial.bedrockChord(AbilitySlot.SIGNATURE))
                        + " &8• &f" + signature,
                ClassMenuStyle.section(ClassMenuStyle.GREEN,
                        javaKeys ? ui(ClassUiText.JAVA_CHORD_UTILITY) : ClassSkillTutorial.bedrockChord(AbilitySlot.UTILITY))
                        + " &8• &f" + utility);

        List<ClassMenuPresentation.ActionView> actions = List.of(
                new ClassMenuPresentation.ActionView(
                        ClassMenuPresentation.ActionKind.OVERVIEW,
                        "← " + ClassMenuStyle.section(ClassMenuStyle.GOLD, ui(ClassUiText.ALL_CLASSES)),
                        ui(ClassUiText.ALL_CLASSES_TOOLTIP),
                        new ClassMenuAction.OpenOverview()));
        return new ClassMenuPresentation(
                ClassMenuStyle.title(ui(ClassUiText.ABILITY_CONTROLS)), body, 1, BODY_WIDTH, actions);
    }

    private static ClassMenuPresentation.ActionView formAction(
            ClassMenuView.FormView form,
            ClassMenuPresentation.ActionKind kind) {
        return formAction(form, kind, true);
    }

    private static ClassMenuPresentation.ActionView formAction(
            ClassMenuView.FormView form,
            ClassMenuPresentation.ActionKind kind,
            boolean showAllClasses) {
        return new ClassMenuPresentation.ActionView(
                kind,
                ClassMenuStyle.formButtonLabel(form),
                ClassMenuStyle.formTooltip(form),
                new ClassMenuAction.OpenForm(form.id(), showAllClasses));
    }


    private static String skillsLine(ClassMenuView.FormView form) {
        StringJoiner skills = new StringJoiner(" &8• ");
        for (ClassMenuView.FoundationRequirement requirement : form.requirements()) {
            skills.add((requirement.met() ? "&a" : "&c")
                    + requirement.displayName() + " "
                    + requirement.currentLevel() + "&8/&f" + requirement.requiredLevel());
        }
        return ClassMenuStyle.section(ClassMenuStyle.GOLD, ui(ClassUiText.SKILLS)) + " &8• " + skills;
    }

    private static String abilityLine(
            String colors,
            String slotName,
            ClassMenuView.AbilityView ability) {
        return ClassMenuStyle.section(colors, slotName + " " + ability.displayName())
                + " &8• &7" + ability.description();
    }

}
