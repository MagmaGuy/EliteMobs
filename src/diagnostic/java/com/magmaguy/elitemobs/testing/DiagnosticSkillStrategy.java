package com.magmaguy.elitemobs.testing;

import com.magmaguy.elitemobs.skills.bonuses.SkillBonus;
import com.magmaguy.elitemobs.skills.bonuses.skills.armor.IronStanceSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.axes.ExecutionerSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.bows.OverdrawSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.crossbows.FirstBloodSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.crossbows.SteadyAimSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.hoes.GrimReachSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.spears.LongReachSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.spears.PolearmMasterySkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.swords.FinishingFlourishSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.swords.FlurrySkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.swords.PoiseSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.swords.SwiftStrikesSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.tridents.ReturningHasteSkill;

import java.util.Set;

/**
 * How the batch diagnostic verifies a skill. This used to be {@code SkillBonus#getTestStrategy()}, overridden
 * in each skill; it moved here with the suite when the suite left the production jar.
 * <p>
 * The production jar no longer counts procs ({@code SkillBonus#incrementProcCount} and its per-player counter
 * were removed), so only {@link #ATTRIBUTE_CHECK} and the kill-banked skills still get a pass/fail verdict.
 * Skills verified by proc count, including the {@link #CONDITION_SETUP} ones, are reported as skipped.
 */
enum DiagnosticSkillStrategy {
    /** Was: the skill called incrementProcCount during the simulated combat. No longer measurable. */
    PROC_COUNT,
    /** Passive utility skills: the player's attributes change. Still verified. */
    ATTRIBUTE_CHECK,
    /** Conditional skills that needed staged state (draw time, standing still) before a proc count check. */
    CONDITION_SETUP;

    /** Reason given for every skill whose verdict depended on the removed proc counter. */
    static final String PROC_COUNT_UNAVAILABLE =
            "proc counts are not recorded outside a test build (SkillBonus no longer counts procs)";

    private static final Set<String> ATTRIBUTE_CHECK_SKILLS = Set.of(
            SwiftStrikesSkill.SKILL_ID,
            PoiseSkill.SKILL_ID,
            FlurrySkill.SKILL_ID,
            GrimReachSkill.SKILL_ID,
            LongReachSkill.SKILL_ID,
            PolearmMasterySkill.SKILL_ID);

    private static final Set<String> CONDITION_SETUP_SKILLS = Set.of(
            OverdrawSkill.SKILL_ID,
            SteadyAimSkill.SKILL_ID,
            FirstBloodSkill.SKILL_ID,
            ReturningHasteSkill.SKILL_ID,
            FinishingFlourishSkill.SKILL_ID,
            ExecutionerSkill.SKILL_ID,
            "armor_grit",
            IronStanceSkill.SKILL_ID);

    static DiagnosticSkillStrategy of(SkillBonus skill) {
        if (ATTRIBUTE_CHECK_SKILLS.contains(skill.getSkillId())) return ATTRIBUTE_CHECK;
        if (CONDITION_SETUP_SKILLS.contains(skill.getSkillId())) return CONDITION_SETUP;
        return PROC_COUNT;
    }
}
