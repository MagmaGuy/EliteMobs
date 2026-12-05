package com.magmaguy.elitemobs.commands;

import com.magmaguy.elitemobs.advancedcombat.AdvancedCombatModule;
import com.magmaguy.elitemobs.advancedcombat.addon.CustomClassAbilities;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilityDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.advancedcombat.classes.BuiltInClassCatalog;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassCatalog;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassLineage;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.elitemobs.advancedcombat.progression.FormProgressSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.ProfileSnapshot;
import com.magmaguy.elitemobs.advancedcombat.progression.ProgressionCapReason;
import com.magmaguy.elitemobs.advancedcombat.progression.SelectionResult;
import com.magmaguy.elitemobs.advancedcombat.progression.UnlockBlocker;
import com.magmaguy.elitemobs.skills.SkillXPCalculator;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.entity.Player;

import static com.magmaguy.elitemobs.advancedcombat.presentation.ClassText.ui;

final class AdvancedClassCommandSupport {

    private AdvancedClassCommandSupport() {
    }

    /** Name and description of a form slot: an addon ability bound over it, or the built-in one. */
    private static String abilityText(ClassFormDefinition form, AbilitySlot slot, AbilityDefinition builtIn) {
        CustomClassAbilities.Bound custom = CustomClassAbilities.get().bound(form.id(), slot);
        return custom != null
                ? custom.registration().displayName() + ": &f" + custom.registration().description()
                : ClassText.abilityName(builtIn) + ": &f" + ClassText.abilityDescription(builtIn);
    }

    static boolean requireModule(Player player) {
        if (AdvancedCombatModule.isInitialized()) return true;
        send(player, ui(ClassUiText.SYSTEM_DISABLED));
        return false;
    }

    static void showForm(Player player, String formId) {
        if (!requireModule(player)) return;
        ClassCatalog catalog = catalog();
        ClassFormDefinition form = catalog.find(formId).orElse(null);
        if (form == null) {
            send(player, ui(ClassUiText.COMMAND_UNKNOWN_FORM, "$id", formId));
            return;
        }
        ProfileSnapshot profile = AdvancedCombatModule.get().profile(player.getUniqueId()).orElse(null);
        if (profile == null) {
            send(player, ui(ClassUiText.PROFILE_LOADING_RETRY));
            return;
        }
        FormProgressSnapshot progress = profile.forms().get(form.id());
        ClassLineage lineage = catalog.lineageOf(form.id());
        send(player, "&6&l" + ClassText.formName(form) + " &8(&7" + form.id() + "&8)");
        send(player, ui(ClassUiText.COMMAND_BRANCH, "$path", String.join(" &8> &f",
                catalog.progressionPathOf(form.id()).stream().map(ClassText::formName).toList())));
        if (progress.unlocked())
            send(player, ui(ClassUiText.COMMAND_LEVEL, "$level", progress.effectiveLevel(),
                    "$local", progress.localLevel(), "$cap", progress.effectiveCap()));
        else send(player, ui(ClassUiText.COMMAND_LEVEL_UNAVAILABLE));
        send(player, ui(ClassUiText.COMMAND_REQUIRED_SKILLS,
                "$first", ClassText.skillName(form.foundationSkills().first()),
                "$second", ClassText.skillName(form.foundationSkills().second()),
                "$level", form.requiredFoundationSkillLevel()));
        send(player, ui(ClassUiText.COMMAND_RESOURCE,
                "$resource", ClassText.resourceName(lineage.resourceType()),
                "$description", ClassText.resourceDescription(lineage.resourceType())));
        if (progress.unlocked()) send(player, ui(ClassUiText.COMMAND_UNLOCKED));
        else for (UnlockBlocker blocker : progress.unlockBlockers()) send(player, formatBlocker(blocker));
        send(player, ui(ClassUiText.COMMAND_PASSIVE, "$description", ClassText.passiveDescription(form.passive())));
        send(player, ui(ClassUiText.COMMAND_MOBILITY, "$ability", abilityText(form, AbilitySlot.MOBILITY, lineage.mobility())));
        send(player, ui(ClassUiText.COMMAND_SIGNATURE, "$ability", abilityText(form, AbilitySlot.SIGNATURE, form.signature())));
        send(player, ui(ClassUiText.COMMAND_UTILITY, "$ability", abilityText(form, AbilitySlot.UTILITY, form.utility())));
        if (!catalog.childrenOf(form.id()).isEmpty()) {
            send(player, ui(ClassUiText.COMMAND_NEXT_SPECIALIZATIONS));
            for (ClassFormDefinition child : catalog.childrenOf(form.id())) {
                FormProgressSnapshot childProgress = profile.forms().get(child.id());
                String state = ui(childProgress != null && childProgress.unlocked()
                        ? ClassUiText.COMMAND_CHILD_UNLOCKED : ClassUiText.COMMAND_CHILD_LOCKED);
                send(player, "  &f" + ClassText.formName(child) + " &8(&7" + child.id() + "&8) - " + state);
            }
        }
        if (!progress.unlocked()) {
            send(player, ui(ClassUiText.COMMAND_XP_UNAVAILABLE));
        } else if (progress.xp() >= progress.xpAtCap()) {
            if (progress.capReason() == ProgressionCapReason.BAND_COMPLETE) {
                send(player, ui(ClassUiText.COMMAND_XP_CAPPED_BAND));
            } else {
                String limitingSkills = progress.limitingSkills().stream()
                        .map(ClassText::skillName).reduce(ClassText::and).orElse("");
                send(player, ui(ClassUiText.COMMAND_XP_CAPPED_SKILLS, "$needed", limitingSkills));
            }
        } else {
            long curveBaseline = SkillXPCalculator.totalXPForLevel(form.band().effectiveStart());
            long currentLevelStart = SkillXPCalculator.totalXPForLevel(progress.effectiveLevel()) - curveBaseline;
            long nextLevelXp = SkillXPCalculator.xpToNextLevel(progress.effectiveLevel());
            send(player, ui(ClassUiText.COMMAND_XP, "$xp", Math.max(0, progress.xp() - currentLevelStart),
                    "$next", nextLevelXp));
        }
    }

    static void reportSelection(Player player, String requestedId, SelectionResult result) {
        switch (result.status()) {
            case APPLIED -> {
                ClassFormDefinition form = catalog().require(requestedId);
                send(player, ui(ClassUiText.COMMAND_SELECTED, "$class", ClassText.formName(form)));
            }
            case UNCHANGED -> send(player, ui(ClassUiText.COMMAND_ALREADY_SELECTED));
            case NOT_READY -> send(player, ui(ClassUiText.PROFILE_LOADING));
            case UNKNOWN_FORM -> send(player, ui(ClassUiText.COMMAND_UNKNOWN_FORM, "$id", requestedId));
            case LOCKED_FORM -> {
                send(player, ui(ClassUiText.COMMAND_SELECTION_LOCKED));
                ProfileSnapshot snapshot = result.snapshot();
                if (snapshot != null && snapshot.forms().containsKey(requestedId)) {
                    for (UnlockBlocker blocker : snapshot.forms().get(requestedId).unlockBlockers())
                        send(player, formatBlocker(blocker));
                }
            }
        }
    }

    private static String formatBlocker(UnlockBlocker blocker) {
        if (blocker.optionalReason().isPresent())
            return "&c" + ClassText.blockerReason(blocker);
        if (blocker.kind() == UnlockBlocker.Kind.FOUNDATION_SKILL)
            return ui(ClassUiText.COMMAND_BLOCKER_SKILL, "$required", blocker.requiredLevel(),
                    "$skill", ClassText.skillName(blocker.skillType()), "$current", blocker.currentLevel());
        ClassFormDefinition parent = catalog().require(blocker.formId());
        return ui(ClassUiText.COMMAND_BLOCKER_PARENT, "$class", ClassText.formName(parent),
                "$required", parent.band().toEffectiveLevel(blocker.requiredLevel()),
                "$current", blocker.currentLevel() == 0 ? 0 : parent.band().toEffectiveLevel(blocker.currentLevel()));
    }

    static void send(Player player, String message) {
        player.sendMessage(ChatColorConverter.convert(message));
    }

    static ClassCatalog catalog() {
        return AdvancedCombatModule.isInitialized()
                ? AdvancedCombatModule.get().catalog()
                : BuiltInClassCatalog.catalog();
    }
}
