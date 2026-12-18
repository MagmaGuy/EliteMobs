package com.magmaguy.elitemobs.utils;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Keeps text with colour codes out of chat components.
 *
 * <p>The client does not read hex colours in a component's text, so a gradient put there shows as letters in the
 * wrong colours ({@link LegacyChat} has the details). It has happened more than once, each time because new code handed
 * a name or message straight to a component. This test reads the plugin's compiled classes ({@link ChatTextCalls}) and
 * fails on every call that hands the chat API a string as component text, unless the string is a constant without a
 * section sign, the call is inside {@link LegacyChat}, or the call is listed below, per method and callee, with how many
 * times it occurs and why what it hands over cannot show a broken colour.
 */
class RawChatComponentGuardTest {
    private static final Set<String> EXEMPT = Set.of("com/magmaguy/elitemobs/utils/LegacyChat");

    private static final String QUEST_CARRIER = "a quest text component used as a carrier of legacy text: its text is"
            + " read back (getText, toPlainText, toLegacyText) for the quest book, which BookMaker expands with"
            + " LegacyChat, for item lore and boss bar titles, which the server converts, and for dialogs, which"
            + " MagmaCore's dialog parser reads hex colours in. Built with LegacyChat its own text would be empty and"
            + " the lore and dialogs would lose their colours";
    private static final String HUD_SPACING = "HUD spacing from halfPixelSpacing: private-use glyphs, no colour codes";

    /** Allowed calls by {@code site -> callee}: how many, and why. A count that changes fails the test. */
    private static final Map<String, Allowance> ALLOWED = new TreeMap<>(Map.ofEntries(
            Map.entry("config/menus/premade/CustomQuestMenuConfig#getRewardsDefaultSummaryLine -> TextComponent(String)",
                    new Allowance(3, QUEST_CARRIER)),
            Map.entry("config/menus/premade/DynamicQuestMenuConfig#getRewardsDefaultSummaryLine -> TextComponent(String)",
                    new Allowance(2, QUEST_CARRIER)),
            Map.entry("quests/menus/QuestMenu#describeRewardPreview -> TextComponent(String)", new Allowance(1, QUEST_CARRIER)),
            Map.entry("quests/menus/QuestMenu#generateBody -> TextComponent(String)", new Allowance(2, QUEST_CARRIER)),
            Map.entry("quests/menus/QuestMenu#generateFixedRewards -> TextComponent.setText(String)", new Allowance(2, QUEST_CARRIER)),
            Map.entry("quests/menus/QuestMenu#generateFixedSummary -> TextComponent.setText(String)", new Allowance(2, QUEST_CARRIER)),
            Map.entry("quests/menus/QuestBookMenu#generateQuestEntry -> TextComponent.setText(String)", new Allowance(1,
                    "recolours a quest text carrier (see QuestMenu) for a book page, which BookMaker expands with LegacyChat")),
            Map.entry("presentation/actionbar/CombatHud#component -> TextComponent(String)", new Allowance(1,
                    "the HUD frame: component(String) is private and only takes CombatHud.frame's text, private-use"
                            + " glyphs, spacing and digits in the HUD font, no colour codes")),
            Map.entry("presentation/actionbar/CombatHud#component -> BaseComponent.addExtra(String)", new Allowance(3,
                    HUD_SPACING + ", and the badge border, also private-use glyphs")),
            Map.entry("presentation/actionbar/CombatHud#appendText -> BaseComponent.addExtra(String)", new Allowance(2, HUD_SPACING)),
            Map.entry("presentation/actionbar/CombatHudFeedback#className -> TextComponent(String)", new Allowance(1,
                    "the class name after plainClassName stripped every colour code from it"))));

    record Allowance(int count, String reason) {
    }

    private static Map<String, ClassNode> main;

    @BeforeAll
    static void readMainClasses() throws IOException {
        String folders = System.getProperty("elitemobs.mainClasses");
        assertTrue(folders != null && !folders.isBlank(), "build.gradle passes the main class folders");
        main = ChatTextCalls.read(Arrays.stream(folders.split(java.io.File.pathSeparator)).map(Path::of).toList());
        assertTrue(main.containsKey("com/magmaguy/elitemobs/utils/LegacyChat"), "the main classes were read");
    }

    private static Map<String, Integer> unsafeCounts(List<ChatTextCalls.Call> calls) {
        Map<String, Integer> counts = new TreeMap<>();
        for (ChatTextCalls.Call call : calls)
            if (!call.safe()) counts.merge(call.site() + " -> " + call.callee(), 1, Integer::sum);
        return counts;
    }

    @Test
    void noComponentIsBuiltFromTextOutsideTheList() {
        List<ChatTextCalls.Call> calls = new ChatTextCalls(main).calls(EXEMPT);
        Map<String, Integer> counts = unsafeCounts(calls);

        List<String> wrong = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            Allowance allowance = ALLOWED.get(entry.getKey());
            if (allowance == null || allowance.count() != entry.getValue())
                wrong.add(entry.getKey() + " x" + entry.getValue() + (allowance == null ? "" : ", listed x" + allowance.count())
                        + "\n      at " + calls.stream().filter(call -> !call.safe()
                        && (call.site() + " -> " + call.callee()).equals(entry.getKey())).map(call -> "line " + call.line())
                        .collect(Collectors.joining(", ")));
        }
        for (String listed : ALLOWED.keySet())
            if (!counts.containsKey(listed)) wrong.add(listed + " is listed but no longer occurs; take it off the list");

        assertTrue(wrong.isEmpty(), () -> "These calls hand text to a chat component directly. A hex colour or gradient"
                + " in it shows as letters in the wrong colours on the client. Build the component with"
                + " LegacyChat.component(text) or LegacyChat.components(text), a hover text with LegacyChat.hoverText(text),"
                + " or, where the text can hold no codes, list the call here with its count and the reason:\n  "
                + String.join("\n  ", wrong));
    }

    /** Every method of the chat API that takes a string or an object is either an entry point or known not to be one. */
    @Test
    void theEntryPointsCoverTheWholeChatApi() throws IOException {
        String jar = System.getProperty("elitemobs.chatApi");
        assertTrue(jar != null && Files.isRegularFile(Path.of(jar)), "build.gradle passes the chat API jar: " + jar);
        Set<String> found = new TreeSet<>();
        try (JarFile file = new JarFile(jar)) {
            for (JarEntry entry : file.stream().toList()) {
                if (!entry.getName().startsWith(ChatTextCalls.CHAT) || !entry.getName().endsWith(".class")) continue;
                ClassNode node = new ClassNode();
                try (InputStream in = file.getInputStream(entry)) {
                    new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
                }
                if ((node.access & Opcodes.ACC_PUBLIC) == 0) continue;
                for (MethodNode method : node.methods) {
                    if ((method.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) == 0) continue;
                    if ((method.access & Opcodes.ACC_SYNTHETIC) != 0) continue;
                    String parameters = method.desc.substring(0, method.desc.indexOf(')') + 1);
                    if (!parameters.contains("Ljava/lang/String;") && !parameters.contains("Ljava/lang/Object;")) continue;
                    if (method.name.equals("equals") || method.name.equals("canEqual")) continue;
                    // An enum constant's name.
                    if (method.name.equals("valueOf") && "java/lang/Enum".equals(node.superName)) continue;
                    found.add(node.name + "." + method.name + parameters);
                }
            }
        }
        Set<String> listed = new TreeSet<>(ChatTextCalls.NOT_TEXT.keySet());
        for (String entry : ChatTextCalls.TEXT.keySet()) listed.add(entry.substring(0, entry.indexOf(')') + 1));

        assertEquals(found, listed, "every string- or object-taking method of " + jar + ", classified");
    }

    /**
     * The guard itself, on classes compiled here: the three ways round the source-reading guard it replaced, a method
     * reference, a subclass, and each entry point once, all fail; constants without codes and components pass.
     */
    @Test
    void theGuardCatchesEveryWayIn(@TempDir Path folder) throws IOException {
        String source = """
                package fixture;

                import com.magmaguy.elitemobs.utils.LegacyChat;
                import net.md_5.bungee.api.chat.*;
                import net.md_5.bungee.api.chat.hover.content.Text;
                import java.util.stream.Stream;

                public class Sample {
                    void reviewerOne(String name) {
                        var builder = new ComponentBuilder();
                        builder.append(name);
                    }
                    void reviewerTwo(String name) {
                        new TextComponent (name);
                    }
                    void reviewerThree(String name) {
                        new TextComponent(LegacyChat.component(name).toLegacyText());
                    }
                    void methodReference(String name) {
                        Stream.of(name).map(TextComponent::new).toList();
                    }
                    void inALambda(String name) {
                        Runnable later = () -> new TextComponent().addExtra(name);
                    }
                    void viaALocal() {
                        String coded = "\\u00a7x\\u00a71\\u00a72\\u00a73\\u00a74\\u00a75\\u00a76green";
                        new TextComponent(coded);
                    }
                    void eachEntryPoint(String text, TextComponent component, TranslatableComponent translatable,
                                        KeybindComponent keybind, ScoreComponent score, TranslationProvider provider) {
                        new TextComponent(text);
                        component.setText(text);
                        component.addExtra(text);
                        new ComponentBuilder(text);
                        new ComponentBuilder().append(text);
                        new ComponentBuilder().append(text, ComponentBuilder.FormatRetention.NONE);
                        new Text(text);
                        new TranslatableComponent(text);
                        new TranslatableComponent(provider, text);
                        translatable.addWith(text);
                        translatable.setTranslate(text);
                        translatable.setFallback(text);
                        new KeybindComponent(text);
                        keybind.setKeybind(text);
                        new ScoreComponent("holder", "objective", text);
                        score.setValue(text);
                        provider.asTranslatableComponent(text);
                    }
                    void viaAnImplementation(String text) {
                        new Provider().asTranslatableComponent(text);
                    }
                    void codedConstant() {
                        new TextComponent("\\u00a7cred");
                    }
                    void safe(String name, BaseComponent[] parts) {
                        new TextComponent("plain");
                        new TextComponent().addExtra("plain");
                        new TextComponent((String) null);
                        new TextComponent(LegacyChat.component(name));
                        new TextComponent().addExtra(LegacyChat.component(name));
                        new ComponentBuilder().append(parts).append(LegacyChat.components(name));
                        new Text(new BaseComponent[]{LegacyChat.component(name)});
                        TextComponent.fromLegacy(name);
                        new ComponentBuilder().appendLegacy(name);
                        new TranslatableComponent("chat.type.text");
                    }
                }

                class Provider implements TranslationProvider {
                    @Override public String getTranslationKey() { return "key"; }
                }

                class Own extends BaseComponent {
                    Own(String name) {
                        addExtra(name);
                    }
                    @Override public BaseComponent duplicate() { return this; }
                }
                """;
        Map<String, ClassNode> compiled = compile(folder, "fixture/Sample.java", source);

        Map<String, Integer> counts = unsafeCounts(new ChatTextCalls(compiled).calls(EXEMPT));

        Map<String, Integer> expected = new TreeMap<>(Map.ofEntries(
                Map.entry("fixture/Sample#reviewerOne -> ComponentBuilder.append(String)", 1),
                Map.entry("fixture/Sample#reviewerTwo -> TextComponent(String)", 1),
                Map.entry("fixture/Sample#reviewerThree -> TextComponent(String)", 1),
                Map.entry("fixture/Sample#methodReference -> TextComponent(String) as a method reference", 1),
                Map.entry("fixture/Sample#inALambda (lambda) -> BaseComponent.addExtra(String)", 1),
                Map.entry("fixture/Sample#viaALocal -> TextComponent(String)", 1),
                Map.entry("fixture/Sample#codedConstant -> TextComponent(String)", 1),
                Map.entry("fixture/Own#<init> -> BaseComponent.addExtra(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> TextComponent(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> TextComponent.setText(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> BaseComponent.addExtra(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> ComponentBuilder(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> ComponentBuilder.append(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> ComponentBuilder.append(String, FormatRetention)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> Text(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> TranslatableComponent(String, Object[])", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> TranslatableComponent(TranslationProvider, Object[])", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> TranslatableComponent.addWith(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> TranslatableComponent.setTranslate(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> TranslatableComponent.setFallback(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> KeybindComponent(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> KeybindComponent.setKeybind(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> ScoreComponent(String, String, String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> ScoreComponent.setValue(String)", 1),
                Map.entry("fixture/Sample#eachEntryPoint -> TranslationProvider.asTranslatableComponent(Object[])", 1),
                Map.entry("fixture/Sample#viaAnImplementation -> TranslationProvider.asTranslatableComponent(Object[])", 1)));
        assertEquals(expected, counts);
        assertEquals(ChatTextCalls.TEXT.size(), expected.keySet().stream().filter(key -> key.contains("#eachEntryPoint"))
                .count(), "each entry point once");
    }

    /** The same calls inside LegacyChat, the one place that reads the codes, are not findings. */
    @Test
    void legacyChatItselfIsExempt() {
        List<ChatTextCalls.Call> inside = new ChatTextCalls(Map.of("com/magmaguy/elitemobs/utils/LegacyChat",
                main.get("com/magmaguy/elitemobs/utils/LegacyChat"))).calls(Set.of());
        assertTrue(inside.stream().anyMatch(call -> !call.safe()), "LegacyChat builds pieces from text");
        assertTrue(new ChatTextCalls(Map.of("com/magmaguy/elitemobs/utils/LegacyChat",
                main.get("com/magmaguy/elitemobs/utils/LegacyChat"))).calls(EXEMPT).isEmpty());
    }

    private static Map<String, ClassNode> compile(Path folder, String name, String source) throws IOException {
        Path file = folder.resolve("src").resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, source);
        Path out = Files.createDirectories(folder.resolve("classes"));
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        int result = compiler.run(null, errors, errors, "-encoding", "UTF-8", "-proc:none", "-g", "-d", out.toString(),
                "-cp", System.getProperty("java.class.path"), file.toString());
        assertEquals(0, result, errors.toString(StandardCharsets.UTF_8));
        return ChatTextCalls.read(List.of(out));
    }

    /** The book files are only safe while the book maker expands what they build. */
    @Test
    void theBookMakerExpandsEveryPage() throws IOException {
        String bookMaker = Files.readString(Path.of("src", "main", "java", "com", "magmaguy", "elitemobs", "utils", "BookMaker.java"));

        assertEquals(1, bookMaker.split("addPage\\(", -1).length - 1, "the one place a component page is added");
        assertTrue(bookMaker.contains("LegacyChat.expand(textComponent)"), "book pages go through LegacyChat.expand");
    }
}
