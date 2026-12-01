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

/** Chat onboarding; only the prompt throttle is session-scoped, milestones live in the class store. */
public final class ClassSkillTutorial {
    public static final String CONTROLS = "&7F,F: Mobility | F+LMB: Signature | F+RMB: Utility";
    /** Bedrock has no F key: sneaking opens the window, then a jump, an attack or a use picks the ability. */
    public static final String BEDROCK_CONTROLS = "&7Sneak, then Jump: Mobility | Attack: Signature | Use: Utility";
    private final Set<UUID> prompted = new HashSet<>();

    /** One slot's Bedrock input in the words of {@link #BEDROCK_CONTROLS} and the sneak-window prompt. */
    public static String bedrockChord(AbilitySlot slot) {
        return "Sneak, then " + switch (slot) {
            case MOBILITY -> "Jump";
            case SIGNATURE -> "Attack";
            case UTILITY -> "Use";
        };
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
                message(player, "&aYou've used all three class skills! Tutorial complete; these reminders are now dismissed.");
            } else {
                message(player, "&a" + name(slot) + " practiced! &7Try the remaining skills:");
                remainingLines(javaKeys, progress).forEach(line -> message(player, line));
            }
        });
    }

    /** The first tutorial message, in the controls this player's client has. */
    static List<String> promptLines(boolean javaKeys, boolean waiting, SkillTutorialProgress progress) {
        List<String> lines = new ArrayList<>();
        lines.add("&eTry all three class skills! &7" + (javaKeys
                ? "Press and release your swap-hands key (default F), then quickly use the second input."
                : "Start sneaking, then quickly use the second input."));
        if (waiting) lines.add("&aYour class resource stays full while waiting. Try your skills here!");
        lines.addAll(remainingLines(javaKeys, progress));
        return lines;
    }

    /** One line per skill the player has not cast yet, then the note on what counts as a cast. */
    static List<String> remainingLines(boolean javaKeys, SkillTutorialProgress progress) {
        List<String> lines = new ArrayList<>();
        for (AbilitySlot slot : AbilitySlot.values())
            if (!progress.hasUsed(slot))
                lines.add("&f" + (javaKeys ? javaChord(slot) : bedrockChord(slot)) + " &8— &b" + name(slot));
        lines.add("&7A successful cast checks off a skill. Targeted skills may need a suitable target.");
        return lines;
    }

    private static String javaChord(AbilitySlot slot) {
        return switch (slot) {
            case MOBILITY -> "F, then F";
            case SIGNATURE -> "F, then left-click";
            case UTILITY -> "F, then right-click";
        };
    }

    private static String name(AbilitySlot slot) {
        return switch (slot) {
            case MOBILITY -> "Mobility";
            case SIGNATURE -> "Signature";
            case UTILITY -> "Utility";
        };
    }

    private static void message(Player player, String text) {
        player.sendMessage(ChatColorConverter.convert("&6[Class Skills] &r" + text));
    }

    public void discard(UUID playerId) { prompted.remove(playerId); }
    public void clear() { prompted.clear(); }
}
