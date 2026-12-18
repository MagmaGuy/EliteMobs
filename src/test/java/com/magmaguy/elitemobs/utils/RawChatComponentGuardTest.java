package com.magmaguy.elitemobs.utils;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
 * each time because new code handed a name or message straight to {@code new TextComponent(...)}. This
 * test reads the plugin's sources and fails on every such construction outside the files listed below,
 * each of which says why it is safe.
 */
class RawChatComponentGuardTest {
    private static final Path SOURCES = Path.of("src", "main", "java");
    private static final String PACKAGE = "com/magmaguy/elitemobs/";

    private static final String BOOK = "builds book pages, which BookMaker expands with LegacyChat before the book opens";
    private static final String QUEST = "builds quest pages, shown as a book through BookMaker or as item lore, which the server converts";
    private static final String HUD = "sends combat HUD glyph strings in their own font, never colour-coded text; legacy text takes its fromLegacyText branch";

    /** Files that may still hand a string to a component, and why that cannot show a broken colour. */
    private static final Map<String, String> ALLOWED = new TreeMap<>(Map.ofEntries(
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
            Map.entry("quests/menus/QuestMenu.java", QUEST),
            Map.entry("presentation/actionbar/ActionBarCompositor.java", HUD),
            Map.entry("presentation/actionbar/CombatHud.java", HUD),
            Map.entry("presentation/actionbar/CombatHudFeedback.java", HUD)));

    private static final Pattern CONSTRUCTION = Pattern.compile("new TextComponent\\(|new ComponentBuilder\\(|new Text\\(|\\.setText\\(");
    private static final Pattern PLAIN_LITERAL = Pattern.compile("\"(?:[^\"\\\\&§]|\\\\[nt\"])*\"");

    private record Finding(String file, int line, String code) {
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
                Matcher matcher = CONSTRUCTION.matcher(source);
                while (matcher.find()) {
                    String argument = argument(source, matcher.end());
                    if (isSafe(matcher.group(), argument)) continue;
                    int line = (int) source.substring(0, matcher.start()).chars().filter(c -> c == '\n').count() + 1;
                    findings.add(new Finding(name, line, matcher.group() + argument + ")"));
                }
            }
        }
        return findings;
    }

    /** The text between the parenthesis at {@code from} and the one that closes it, on one line. */
    private static String argument(String source, int from) {
        int depth = 1, end = from;
        while (end < source.length() && depth > 0) {
            char character = source.charAt(end++);
            if (character == '(') depth++;
            else if (character == ')') depth--;
        }
        return source.substring(from, end - 1).replaceAll("\\s+", " ").trim();
    }

    private static boolean isSafe(String construction, String argument) {
        if (argument.isEmpty() || PLAIN_LITERAL.matcher(argument).matches()) return true;
        // A hover sent as a list reads its first piece as the parent of the rest: LegacyChat.hoverText wraps them.
        if (construction.equals("new Text(")) return false;
        // Already components, built by the one place that reads the codes.
        return argument.startsWith("LegacyChat.components(") || argument.startsWith("LegacyChat.component(");
    }

    @Test
    void noComponentIsBuiltFromCodedTextOutsideTheListedFiles() throws IOException {
        List<Finding> strays = findings().stream().filter(finding -> !ALLOWED.containsKey(finding.file())).toList();

        assertTrue(strays.isEmpty(), () -> "These lines hand text to a chat component directly. A hex colour or"
                + " gradient in it shows as letters in the wrong colours on the client. Build the component with"
                + " LegacyChat.component(text) or LegacyChat.components(text), a hover text with LegacyChat.hoverText(text),"
                + " or use MagmaCore's SpigotMessage:\n  "
                + String.join("\n  ", strays.stream().map(Finding::toString).toList()));
    }

    /** A listed file that no longer needs its place comes off the list, so the list keeps meaning something. */
    @Test
    void everyListedFileStillNeedsItsPlace() throws IOException {
        List<String> inUse = findings().stream().map(Finding::file).distinct().toList();

        for (String file : ALLOWED.keySet())
            assertTrue(inUse.contains(file), file + " no longer builds a component from a string; remove it from the list");
    }

    /** The book and quest files are only safe while the book maker expands what they build. */
    @Test
    void theBookMakerExpandsEveryPage() throws IOException {
        String bookMaker = Files.readString(SOURCES.resolve(PACKAGE + "utils/BookMaker.java"));

        assertEquals(1, bookMaker.split("addPage\\(", -1).length - 1, "the one place a component page is added");
        assertTrue(bookMaker.contains("LegacyChat.expand(textComponent)"), "book pages go through LegacyChat.expand");
    }
}
