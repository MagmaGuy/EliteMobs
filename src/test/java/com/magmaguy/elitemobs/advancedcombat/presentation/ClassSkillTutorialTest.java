package com.magmaguy.elitemobs.advancedcombat.presentation;

import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.advancedcombat.progression.SkillTutorialProgress;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassSkillTutorialTest {
    private static final Pattern LEGACY_FORMAT = Pattern.compile("(?i)&[0-9a-fk-or]");
    private static final SkillTutorialProgress NOTHING_CAST = new SkillTutorialProgress(0);
    private static final String CAST_NOTE =
            "A successful cast checks off a skill. Targeted skills may need a suitable target.";

    @Test
    void javaPromptTeachesTheSwapHandsKey() {
        assertEquals(List.of(
                        "Try all three class skills! Press and release your swap-hands key (default F),"
                                + " then quickly use the second input.",
                        "F, then F — Mobility",
                        "F, then left-click — Signature",
                        "F, then right-click — Utility",
                        CAST_NOTE),
                visible(ClassSkillTutorial.promptLines(true, false, NOTHING_CAST)));
    }

    @Test
    void bedrockPromptTeachesTheSneakWindow() {
        List<String> lines = visible(ClassSkillTutorial.promptLines(false, false, NOTHING_CAST));

        assertEquals(List.of(
                        "Try all three class skills! Start sneaking, then quickly use the second input.",
                        "Sneak, then Jump — Mobility",
                        "Sneak, then Attack — Signature",
                        "Sneak, then Use — Utility",
                        CAST_NOTE),
                lines);
        for (String line : lines) {
            assertFalse(line.contains("swap-hands"), line);
            assertFalse(line.contains("F, then"), line);
            assertFalse(line.contains("click"), line);
        }
    }

    @Test
    void lobbyPracticeNoteFollowsTheOpeningLineOnBothClients() {
        String note = "Your class resource stays full while waiting. Try your skills here!";

        assertEquals(note, visible(ClassSkillTutorial.promptLines(true, true, NOTHING_CAST)).get(1));
        assertEquals(note, visible(ClassSkillTutorial.promptLines(false, true, NOTHING_CAST)).get(1));
    }

    @Test
    void remainingStepsListOnlyTheSkillsNotCastYet() {
        SkillTutorialProgress signatureCast = NOTHING_CAST.withUsed(AbilitySlot.SIGNATURE);

        assertEquals(List.of("F, then F — Mobility", "F, then right-click — Utility", CAST_NOTE),
                visible(ClassSkillTutorial.remainingLines(true, signatureCast)));
        assertEquals(List.of("Sneak, then Jump — Mobility", "Sneak, then Use — Utility", CAST_NOTE),
                visible(ClassSkillTutorial.remainingLines(false, signatureCast)));
    }

    @Test
    void bedrockStepsNameTheInputsOfTheBedrockControlsLine() {
        String controls = visible(List.of(ClassSkillTutorial.bedrockControls())).get(0);
        List<String> steps = visible(ClassSkillTutorial.remainingLines(false, NOTHING_CAST));

        for (String step : steps.subList(0, 3)) {
            assertTrue(step.startsWith("Sneak, then "), step);
            String input = step.substring("Sneak, then ".length(), step.indexOf(" — "));
            assertTrue(controls.contains(input + ":"), input + " is not an input of: " + controls);
        }
    }

    private static List<String> visible(List<String> lines) {
        return lines.stream().map(line -> LEGACY_FORMAT.matcher(line).replaceAll("")).toList();
    }
}
