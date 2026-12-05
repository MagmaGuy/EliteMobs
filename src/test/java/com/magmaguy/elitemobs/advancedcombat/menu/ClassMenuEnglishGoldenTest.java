package com.magmaguy.elitemobs.advancedcombat.menu;

import com.magmaguy.elitemobs.advancedcombat.classes.AbilityDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassCatalog;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassLineage;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Every class-menu page the presenter renders in English, compared line for line with the output recorded before the
 * class text became translatable. Any difference means English servers would see the menu change.
 */
class ClassMenuEnglishGoldenTest {
    static final String GOLDEN = "/advancedcombat/class-menu-english.golden.gz";

    @Test
    void englishMenuIsUnchanged() throws IOException {
        String actual = render();
        Path written = Path.of("build", "class-menu-english.actual");
        Files.createDirectories(written.getParent());
        Files.writeString(written, actual, StandardCharsets.UTF_8);
        try (InputStream golden = ClassMenuEnglishGoldenTest.class.getResourceAsStream(GOLDEN)) {
            assertNotNull(golden, "Missing " + GOLDEN + "; the rendered menu is in " + written.toAbsolutePath());
            String expected = new String(new GZIPInputStream(golden).readAllBytes(), StandardCharsets.UTF_8);
            // The catalog's form order is not stable between runs, so pages are matched by name, lines in order.
            Map<String, List<String>> expectedPages = pages(expected);
            Map<String, List<String>> actualPages = pages(actual);
            assertEquals(expectedPages.keySet().stream().sorted().toList(),
                    actualPages.keySet().stream().sorted().toList(), "Rendered pages");
            for (Map.Entry<String, List<String>> page : expectedPages.entrySet())
                assertEquals(page.getValue(), actualPages.get(page.getKey()),
                        page.getKey() + " in " + written.toAbsolutePath());
        }
    }

    private static Map<String, List<String>> pages(String rendered) {
        Map<String, List<String>> pages = new LinkedHashMap<>();
        List<String> current = null;
        for (String line : rendered.lines().toList()) {
            if (line.startsWith("== ")) {
                current = new ArrayList<>();
                assertNull(pages.put(line, current), "Duplicate page " + line);
            } else {
                assertNotNull(current, "Line before the first page: " + line);
                current.add(line);
            }
        }
        return pages;
    }

    static String render() {
        StringBuilder out = new StringBuilder();
        ClassMenuView unlocked = catalogView(true, false, null, 0D);
        ClassMenuView locked = catalogView(false, false, null, 0D);
        ClassMenuView challenge = catalogView(false, false, null, 2500D);
        ClassMenuView active = catalogView(true, false, "berserker", 0D);
        ClassMenuView runLocked = catalogView(true, true, "paladin", 0D);
        page(out, "overview unlocked", ClassMenuPresenter.overview(unlocked));
        page(out, "overview locked", ClassMenuPresenter.overview(locked));
        page(out, "overview active berserker", ClassMenuPresenter.overview(active));
        page(out, "controls java none", ClassMenuPresenter.controls(unlocked, true));
        page(out, "controls bedrock none", ClassMenuPresenter.controls(unlocked, false));
        page(out, "controls java berserker", ClassMenuPresenter.controls(active, true));
        page(out, "controls bedrock berserker", ClassMenuPresenter.controls(active, false));
        for (ClassMenuView.FormView form : unlocked.forms().values()) {
            page(out, "unlocked all " + form.id(), ClassMenuPresenter.form(unlocked, form, true));
            page(out, "unlocked trainer " + form.id(), ClassMenuPresenter.form(unlocked, form, false));
        }
        for (ClassMenuView.FormView form : locked.forms().values())
            page(out, "locked all " + form.id(), ClassMenuPresenter.form(locked, form, true));
        for (ClassMenuView.FormView form : challenge.forms().values())
            page(out, "challenge trainer " + form.id(), ClassMenuPresenter.form(challenge, form, false));
        for (ClassMenuView.FormView form : runLocked.forms().values())
            page(out, "run locked " + form.id(), ClassMenuPresenter.form(runLocked, form, true));
        return out.toString();
    }

    private static void page(StringBuilder out, String name, ClassMenuPresentation page) {
        out.append("== ").append(name).append('\n');
        out.append("title ").append(page.title()).append('\n');
        for (String line : page.bodyLines()) out.append("body ").append(line).append('\n');
        for (ClassMenuPresentation.ActionView action : page.actions()) {
            out.append("action ").append(action.kind()).append(' ').append(action.label()).append('\n');
            for (String line : action.tooltip().split("\n", -1)) out.append("  tip ").append(line).append('\n');
        }
    }

    static ClassMenuView catalogView(boolean unlocked, boolean runLocked, String activeFormId, double fee) {
        ClassCatalog catalog = BuiltInClassContent.catalog();
        Map<String, ClassMenuView.FormView> forms = new LinkedHashMap<>();
        for (ClassFormDefinition definition : catalog.forms()) {
            ClassLineage lineage = catalog.lineageOf(definition.id());
            int effectiveLevel = unlocked
                    ? (definition.parentId() == null ? 7 : definition.band().effectiveStart() + 3)
                    : 0;
            int effectiveCap = unlocked
                    ? (definition.band().isTerminal() ? 100 : definition.band().effectiveEnd())
                    : 0;
            List<ClassMenuView.FoundationRequirement> requirements = definition.foundationSkills().asList().stream()
                    .map(skill -> new ClassMenuView.FoundationRequirement(
                            skill.getDisplayName(),
                            unlocked ? definition.requiredFoundationSkillLevel() : 3,
                            definition.requiredFoundationSkillLevel()))
                    .toList();
            List<ClassMenuView.BlockerView> blockers = unlocked ? List.of() : blockers(catalog, definition);
            int displayedEffectiveLevel = unlocked ? effectiveLevel : definition.band().effectiveStart();
            Map<String, Integer> passiveLevels = lineage.passiveContributionLevels(displayedEffectiveLevel);
            boolean active = definition.id().equals(activeFormId);
            forms.put(definition.id(), new ClassMenuView.FormView(
                    definition.id(),
                    definition.displayName(),
                    definition.band(),
                    unlocked,
                    !unlocked && fee > 0D,
                    fee,
                    active,
                    active,
                    lineage.root().displayName(),
                    catalog.progressionPathOf(definition.id()).stream().map(ClassFormDefinition::displayName).toList(),
                    definition.parentId(),
                    catalog.childrenOf(definition.id()).stream()
                            .map(child -> new ClassMenuView.FormLink(child.id()))
                            .toList(),
                    effectiveLevel,
                    effectiveCap,
                    unlocked ? "12/100 XP" : "Unavailable until this form is unlocked.",
                    requirements,
                    blockers,
                    lineage.resourceType(),
                    lineage.resourceType().displayName(),
                    lineage.resourceType().description(),
                    ability(lineage.mobility()),
                    ability(definition.signature()),
                    ability(definition.utility()),
                    lineage.forms().stream()
                            .map(lineageForm -> new ClassMenuView.PassiveView(
                                    lineageForm.displayName(),
                                    lineageForm.passive().description(),
                                    passiveLevels.get(lineageForm.id()),
                                    !unlocked,
                                    ClassMenuProjector.passiveStats(lineageForm.id(), passiveLevels.get(lineageForm.id()))))
                            .toList()));
        }
        return new ClassMenuView(runLocked, catalog.roots().stream().map(root -> forms.get(root.id())).toList(), forms);
    }

    private static List<ClassMenuView.BlockerView> blockers(ClassCatalog catalog, ClassFormDefinition definition) {
        List<ClassMenuView.BlockerView> blockers = new ArrayList<>();
        if (definition.parentId() != null) {
            ClassFormDefinition parent = catalog.require(definition.parentId());
            blockers.add(new ClassMenuView.BlockerView(parent.displayName(), 30, 4,
                    catalog.lineageOf(parent.id()).resourceType()));
        }
        definition.foundationSkills().asList().forEach(skill -> blockers.add(new ClassMenuView.BlockerView(
                skill.getDisplayName(), definition.requiredFoundationSkillLevel(), 3, null)));
        if (definition.parentId() == null)
            blockers.add(new ClassMenuView.BlockerView(definition.displayName(), 0, 0, null,
                    "Defeat this class's instructor in a solo trial."));
        return blockers;
    }

    private static ClassMenuView.AbilityView ability(AbilityDefinition definition) {
        return new ClassMenuView.AbilityView(definition.displayName(), definition.description());
    }
}
