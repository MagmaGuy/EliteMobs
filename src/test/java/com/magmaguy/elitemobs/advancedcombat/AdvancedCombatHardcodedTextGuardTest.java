package com.magmaguy.elitemobs.advancedcombat;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fails the build when a colour-coded or sentence-like string literal appears in the Advanced Combat System, or in a
 * player-facing {@code AdvancedClass*} command, without going through {@code ClassText}. Player text belongs in
 * {@code ClassUiText} (or the class content that {@code ClassText} translates by id) so a language file can replace it.
 *
 * <p>A literal passes when it is pure styling (colour codes, separators and numbers), when its statement sends it to the
 * console, an exception or command syntax, or when the allowlist below names it with a reason. Allowlist entries that no longer match a
 * literal fail too, so the list cannot rot.</p>
 */
class AdvancedCombatHardcodedTextGuardTest {
    private static final Path MAIN = Path.of("src/main/java/com/magmaguy/elitemobs");

    /** Files whose literals are the English source that ClassText translates by key or id. */
    private static final Map<String, String> SOURCE_FILES = Map.of(
            "advancedcombat/presentation/ClassUiText.java",
            "the English default of every class UI key; ClassText.ui reads it through the language file",
            "advancedcombat/presentation/ClassText.java",
            "the translation adapter itself (language file names and key suffixes)",
            "advancedcombat/content/BuiltInClassDefinitions.java",
            "built-in class content; ClassText.formName/abilityName/abilityDescription/passiveDescription translate "
                    + "each entry by its id with this literal as the English default",
            "advancedcombat/classes/ClassResourceType.java",
            "resource names and descriptions; ClassText.resourceName/resourceDescription translate them by type");

    /** Individual literals that look like player text but are not, or are translated elsewhere. */
    private static final Map<String, String> ALLOWED = allowed();

    private static Map<String, String> allowed() {
        Map<String, String> allowed = new LinkedHashMap<>();
        allow(allowed, "advancedcombat/progression/UnlockBlocker.java",
                "Defeat this class's instructor in a solo trial.",
                "never shown as is: ClassText.blockerReason renders CLASS_CHALLENGE blockers as ClassUiText.CHALLENGE_REASON");
        allow(allowed, "advancedcombat/weapons/AdvancedMagicWeaponIntegration.java",
                "Requires FreeMinecraftModels with its bundled staff and wand.",
                "a content-requirement reason; ClassText.blockerReason translates it through ClassText.text");
        allow(allowed, "advancedcombat/weapons/AdvancedMagicWeaponItems.java",
                "<gradient:#76EFC4:#00C96E:#0A7A44>Advanced Staff of Wonders</gradient>",
                "custom item default; CustomItemsConfigFields makes name and lore translatable per item file");
        allow(allowed, "advancedcombat/weapons/AdvancedMagicWeaponItems.java",
                "&7Left-click for a weak close-range strike.", "custom item lore, translated by CustomItemsConfigFields");
        allow(allowed, "advancedcombat/weapons/AdvancedMagicWeaponItems.java",
                "&7Right-click to launch a slow area fireball.", "custom item lore, translated by CustomItemsConfigFields");
        allow(allowed, "advancedcombat/weapons/AdvancedMagicWeaponItems.java",
                "&8Scales with Staves and item level.", "custom item lore, translated by CustomItemsConfigFields");
        allow(allowed, "advancedcombat/weapons/AdvancedMagicWeaponItems.java",
                "<gradient:#D9B8FF:#8A5CFF>Advanced Arcane Wand</gradient>",
                "custom item default; CustomItemsConfigFields makes name and lore translatable per item file");
        allow(allowed, "advancedcombat/weapons/AdvancedMagicWeaponItems.java",
                "&7Left-click to fire an aim-assisted magic missile.", "custom item lore, translated by CustomItemsConfigFields");
        allow(allowed, "advancedcombat/weapons/AdvancedMagicWeaponItems.java",
                "&7Missiles arc upward and sideways toward their target.",
                "custom item lore, translated by CustomItemsConfigFields");
        allow(allowed, "advancedcombat/weapons/AdvancedMagicWeaponItems.java",
                "&8Scales with Wands and item level.", "custom item lore, translated by CustomItemsConfigFields");
        allow(allowed, "advancedcombat/AdvancedCombatSuggestion.java", "/em advancedcombat dismiss",
                "a command the click runs, not text");
        return allowed;
    }

    private static void allow(Map<String, String> allowed, String file, String literal, String reason) {
        allowed.put(file + "|" + literal, reason);
    }

    private static final Pattern STYLE = Pattern.compile("&[0-9a-fk-orA-FK-OR]|&#[0-9a-fA-F]{6}|<[^<>]*>");
    private static final Pattern COLOUR = Pattern.compile("&[0-9a-fk-orA-FK-OR]");
    private static final Pattern LETTER = Pattern.compile("[A-Za-z]");
    private static final Pattern SENTENCE = Pattern.compile("[A-Za-z]{2,}[,:;]?\\s+[A-Za-z]{2,}");
    private static final Pattern CAPITALISED_WORD = Pattern.compile("^\\s*[A-Z][a-z]+[!.?]?\\s*$");
    /**
     * Statements whose literals never reach a player as prose: console logging, exceptions and the validation problem
     * lists that end in one, and command syntax ({@code setUsage}, argument hints), which stays the same in every
     * language.
     */
    private static final Pattern NOT_PLAYER_TEXT = Pattern.compile(
            "Logger\\.(warn|info|debug)\\(|getLogger\\(\\)|\\.log\\(Level\\.|logger\\.log\\(|\\bwarn\\(|\\battempt\\("
                    + "|\\bthrow\\b|\\w*(Exception|Error)\\(|requireNonNull\\(|problems\\.add\\(|failures\\.add\\("
                    + "|requireMechanic\\(|setUsage\\(|CommandArgument\\(");

    @Test
    void playerTextGoesThroughClassText() throws IOException {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(MAIN.resolve("advancedcombat"))) {
            walk.filter(path -> path.toString().endsWith(".java")).forEach(files::add);
        }
        try (Stream<Path> commands = Files.list(MAIN.resolve("commands"))) {
            commands.filter(path -> {
                String name = path.getFileName().toString();
                return name.startsWith("AdvancedClass") && name.endsWith(".java")
                        && !name.startsWith("AdvancedClassTest"); // admin /em class test fixtures, out of scope
            }).forEach(files::add);
        }
        assertTrue(files.size() > 50, "the scan found the class system sources");

        List<String> violations = new ArrayList<>();
        Set<String> usedAllowances = new HashSet<>();
        for (Path file : files) {
            String relative = MAIN.relativize(file).toString().replace('\\', '/');
            if (SOURCE_FILES.containsKey(relative)) continue;
            String source = Files.readString(file, StandardCharsets.UTF_8);
            for (Literal literal : literals(source)) {
                if (!looksLikePlayerText(literal.value())) continue;
                String allowance = relative + "|" + literal.value();
                if (ALLOWED.containsKey(allowance)) {
                    usedAllowances.add(allowance);
                    continue;
                }
                if (NOT_PLAYER_TEXT.matcher(literal.statement()).find()) continue;
                violations.add(relative + ":" + literal.line() + " \"" + literal.value() + "\"");
            }
        }
        for (String file : SOURCE_FILES.keySet())
            assertTrue(Files.exists(MAIN.resolve(file)), "allowlisted source file still exists: " + file);
        List<String> stale = ALLOWED.keySet().stream().filter(key -> !usedAllowances.contains(key)).toList();
        assertTrue(stale.isEmpty(), "allowlist entries that no longer match a literal: " + stale);
        assertTrue(violations.isEmpty(), "Player text must go through ClassText (add a ClassUiText key), "
                + "or be allowlisted here with a reason:\n" + String.join("\n", violations));
    }

    @Test
    void theScanTellsPlayerTextFromStylingAndConsoleText() {
        assertTrue(looksLikePlayerText("&cYou cannot do that."));
        assertTrue(looksLikePlayerText("Divine Steed"));
        assertTrue(looksLikePlayerText("Corpse"));
        assertTrue(!looksLikePlayerText(" &8• &7"));
        assertTrue(!looksLikePlayerText("&b["));
        assertTrue(!looksLikePlayerText("elitemobs.advancedcombat.admin"));
        assertTrue(!looksLikePlayerText("/LMB"));

        List<Literal> found = literals("""
                class X {
                    // player.sendMessage("&cin a comment");
                    void a(Player p) { p.sendMessage("&cNot translated."); }
                    void b() { Logger.warn("Console only " +
                            "on two lines"); }
                }
                """);
        assertTrue(found.size() == 3, found.toString());
        assertTrue(!NOT_PLAYER_TEXT.matcher(found.get(0).statement()).find(), "a chat line is player text");
        assertTrue(NOT_PLAYER_TEXT.matcher(found.get(2).statement()).find(), "a continued log line stays console text");
    }

    static boolean looksLikePlayerText(String value) {
        String bare = STYLE.matcher(value).replaceAll("");
        if (!LETTER.matcher(bare).find()) return false;
        return COLOUR.matcher(value).find() || SENTENCE.matcher(bare).find() || CAPITALISED_WORD.matcher(bare).matches();
    }

    private record Literal(String value, int line, String statement) {
    }

    /** String literals and text blocks outside comments, each with the code of its statement up to the literal. */
    private static List<Literal> literals(String source) {
        List<Literal> literals = new ArrayList<>();
        StringBuilder code = new StringBuilder(); // the source with comments and literal bodies blanked
        int statementStart = 0;
        int line = 1;
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '\n') line++;
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
                while (i < source.length() && source.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
                int end = source.indexOf("*/", i + 2);
                end = end < 0 ? source.length() : end + 2;
                for (int j = i; j < end; j++) if (source.charAt(j) == '\n') line++;
                i = end;
                continue;
            }
            if (c == '\'') {
                int j = i + 1;
                while (j < source.length() && source.charAt(j) != '\'') j += source.charAt(j) == '\\' ? 2 : 1;
                code.append("' '");
                i = j + 1;
                continue;
            }
            if (c == '"') {
                boolean block = source.startsWith("\"\"\"", i);
                int start = i + (block ? 3 : 1);
                int j = start;
                StringBuilder value = new StringBuilder();
                while (j < source.length()) {
                    if (block ? source.startsWith("\"\"\"", j) : source.charAt(j) == '"') break;
                    char d = source.charAt(j);
                    if (d == '\\' && j + 1 < source.length() && source.charAt(j + 1) == 'u') {
                        int hex = j + 2;
                        while (hex < source.length() && source.charAt(hex) == 'u') hex++;
                        value.append((char) Integer.parseInt(source.substring(hex, hex + 4), 16));
                        j = hex + 4;
                        continue;
                    }
                    if (d == '\\' && j + 1 < source.length()) {
                        value.append(unescape(source.charAt(j + 1)));
                        j += 2;
                        continue;
                    }
                    if (d == '\n') line++;
                    value.append(d);
                    j++;
                }
                literals.add(new Literal(value.toString(), line, code.substring(statementStart)));
                code.append("\"\"");
                i = j + (block ? 3 : 1);
                continue;
            }
            code.append(c);
            if (c == ';' || c == '{' || c == '}') statementStart = code.length();
            i++;
        }
        return literals;
    }

    private static char unescape(char escaped) {
        return switch (escaped) {
            case 'n' -> '\n';
            case 't' -> '\t';
            default -> escaped;
        };
    }
}
