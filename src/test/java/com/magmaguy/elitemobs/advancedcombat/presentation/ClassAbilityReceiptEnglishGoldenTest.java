package com.magmaguy.elitemobs.advancedcombat.presentation;

import com.magmaguy.elitemobs.advancedcombat.abilities.FixedAbilityRegistry;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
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
import java.util.List;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Every built-in ability's action-bar receipt in English at a spread of levels, compared with the output recorded
 * before the receipt became translatable. Any difference means English servers would see the receipt change.
 */
class ClassAbilityReceiptEnglishGoldenTest {
    static final String GOLDEN = "/advancedcombat/ability-receipt-english.golden.gz";
    private static final int[] LEVELS = {1, 5, 10, 11, 20, 25, 30, 40, 50, 60, 75, 90, 100, 120};

    @Test
    void englishReceiptsAreUnchanged() throws IOException {
        String actual = render();
        Path written = Path.of("build", "ability-receipt-english.actual");
        Files.createDirectories(written.getParent());
        Files.writeString(written, actual, StandardCharsets.UTF_8);
        try (InputStream golden = ClassAbilityReceiptEnglishGoldenTest.class.getResourceAsStream(GOLDEN)) {
            assertNotNull(golden, "Missing " + GOLDEN + "; the rendered receipts are in " + written.toAbsolutePath());
            String expected = new String(new GZIPInputStream(golden).readAllBytes(), StandardCharsets.UTF_8);
            List<String> expectedLines = expected.lines().toList();
            List<String> actualLines = actual.lines().toList();
            for (int i = 0; i < Math.min(expectedLines.size(), actualLines.size()); i++)
                assertEquals(expectedLines.get(i), actualLines.get(i), "Line " + (i + 1) + " of " + written.toAbsolutePath());
            assertEquals(expectedLines.size(), actualLines.size(), "Line count");
        }
    }

    /** One line per form, slot and level, sorted by form id so the catalog's order does not matter. */
    static String render() {
        ClassCatalog catalog = BuiltInClassContent.catalog();
        FixedAbilityRegistry registry = BuiltInClassContent.abilityRegistry();
        TreeMap<String, ClassFormDefinition> forms = new TreeMap<>();
        catalog.forms().forEach(form -> forms.put(form.id(), form));
        StringBuilder out = new StringBuilder();
        for (ClassFormDefinition form : forms.values()) {
            ClassLineage lineage = catalog.lineageOf(form.id());
            for (AbilitySlot slot : AbilitySlot.values()) {
                String abilityId = switch (slot) {
                    case MOBILITY -> lineage.mobility().id();
                    case SIGNATURE -> lineage.signature().id();
                    case UTILITY -> lineage.utility().id();
                };
                var spec = registry.require(abilityId);
                for (int level : LEVELS) {
                    out.append(form.id()).append(' ').append(slot).append(' ').append(level).append(" summary ")
                            .append(ClassAbilityActivationFeedback.summary(spec, level)).append('\n');
                    out.append(form.id()).append(' ').append(slot).append(' ').append(level).append(" message ")
                            .append(ClassAbilityActivationFeedback.message(lineage, slot, spec, level, 12.5D)).append('\n');
                }
            }
            out.append(form.id()).append(" custom ")
                    .append(ClassAbilityActivationFeedback.customMessage(lineage, "Addon Blast", 3D)).append('\n');
        }
        return out.toString();
    }
}
