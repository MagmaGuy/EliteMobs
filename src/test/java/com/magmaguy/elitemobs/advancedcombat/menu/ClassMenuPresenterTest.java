package com.magmaguy.elitemobs.advancedcombat.menu;

import com.magmaguy.elitemobs.advancedcombat.classes.AbilityDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassCatalog;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassLineage;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassSkillTutorial;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassMenuPresenterTest {
    private static final Pattern MINI_MESSAGE_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern LEGACY_HEX = Pattern.compile(
            "(?i)(?:[&§]x(?:[&§][0-9a-f]){6}|[&§]#[0-9a-f]{6})");
    private static final Pattern LEGACY_FORMAT = Pattern.compile("(?i)[&§][0-9a-fk-or]");

    @Test
    void detailPagesHaveOneAllClassesActionAndControlsExistOnlyOnTheOverview() {
        ClassMenuView view = catalogView(true);
        ClassMenuPresentation overview = ClassMenuPresenter.overview(view);

        assertEquals(1, countActions(overview, ClassMenuAction.OpenControls.class));
        assertEquals(1, countLabelsContaining(overview, "Ability Controls"));
        for (ClassMenuView.FormView form : view.forms().values()) {
            ClassMenuPresentation page = ClassMenuPresenter.form(view, form, true);
            assertEquals(0, countActions(page, ClassMenuAction.OpenControls.class));
            assertEquals(1, countActions(page, ClassMenuAction.OpenOverview.class));
            assertEquals(1, countLabelsContaining(page, "All Classes"));
        }
    }

    @Test
    void controlsUseCurrentChordsAndNameTheActiveAbilities() {
        ClassMenuPresentation controls = ClassMenuPresenter.controls(
                withActiveForm(catalogView(true), "berserker"), true);
        String copy = visibleText(String.join("\n", playerFacingCopy(controls)));

        assertTrue(copy.contains("F, F • Crater Leap"));
        assertTrue(copy.contains("F + LMB • Rampage"));
        assertTrue(copy.contains("F + RMB • War Cry"));
        assertFalse(copy.contains("Sneak"), copy);
        assertFalse(copy.contains("Double F"));
        assertFalse(copy.contains("F then right-click"));
        assertFalse(copy.contains("Shift+F"));
        assertFalse(copy.contains("Selected"));
        assertFalse(copy.contains("next run"));
        assertFalse(copy.contains("Hotbar Layer"));
        assertFalse(copy.contains("F then 1"));
    }

    @Test
    void bedrockControlsUseTheSneakWindowInputsAndNameTheActiveAbilities() {
        ClassMenuPresentation controls = ClassMenuPresenter.controls(
                withActiveForm(catalogView(true), "berserker"), false);
        String copy = visibleText(String.join("\n", playerFacingCopy(controls)));

        assertTrue(copy.contains("Sneak, then Jump • Crater Leap"), copy);
        assertTrue(copy.contains("Sneak, then Attack • Rampage"), copy);
        assertTrue(copy.contains("Sneak, then Use • War Cry"), copy);
        assertFalse(copy.contains("F, F"), copy);
        assertFalse(copy.contains("LMB"), copy);
        assertFalse(copy.contains("RMB"), copy);
    }

    @Test
    void classSelectLineTellsJavaPlayersTheFChords() {
        assertEquals("How to play: F,F: Mobility | F+LMB: Signature | F+RMB: Utility.",
                visibleText(ClassMenuCoordinator.howToPlay(true)));
    }

    @Test
    void classSelectLineTellsBedrockPlayersTheSneakWindowControls() {
        String line = visibleText(ClassMenuCoordinator.howToPlay(false));

        assertEquals("How to play: Sneak, then Jump: Mobility | Attack: Signature | Use: Utility.", line);
        // The same sentence as the HUD reminder, the lobby hint and the toggle feedback.
        assertEquals("How to play: " + visibleText(ClassSkillTutorial.bedrockControls()) + ".", line);
    }

    @Test
    void everyLockedClassButtonIsRedAndExplainsItsBlockers() {
        ClassMenuView view = catalogView(false);
        int lockedActions = 0;

        for (ClassMenuPresentation page : pages(view)) {
            lockedActions += assertLockedActionsExplainBlockers(page, view);
        }
        assertTrue(lockedActions > 0, "The fixture must expose locked class actions");
    }

    @Test
    void passiveRowsShowCurrentLevelTypedMechanics() {
        List<ClassMenuView.PassiveStat> levelOne = ClassMenuProjector.passiveStats("aegis", 1);
        List<ClassMenuView.PassiveStat> levelThirty = ClassMenuProjector.passiveStats("aegis", 30);

        assertEquals(.1065D, stat(levelOne, "Shield strength"), 1.0E-9D);
        assertEquals(.15D, stat(levelThirty, "Shield strength"), 1.0E-9D);
        assertEquals(-.0852D, stat(levelOne, "Damage taken through links"), 1.0E-9D);
        assertEquals(-.12D, stat(levelThirty, "Damage taken through links"), 1.0E-9D);
    }

    @Test
    void conditionalTypedMechanicsExplainTheirRuntimeCondition() {
        List<ClassMenuView.PassiveStat> stats = ClassMenuProjector.passiveStats("strategist", 1);

        assertEquals(.0213D, stat(stats, "Ability cost reduction near allies"), 1.0E-9D);
        assertEquals(-.0213D, stat(stats, "Ability cost reduction while alone"), 1.0E-9D);
    }

    private static double stat(List<ClassMenuView.PassiveStat> stats, String label) {
        return stats.stream()
                .filter(stat -> stat.label().equals(label))
                .mapToDouble(ClassMenuView.PassiveStat::fraction)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing passive stat " + label));
    }

    private static List<ClassMenuPresentation> pages(ClassMenuView view) {
        List<ClassMenuPresentation> pages = new ArrayList<>();
        pages.add(ClassMenuPresenter.overview(view));
        pages.add(ClassMenuPresenter.controls(view, true));
        pages.add(ClassMenuPresenter.controls(view, false));
        for (ClassMenuView.FormView form : view.forms().values()) {
            pages.add(ClassMenuPresenter.form(view, form, true));
        }
        return pages;
    }

    private static List<String> playerFacingCopy(ClassMenuPresentation page) {
        List<String> copy = new ArrayList<>();
        copy.add(page.title());
        copy.addAll(page.bodyLines());
        for (ClassMenuPresentation.ActionView action : page.actions()) {
            copy.add(action.label());
            copy.addAll(action.tooltip().lines().toList());
        }
        copy.removeIf(String::isBlank);
        return copy;
    }

    private static String visibleText(String text) {
        String visible = MINI_MESSAGE_TAG.matcher(text).replaceAll("");
        visible = LEGACY_HEX.matcher(visible).replaceAll("");
        return LEGACY_FORMAT.matcher(visible).replaceAll("");
    }

    private static long countLabelsContaining(ClassMenuPresentation page, String text) {
        return page.actions().stream()
                .map(ClassMenuPresentation.ActionView::label)
                .map(ClassMenuPresenterTest::visibleText)
                .filter(label -> label.contains(text))
                .count();
    }

    private static ClassMenuView catalogView(boolean unlocked) {
        return catalogView(unlocked, 1);
    }

    private static ClassMenuView catalogView(boolean unlocked, int rootLevel) {
        ClassCatalog catalog = BuiltInClassContent.catalog();
        Map<String, ClassMenuView.FormView> forms = new LinkedHashMap<>();
        for (ClassFormDefinition definition : catalog.forms()) {
            ClassLineage lineage = catalog.lineageOf(definition.id());
            int effectiveLevel = unlocked
                    ? (definition.parentId() == null ? rootLevel : definition.band().effectiveStart())
                    : 0;
            int effectiveCap = unlocked
                    ? (definition.band().isTerminal() ? 100 : definition.band().effectiveEnd())
                    : 0;
            List<ClassMenuView.FoundationRequirement> requirements = definition.foundationSkills().asList().stream()
                    .map(skill -> new ClassMenuView.FoundationRequirement(
                            skill.getDisplayName(),
                            unlocked ? definition.requiredFoundationSkillLevel() : 0,
                            definition.requiredFoundationSkillLevel()))
                    .toList();
            List<ClassMenuView.BlockerView> blockers = unlocked
                    ? List.of()
                    : blockers(catalog, definition);
            int displayedEffectiveLevel = unlocked
                    ? effectiveLevel
                    : definition.band().effectiveStart();
            Map<String, Integer> passiveLevels = lineage.passiveContributionLevels(displayedEffectiveLevel);
            forms.put(definition.id(), new ClassMenuView.FormView(
                    definition.id(),
                    definition.displayName(),
                    definition.band(),
                    unlocked,
                    false,
                    0D,
                    false,
                    false,
                    lineage.root().displayName(),
                    catalog.progressionPathOf(definition.id()).stream().map(ClassFormDefinition::displayName).toList(),
                    definition.parentId(),
                    catalog.childrenOf(definition.id()).stream()
                            .map(child -> new ClassMenuView.FormLink(child.id()))
                            .toList(),
                    effectiveLevel,
                    effectiveCap,
                    unlocked ? "0/100 XP" : "Unavailable until this form is unlocked.",
                    requirements,
                    blockers,
                    lineage.resourceType(),
                    lineage.resourceType().displayName(),
                    lineage.resourceType().description(),
                    ability(lineage.mobility()),
                    ability(definition.signature()),
                    ability(definition.utility()),
                    lineage.forms().stream()
                            .map(lineageForm -> passiveView(
                                    lineageForm,
                                    passiveLevels.get(lineageForm.id()),
                                    !unlocked))
                            .toList()));
        }
        return new ClassMenuView(
                false,
                catalog.roots().stream().map(root -> forms.get(root.id())).toList(),
                forms);
    }

    private static ClassMenuView withActiveForm(ClassMenuView view, String formId) {
        Map<String, ClassMenuView.FormView> forms = new LinkedHashMap<>();
        for (ClassMenuView.FormView form : view.forms().values()) {
            forms.put(form.id(), new ClassMenuView.FormView(
                    form.id(),
                    form.displayName(),
                    form.band(),
                    form.unlocked(),
                    form.challengeEligible(),
                    form.challengeFee(),
                    form.id().equals(formId),
                    form.id().equals(formId),
                    form.trainerName(),
                    form.lineage(),
                    form.parentId(),
                    form.children(),
                    form.effectiveLevel(),
                    form.effectiveCap(),
                    form.xpSummary(),
                    form.requirements(),
                    form.blockers(),
                    form.resourceType(),
                    form.resourceName(),
                    form.resourceDescription(),
                    form.mobility(),
                    form.signature(),
                    form.utility(),
                    form.passives()));
        }
        return new ClassMenuView(
                view.runLocked(),
                view.roots().stream().map(root -> forms.get(root.id())).toList(),
                forms);
    }

    private static List<ClassMenuView.BlockerView> blockers(
            ClassCatalog catalog,
            ClassFormDefinition definition) {
        List<ClassMenuView.BlockerView> blockers = new ArrayList<>();
        if (definition.parentId() != null) {
            ClassFormDefinition parent = catalog.require(definition.parentId());
            blockers.add(new ClassMenuView.BlockerView(
                    parent.displayName(),
                    30,
                    0,
                    catalog.lineageOf(parent.id()).resourceType()));
        }
        definition.foundationSkills().asList().forEach(skill -> blockers.add(new ClassMenuView.BlockerView(
                skill.getDisplayName(),
                definition.requiredFoundationSkillLevel(),
                0,
                null)));
        return blockers;
    }

    private static ClassMenuView.PassiveView passiveView(
            ClassFormDefinition form,
            int contributionLevel,
            boolean preview) {
        return new ClassMenuView.PassiveView(
                form.displayName(),
                form.passive().description(),
                contributionLevel,
                preview,
                ClassMenuProjector.passiveStats(form.id(), contributionLevel));
    }

    private static ClassMenuView.AbilityView ability(AbilityDefinition definition) {
        return new ClassMenuView.AbilityView(definition.displayName(), definition.description());
    }

    private static long countActions(
            ClassMenuPresentation page,
            Class<? extends ClassMenuAction> actionType) {
        return page.actions().stream().filter(action -> actionType.isInstance(action.action())).count();
    }

    private static int assertLockedActionsExplainBlockers(
            ClassMenuPresentation page,
            ClassMenuView view) {
        int lockedActions = 0;
        for (ClassMenuPresentation.ActionView action : page.actions()) {
            if (action.kind() != ClassMenuPresentation.ActionKind.FORM) continue;
            if (!(action.action() instanceof ClassMenuAction.OpenForm openForm)) continue;
            ClassMenuView.FormView form = view.requireForm(openForm.formId());
            if (form.unlocked()) continue;
            lockedActions++;
            assertTrue(action.label().contains(ClassMenuStyle.RED));
            for (ClassMenuView.BlockerView blocker : form.blockers()) {
                String expected = visibleText(ClassMenuStyle.blockerText(blocker));
                assertTrue(visibleText(action.tooltip()).contains(expected));
            }
        }
        return lockedActions;
    }

}
