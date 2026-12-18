package com.magmaguy.elitemobs.utils;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Keeps text with colour codes out of chat components.
 *
 * <p>The client does not read hex colours in a component's text, so a gradient put there shows as
 * letters in the wrong colours ({@link LegacyChat} has the details). It has happened more than once,
 * each time because new code handed a name or message straight to a component. This test reads the
 * plugin's sources and fails on every construction that may hand a component a string: {@code new
 * TextComponent(...)}, {@code new ComponentBuilder(...)}, {@code new Text(...)}, {@code setText(...)},
 * {@code addExtra(...)} and {@code append(...)} on a component builder. Only the files and lines listed
 * below are let through, each with the reason it cannot show a broken colour.
 *
 * <p>It reads source text, not types: an argument passes when it is a literal without codes, comes from
 * {@link LegacyChat}, or is a variable this file declares with a component type.
 */
class RawChatComponentGuardTest {
    private static final Path SOURCES = Path.of("src", "main", "java");
    private static final String PACKAGE = "com/magmaguy/elitemobs/";

    private static final String BOOK = "builds status book pages and their hovers, which BookMaker expands with"
            + " LegacyChat before the book opens";
    private static final String QUEST = "builds quest text, which reaches players as a book page (expanded by"
            + " BookMaker), as item lore from its plain text (converted by the server), or as dialog text from its"
            + " legacy text (DialogMaker, QuestCheckCommand), which MagmaCore's dialog parser reads hex colours in";

    /** Files where every component built from a string ends up somewhere that reads the codes. */
    private static final Map<String, String> ALLOWED_FILES = new TreeMap<>(Map.ofEntries(
            Map.entry("playerdata/statusscreen/BossTrackingPage.java", BOOK),
            Map.entry("playerdata/statusscreen/CommandsPage.java", BOOK),
            Map.entry("playerdata/statusscreen/CoverPage.java", BOOK),
            Map.entry("playerdata/statusscreen/GearPage.java", BOOK),
            Map.entry("playerdata/statusscreen/PlayerStatusScreen.java", BOOK),
            Map.entry("playerdata/statusscreen/SkillsPage.java", BOOK),
            Map.entry("playerdata/statusscreen/StatsPage.java", BOOK),
            Map.entry("playerdata/statusscreen/TeleportsPage.java", BOOK),
            Map.entry("config/menus/premade/CustomQuestMenuConfig.java", QUEST),
            Map.entry("config/menus/premade/DynamicQuestMenuConfig.java", QUEST),
            Map.entry("quests/menus/QuestBookMenu.java", QUEST),
            Map.entry("quests/menus/QuestMenu.java", QUEST)));

    private static final String SPACING = "HUD spacing glyphs from the private-use area, no colour codes";

    /** Single constructions, as they read in the source, and why the string in them holds no codes. */
    private static final Map<String, String> ALLOWED_LINES = new TreeMap<>(Map.ofEntries(
            Map.entry("presentation/actionbar/CombatHud.java  new TextComponent(text)",
                    "the HUD frame from CombatHud.frame: private-use glyphs, spacing and digits in the HUD font, no colour codes"),
            Map.entry("presentation/actionbar/CombatHud.java  .addExtra(halfPixelSpacing(left * 2 - END_TO_ORIGIN))", SPACING),
            Map.entry("presentation/actionbar/CombatHud.java  .addExtra(halfPixelSpacing(END_TO_ORIGIN - (left + badgeWidth) * 2))", SPACING),
            Map.entry("presentation/actionbar/CombatHud.java  .addExtra(halfPixelSpacing(start - END_TO_ORIGIN))", SPACING),
            Map.entry("presentation/actionbar/CombatHud.java  .addExtra(halfPixelSpacing(END_TO_ORIGIN - start - width))", SPACING),
            Map.entry("presentation/actionbar/CombatHud.java  .addExtra(border)", "the badge border: private-use glyphs, no colour codes"),
            Map.entry("presentation/actionbar/CombatHud.java  .addExtra(part)",
                    "part is a BaseComponent from CombatHudFeedback, which reads feedback text with fromLegacyText"),
            Map.entry("presentation/actionbar/CombatHudFeedback.java  new TextComponent(plain)",
                    "the class name after plainClassName stripped every colour code from it")));

    private static final Pattern CONSTRUCTION = Pattern.compile("new TextComponent\\(|new ComponentBuilder\\(|new Text\\(|\\.setText\\(|\\.addExtra\\(");
    private static final Pattern PLAIN_LITERAL = Pattern.compile("\"(?:[^\"\\\\&§]|\\\\[nt\"])*\"");
    private static final String COMPONENT_TYPES = "TextComponent|BaseComponent|TranslatableComponent|KeybindComponent|ScoreComponent|SelectorComponent";
    private static final Pattern COMPONENT_DECLARATION = Pattern.compile("\\b(?:" + COMPONENT_TYPES + ")(?:\\[\\])?\\s+(\\w+)\\s*[=;:,)]");
    private static final Pattern BUILDER_DECLARATION = Pattern.compile("\\bComponentBuilder\\s+(\\w+)\\s*[=;:,)]");
    private static final Pattern CALL = Pattern.compile("\\G\\s*\\.(\\w+)\\(");

    record Finding(String file, int line, String code) {
        String key() {
            return file + "  " + code;
        }

        @Override
        public String toString() {
            return file + ":" + line + "  " + code;
        }
    }

    private static List<Finding> findings() throws IOException {
        List<Finding> findings = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).sorted().toList()) {
                String source = Files.readString(file);
                if (!source.contains("net.md_5.bungee.api.chat")) continue;
                String name = SOURCES.relativize(file).toString().replace('\\', '/').substring(PACKAGE.length());
                // The one place that reads the codes and makes the pieces.
                if (name.equals("utils/LegacyChat.java")) continue;
                findings.addAll(findings(name, source));
            }
        }
        return findings;
    }

    /** Every construction in {@code source} that may hand a component a string with codes. */
    static List<Finding> findings(String name, String source) {
        Set<String> components = declared(COMPONENT_DECLARATION, source);
        List<Finding> findings = new ArrayList<>();
        Matcher matcher = CONSTRUCTION.matcher(source);
        while (matcher.find()) {
            String argument = argument(source, matcher.end());
            if (!isSafe(matcher.group(), argument, components))
                findings.add(finding(name, source, matcher.start(), matcher.group() + argument + ")"));
            // append(String) on a builder made here: new ComponentBuilder(...).append(text)
            if (matcher.group().equals("new ComponentBuilder("))
                appends(name, source, end(source, matcher.end()), components, findings);
        }
        for (String builder : declared(BUILDER_DECLARATION, source)) {
            Matcher use = Pattern.compile("\\b" + builder + "\\b").matcher(source);
            while (use.find()) appends(name, source, use.end(), components, findings);
        }
        findings.sort((a, b) -> a.line() != b.line() ? Integer.compare(a.line(), b.line()) : a.code().compareTo(b.code()));
        return findings;
    }

    /** Follows the call chain starting at {@code from} and records each {@code append} that may take a string. */
    private static void appends(String name, String source, int from, Set<String> components, List<Finding> findings) {
        Matcher call = CALL.matcher(source);
        int at = from;
        while (call.find(at) && call.start() == at) {
            String argument = argument(source, call.end());
            if (call.group(1).equals("append") && !isSafe(".append(", argument, components))
                findings.add(finding(name, source, call.start(1) - 1, ".append(" + argument + ")"));
            at = end(source, call.end());
        }
    }

    private static Finding finding(String name, String source, int at, String code) {
        int line = (int) source.substring(0, at).chars().filter(c -> c == '\n').count() + 1;
        return new Finding(name, line, code);
    }

    private static Set<String> declared(Pattern declaration, String source) {
        Set<String> names = new HashSet<>();
        Matcher matcher = declaration.matcher(source);
        while (matcher.find()) names.add(matcher.group(1));
        return names;
    }

    /** The index just past the parenthesis that closes the one opened before {@code from}. */
    private static int end(String source, int from) {
        int depth = 1, end = from;
        while (end < source.length() && depth > 0) {
            char character = source.charAt(end++);
            if (character == '(') depth++;
            else if (character == ')') depth--;
        }
        return end;
    }

    /** The text between the parenthesis at {@code from} and the one that closes it, on one line. */
    private static String argument(String source, int from) {
        return source.substring(from, end(source, from) - 1).replaceAll("\\s+", " ").trim();
    }

    private static boolean isSafe(String construction, String argument, Set<String> components) {
        if (argument.isEmpty() || PLAIN_LITERAL.matcher(argument).matches()) return true;
        // A hover sent as a list reads its first piece as the parent of the rest: LegacyChat.hoverText wraps them.
        if (construction.equals("new Text(")) return false;
        // Already components, built by the one place that reads the codes.
        if (argument.startsWith("LegacyChat.components(") || argument.startsWith("LegacyChat.component(")) return true;
        if (construction.equals(".addExtra(") || construction.equals(".append(")) {
            // These take a component as well as a string. A component this file declares is not a string;
            // a component built in place is checked where it is built.
            String first = argument.split(",", 2)[0].trim();
            return components.contains(first) || first.matches("new (?:" + COMPONENT_TYPES + ")\\(.*");
        }
        return false;
    }

    private static boolean isAllowed(Finding finding) {
        return ALLOWED_FILES.containsKey(finding.file()) || ALLOWED_LINES.containsKey(finding.key());
    }

    @Test
    void noComponentIsBuiltFromCodedTextOutsideTheListedFiles() throws IOException {
        List<Finding> strays = findings().stream().filter(finding -> !isAllowed(finding)).toList();

        assertTrue(strays.isEmpty(), () -> "These lines hand text to a chat component directly. A hex colour or"
                + " gradient in it shows as letters in the wrong colours on the client. Build the component with"
                + " LegacyChat.component(text) or LegacyChat.components(text), a hover text with LegacyChat.hoverText(text),"
                + " or use MagmaCore's SpigotMessage:\n  "
                + String.join("\n  ", strays.stream().map(Finding::toString).toList()));
    }

    /** A listed file or line that no longer needs its place comes off the list, so the list keeps meaning something. */
    @Test
    void everyListedFileStillNeedsItsPlace() throws IOException {
        List<Finding> findings = findings();
        Set<String> files = new HashSet<>(), lines = new HashSet<>();
        for (Finding finding : findings) {
            files.add(finding.file());
            lines.add(finding.key());
        }

        for (String file : ALLOWED_FILES.keySet())
            assertTrue(files.contains(file), file + " no longer builds a component from a string; remove it from the list");
        for (String line : ALLOWED_LINES.keySet())
            assertTrue(lines.contains(line), line + " is no longer in the source; remove it from the list");
    }

    /** The scanner itself: each way a string can reach a component is seen, and a component argument is not. */
    @Test
    void theScannerSeesEveryWayInAndLetsComponentsThrough() {
        String source = """
                import net.md_5.bungee.api.chat.*;
                class Sample {
                    void build(String name, TextComponent page, BaseComponent[] parts) {
                        page.addExtra(name);
                        page.addExtra(page);
                        page.addExtra("plain");
                        page.addExtra("§cred");
                        page.addExtra(LegacyChat.component(name));
                        ComponentBuilder builder = new ComponentBuilder();
                        builder.append(name);
                        builder.append(parts).append(name, ComponentBuilder.FormatRetention.NONE);
                        new ComponentBuilder().append(parts).append(name).create();
                        new ComponentBuilder(name).create();
                        new StringBuilder().append(name);
                    }
                }
                """;

        assertEquals(List.of(
                "Sample.java:4  .addExtra(name)",
                "Sample.java:7  .addExtra(\"§cred\")",
                "Sample.java:10  .append(name)",
                "Sample.java:11  .append(name, ComponentBuilder.FormatRetention.NONE)",
                "Sample.java:12  .append(name)",
                "Sample.java:13  new ComponentBuilder(name)"),
                findings("Sample.java", source).stream().map(Finding::toString).toList());
    }

    /** The book and quest files are only safe while the book maker expands what they build. */
    @Test
    void theBookMakerExpandsEveryPage() throws IOException {
        String bookMaker = Files.readString(SOURCES.resolve(PACKAGE + "utils/BookMaker.java"));

        assertEquals(1, bookMaker.split("addPage\\(", -1).length - 1, "the one place a component page is added");
        assertTrue(bookMaker.contains("LegacyChat.expand(textComponent)"), "book pages go through LegacyChat.expand");
    }
}
