package com.magmaguy.elitemobs.advancedcombat.menu;

import com.magmaguy.elitemobs.advancedcombat.classes.ClassResourceType;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassPresentationTheme;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;

import static com.magmaguy.elitemobs.advancedcombat.presentation.ClassText.ui;

/** Shared color and status language for both class-menu renderers. */
final class ClassMenuStyle {
    static final String ELITE = ClassPresentationTheme.ELITE;
    static final String GOLD = ClassPresentationTheme.GOLD;
    static final String ORANGE = ClassPresentationTheme.ORANGE;
    static final String BLUE = ClassPresentationTheme.BLUE;
    static final String TEAL = ClassPresentationTheme.TEAL;
    static final String GREEN = ClassPresentationTheme.GREEN;
    static final String RED = ClassPresentationTheme.RED;
    static final String PURPLE = ClassPresentationTheme.PURPLE;

    private ClassMenuStyle() {
    }

    static String title(String text) {
        return gradient(ELITE, text);
    }

    static String themed(ClassMenuView.FormView form, String text) {
        return gradient(theme(form.resourceType()), text);
    }

    static String themedResource(ClassResourceType resource, String text) {
        return gradient(theme(resource), text);
    }

    static String formButtonLabel(ClassMenuView.FormView form) {
        if (!form.unlocked()) {
            return gradient(RED, form.displayName()) + " &8• " + gradient(RED, ui(ClassUiText.LOCKED));
        }

        String status;
        if (form.active()) status = gradient(GOLD, ui(ClassUiText.ACTIVE));
        else status = gradient(TEAL, ui(ClassUiText.LEVEL_SHORT, "$level", form.effectiveLevel()));
        return themed(form, form.displayName()) + " &8• " + status;
    }

    static String formTooltip(ClassMenuView.FormView form) {
        if (!form.unlocked()) return lockTooltip(form);
        ClassMenuView.PassiveView ownPassive = form.passives().get(form.passives().size() - 1);
        return "&7" + ownPassive.description();
    }

    static String lockTooltip(ClassMenuView.FormView form) {
        StringBuilder tooltip = new StringBuilder(gradient(RED, ui(ClassUiText.LOCKED)));
        for (ClassMenuView.BlockerView blocker : form.blockers()) {
            tooltip.append('\n').append(blockerText(blocker));
        }
        tooltip.append('\n').append(trialInstructions(form));
        return tooltip.toString();
    }

    static String trialInstructions(ClassMenuView.FormView form) {
        String fee = com.magmaguy.elitemobs.economy.EconomyHandler.formatCurrency(form.challengeFee());
        return ui(ClassUiText.TRIAL_VISIT, "$trainer", form.trainerName()) + "\n"
                + ui(ClassUiText.TRIAL_REQUIREMENTS) + "\n"
                + ui(ClassUiText.TRIAL_COST, "$fee", fee) + "\n"
                + ui(ClassUiText.TRIAL_DEFEAT, "$class", form.displayName());
    }

    static String blockerText(ClassMenuView.BlockerView blocker) {
        if (blocker.contentRequirement()) return "&c" + blocker.reason();
        String name = blocker.classRequirement()
                ? themedResource(blocker.classResource(), blocker.displayName())
                : "&f" + blocker.displayName();
        if (blocker.classRequirement()) {
            return ui(ClassUiText.BLOCKER_CLASS_LEVEL, "$required", blocker.requiredLevel(),
                    "$class", name, "$current", blocker.currentLevel());
        }
        return ui(ClassUiText.BLOCKER_SKILL_LEVEL, "$required", blocker.requiredLevel(),
                "$skill", name, "$current", blocker.currentLevel());
    }

    static String state(ClassMenuView.FormView form) {
        if (!form.unlocked()) return gradient(RED, ui(ClassUiText.LOCKED));
        if (form.active()) return gradient(GOLD, ui(ClassUiText.ACTIVE));
        return gradient(TEAL, ui(ClassUiText.UNLOCKED));
    }

    static String section(String colors, String text) {
        return gradient(colors, text);
    }

    static String gradient(String colors, String text) {
        return ClassPresentationTheme.gradient(colors, text);
    }

    /** Keyed by the resource, never its name, so a translated name keeps its class colours. */
    static String theme(ClassResourceType resource) {
        return switch (resource) {
            case RESOLVE -> GOLD;
            case FURY -> ORANGE;
            case FOCUS -> GREEN;
            case GRACE -> BLUE;
            case MANA -> PURPLE;
            case STAMINA -> ELITE;
        };
    }
}
