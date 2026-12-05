package com.magmaguy.elitemobs.advancedcombat.presentation;

import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.advancedcombat.progression.ClassProgressionModule;
import com.magmaguy.elitemobs.advancedcombat.progression.SkillTutorialProgress;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.magmaguy.elitemobs.advancedcombat.presentation.ClassText.ui;

/** Chat onboarding; only the prompt throttle is session-scoped, milestones live in the class store. */
public final class ClassSkillTutorial {
    private final Set<UUID> prompted = new HashSet<>();

    /** The one-line Java control summary, in the server's language. */
    public static String controls() {
        return ui(ClassUiText.CONTROLS_JAVA);
    }

    /** Bedrock has no F key: sneaking opens the window, then a jump, an attack or a use picks the ability. */
    public static String bedrockControls() {
        return ui(ClassUiText.CONTROLS_BEDROCK);
    }

    /** One slot's Bedrock input in the words of {@link #bedrockControls()} and the sneak-window prompt. */
    public static String bedrockChord(AbilitySlot slot) {
        return ui(switch (slot) {
            case MOBILITY -> ClassUiText.BEDROCK_CHORD_MOBILITY;
            case SIGNATURE -> ClassUiText.BEDROCK_CHORD_SIGNATURE;
            case UTILITY -> ClassUiText.BEDROCK_CHORD_UTILITY;
        });
    }

    /** {@code javaKeys} is whether this player's client has the F-key layer; Bedrock clients do not. */
    public void prompt(Player player, ClassProgressionModule progression, boolean waiting, boolean javaKeys) {
        if (prompted.contains(player.getUniqueId())) return;
        progression.tutorialProgress(player.getUniqueId()).ifPresent(progress -> {
            if (progress.complete()) return;
            prompted.add(player.getUniqueId());
            promptLines(javaKeys, waiting, progress).forEach(line -> message(player, line));
        });
    }

    public void successfulCast(
            Player player, ClassProgressionModule progression, AbilitySlot slot, boolean javaKeys) {
        progression.recordTutorialSkill(player.getUniqueId(), slot).ifPresent(progress -> {
            if (progress.complete()) {
                message(player, ui(ClassUiText.TUTORIAL_COMPLETE));
            } else {
                message(player, ui(ClassUiText.TUTORIAL_PRACTICED, "$skill", name(slot)));
                remainingLines(javaKeys, progress).forEach(line -> message(player, line));
            }
        });
    }

    /** The first tutorial message, in the controls this player's client has. */
    static List<String> promptLines(boolean javaKeys, boolean waiting, SkillTutorialProgress progress) {
        List<String> lines = new ArrayList<>();
        lines.add(ui(ClassUiText.TUTORIAL_TRY_ALL) + " &7" + ui(javaKeys
                ? ClassUiText.TUTORIAL_JAVA_HOW
                : ClassUiText.TUTORIAL_BEDROCK_HOW));
        if (waiting) lines.add(ui(ClassUiText.TUTORIAL_WAITING));
        lines.addAll(remainingLines(javaKeys, progress));
        return lines;
    }

    /** One line per skill the player has not cast yet, then the note on what counts as a cast. */
    static List<String> remainingLines(boolean javaKeys, SkillTutorialProgress progress) {
        List<String> lines = new ArrayList<>();
        for (AbilitySlot slot : AbilitySlot.values())
            if (!progress.hasUsed(slot))
                lines.add("&f" + (javaKeys ? javaChord(slot) : bedrockChord(slot)) + " &8— &b" + name(slot));
        lines.add(ui(ClassUiText.TUTORIAL_CAST_NOTE));
        return lines;
    }

    private static String javaChord(AbilitySlot slot) {
        return ui(switch (slot) {
            case MOBILITY -> ClassUiText.TUTORIAL_CHORD_MOBILITY;
            case SIGNATURE -> ClassUiText.TUTORIAL_CHORD_SIGNATURE;
            case UTILITY -> ClassUiText.TUTORIAL_CHORD_UTILITY;
        });
    }

    private static String name(AbilitySlot slot) {
        return ui(switch (slot) {
            case MOBILITY -> ClassUiText.MOBILITY;
            case SIGNATURE -> ClassUiText.SIGNATURE;
            case UTILITY -> ClassUiText.UTILITY;
        });
    }

    private static void message(Player player, String text) {
        player.sendMessage(ChatColorConverter.convert(ui(ClassUiText.TUTORIAL_PREFIX) + text));
    }

    public void discard(UUID playerId) { prompted.remove(playerId); }
    public void clear() { prompted.clear(); }
}
