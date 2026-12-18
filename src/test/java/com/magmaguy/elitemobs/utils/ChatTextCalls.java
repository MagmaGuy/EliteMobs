package com.magmaguy.elitemobs.utils;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds, in compiled classes, every place a {@code String} is handed to the Bungee chat API as the text of a component.
 *
 * <p>It reads bytecode, so types, spacing, local variables and builder chains make no difference: a call is the call
 * the compiler emitted. The value handed over is traced with ASM's {@link SourceInterpreter}; it is safe only when every
 * instruction that can produce it pushes a compile-time constant without a section sign (or null). A method reference
 * to an entry point ({@code TextComponent::new}) always counts, since its argument is not known.
 */
final class ChatTextCalls {
    static final String CHAT = "net/md_5/bungee/api/chat/";
    private static final char SECTION = '§';
    private static final Pattern LAMBDA = Pattern.compile("lambda\\$(.*)\\$\\d+");
    private static final Pattern ANONYMOUS = Pattern.compile("\\$\\d+(?=\\$|$)");

    /**
     * The API's entry points for component text: declaring class, name and descriptor, with the indexes of the
     * parameters that become text. Every other method of the API that takes a string or an object is in {@link
     * #NOT_TEXT}, and {@code RawChatComponentGuardTest} checks the two lists cover the whole jar.
     */
    static final Map<String, int[]> TEXT = Map.ofEntries(
            Map.entry(CHAT + "TextComponent.<init>(Ljava/lang/String;)V", new int[]{0}),
            Map.entry(CHAT + "TextComponent.setText(Ljava/lang/String;)V", new int[]{0}),
            Map.entry(CHAT + "BaseComponent.addExtra(Ljava/lang/String;)V", new int[]{0}),
            Map.entry(CHAT + "ComponentBuilder.<init>(Ljava/lang/String;)V", new int[]{0}),
            Map.entry(CHAT + "ComponentBuilder.append(Ljava/lang/String;)L" + CHAT + "ComponentBuilder;", new int[]{0}),
            Map.entry(CHAT + "ComponentBuilder.append(Ljava/lang/String;L" + CHAT + "ComponentBuilder$FormatRetention;)L"
                    + CHAT + "ComponentBuilder;", new int[]{0}),
            Map.entry(CHAT + "hover/content/Text.<init>(Ljava/lang/String;)V", new int[]{0}),
            // The key shows when the client has no translation for it; string arguments become text components.
            Map.entry(CHAT + "TranslatableComponent.<init>(Ljava/lang/String;[Ljava/lang/Object;)V", new int[]{0, 1}),
            Map.entry(CHAT + "TranslatableComponent.<init>(L" + CHAT + "TranslationProvider;[Ljava/lang/Object;)V", new int[]{1}),
            Map.entry(CHAT + "TranslatableComponent.addWith(Ljava/lang/String;)V", new int[]{0}),
            Map.entry(CHAT + "TranslatableComponent.setTranslate(Ljava/lang/String;)V", new int[]{0}),
            Map.entry(CHAT + "TranslatableComponent.setFallback(Ljava/lang/String;)V", new int[]{0}),
            // An unknown key binding shows as its name.
            Map.entry(CHAT + "KeybindComponent.<init>(Ljava/lang/String;)V", new int[]{0}),
            Map.entry(CHAT + "KeybindComponent.setKeybind(Ljava/lang/String;)V", new int[]{0}),
            // A score component sent with a value shows that value.
            Map.entry(CHAT + "ScoreComponent.<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V", new int[]{2}),
            Map.entry(CHAT + "ScoreComponent.setValue(Ljava/lang/String;)V", new int[]{0}),
            // Builds a TranslatableComponent; string arguments become text components.
            Map.entry(CHAT + "TranslationProvider.asTranslatableComponent([Ljava/lang/Object;)L" + CHAT + "TranslatableComponent;",
                    new int[]{0}));

    private static final String LEGACY = "reads section-sign codes, hex colours included, into styled components";
    private static final String NOT_SHOWN = "not shown as component text";

    /** The API's other methods that take a string or an object, and why they show no raw text. */
    static final Map<String, String> NOT_TEXT = Map.ofEntries(
            Map.entry(CHAT + "TextComponent.fromLegacy(Ljava/lang/String;)", LEGACY),
            Map.entry(CHAT + "TextComponent.fromLegacy(Ljava/lang/String;Lnet/md_5/bungee/api/ChatColor;)", LEGACY),
            Map.entry(CHAT + "TextComponent.fromLegacyText(Ljava/lang/String;)", LEGACY),
            Map.entry(CHAT + "TextComponent.fromLegacyText(Ljava/lang/String;Lnet/md_5/bungee/api/ChatColor;)", LEGACY),
            Map.entry(CHAT + "ComponentBuilder.appendLegacy(Ljava/lang/String;)", LEGACY),
            Map.entry(CHAT + "BaseComponent.setFont(Ljava/lang/String;)", "a font's resource location; " + NOT_SHOWN),
            Map.entry(CHAT + "ComponentBuilder.font(Ljava/lang/String;)", "a font's resource location; " + NOT_SHOWN),
            Map.entry(CHAT + "ComponentStyle.setFont(Ljava/lang/String;)", "a font's resource location; " + NOT_SHOWN),
            Map.entry(CHAT + "ComponentStyle.<init>(Lnet/md_5/bungee/api/ChatColor;Ljava/awt/Color;Ljava/lang/String;"
                    + "Ljava/lang/Boolean;Ljava/lang/Boolean;Ljava/lang/Boolean;Ljava/lang/Boolean;Ljava/lang/Boolean;)",
                    "a font's resource location; " + NOT_SHOWN),
            Map.entry(CHAT + "ComponentStyleBuilder.font(Ljava/lang/String;)", "a font's resource location; " + NOT_SHOWN),
            Map.entry(CHAT + "BaseComponent.setInsertion(Ljava/lang/String;)", "put into the chat box on shift-click; " + NOT_SHOWN),
            Map.entry(CHAT + "ComponentBuilder.insertion(Ljava/lang/String;)", "put into the chat box on shift-click; " + NOT_SHOWN),
            Map.entry(CHAT + "BaseComponent$StringVisitor.append(Ljava/lang/String;)", "the API's own text output"),
            Map.entry(CHAT + "BaseComponent$LimitedStringVisitor.append(Ljava/lang/String;)", "the API's own text output"),
            Map.entry(CHAT + "BaseComponent$StringVisitor.append(Ljava/lang/Object;)", "the API's own text output"),
            Map.entry(CHAT + "ClickEvent.<init>(L" + CHAT + "ClickEvent$Action;Ljava/lang/String;)", "a command or URL run on click; " + NOT_SHOWN),
            Map.entry(CHAT + "ClickEventCustom.<init>(Ljava/lang/String;Ljava/lang/String;)", "an id and payload sent to the server; " + NOT_SHOWN),
            Map.entry(CHAT + "ItemTag.ofNbt(Ljava/lang/String;)", "item NBT for an item hover"),
            Map.entry(CHAT + "SelectorComponent.<init>(Ljava/lang/String;)", "an entity selector the client resolves"),
            Map.entry(CHAT + "SelectorComponent.<init>(Ljava/lang/String;L" + CHAT + "BaseComponent;)", "an entity selector the client resolves"),
            Map.entry(CHAT + "SelectorComponent.setSelector(Ljava/lang/String;)", "an entity selector the client resolves"),
            Map.entry(CHAT + "ScoreComponent.<init>(Ljava/lang/String;Ljava/lang/String;)", "a score holder and objective the client resolves"),
            Map.entry(CHAT + "ScoreComponent.setName(Ljava/lang/String;)", "a score holder the client resolves"),
            Map.entry(CHAT + "ScoreComponent.setObjective(Ljava/lang/String;)", "an objective the client resolves"),
            Map.entry(CHAT + "hover/content/Entity.setType(Ljava/lang/String;)", "an entity type id"),
            Map.entry(CHAT + "hover/content/Entity.setId(Ljava/lang/String;)", "an entity UUID"),
            Map.entry(CHAT + "hover/content/Entity.<init>(Ljava/lang/String;Ljava/lang/String;L" + CHAT + "BaseComponent;)",
                    "an entity type and UUID; the name is a component"),
            Map.entry(CHAT + "hover/content/Item.setId(Ljava/lang/String;)", "an item id"),
            Map.entry(CHAT + "hover/content/Item.<init>(Ljava/lang/String;IL" + CHAT + "ItemTag;)", "an item id"),
            Map.entry(CHAT + "objects/PlayerObject.<init>(Ljava/lang/String;)", "a player name for a head sprite"),
            Map.entry(CHAT + "objects/SpriteObject.<init>(Ljava/lang/String;Ljava/lang/String;)", "an atlas and sprite id"),
            Map.entry(CHAT + "objects/SpriteObject.setAtlas(Ljava/lang/String;)", "an atlas id"),
            Map.entry(CHAT + "objects/SpriteObject.setSprite(Ljava/lang/String;)", "a sprite id"),
            Map.entry(CHAT + "player/Profile.<init>(Ljava/lang/String;)", "a player profile name"),
            Map.entry(CHAT + "player/Profile.<init>(Ljava/lang/String;Ljava/util/UUID;[L" + CHAT + "player/Property;)", "a player profile name"),
            Map.entry(CHAT + "player/Profile.setName(Ljava/lang/String;)", "a player profile name"),
            Map.entry(CHAT + "player/Property.<init>(Ljava/lang/String;Ljava/lang/String;)", "a profile property"),
            Map.entry(CHAT + "player/Property.<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)", "a profile property"),
            Map.entry(CHAT + "player/Property.setName(Ljava/lang/String;)", "a profile property"),
            Map.entry(CHAT + "player/Property.setValue(Ljava/lang/String;)", "a profile property"),
            Map.entry(CHAT + "player/Property.setSignature(Ljava/lang/String;)", "a profile property"));

    /** One call that hands text to a component, where it is and whether what it hands over is known to be safe. */
    record Call(String site, String callee, int line, boolean safe) {
        @Override
        public String toString() {
            return site + " -> " + callee + " (line " + line + ")";
        }
    }

    private final Map<String, ClassNode> classes;
    private final Map<String, List<String>> supertypes = new HashMap<>();

    /** @param classes the classes to read, by internal name; their supertypes are looked up there or on the classpath */
    ChatTextCalls(Map<String, ClassNode> classes) {
        this.classes = classes;
    }

    /** Reads every class under the given folders. */
    static Map<String, ClassNode> read(List<Path> folders) throws IOException {
        Map<String, ClassNode> classes = new TreeMap<>();
        for (Path folder : folders) {
            try (Stream<Path> files = Files.walk(folder)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
                    ClassNode node = new ClassNode();
                    new ClassReader(Files.readAllBytes(file)).accept(node, 0);
                    classes.put(node.name, node);
                }
            }
        }
        return classes;
    }

    /** Every call in the classes that hands a string to a component, except inside the given classes. */
    List<Call> calls(Set<String> exempt) {
        List<Call> calls = new ArrayList<>();
        for (ClassNode node : classes.values()) {
            String outer = node.name.contains("$") ? node.name.substring(0, node.name.indexOf('$')) : node.name;
            if (exempt.contains(outer)) continue;
            for (MethodNode method : node.methods) calls.addAll(calls(node, method));
        }
        return calls;
    }

    private List<Call> calls(ClassNode node, MethodNode method) {
        List<Call> calls = new ArrayList<>();
        if (method.instructions.size() == 0) return calls;
        Frame<SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, method);
        } catch (AnalyzerException unreadable) {
            throw new IllegalStateException("Cannot analyze " + node.name + "." + method.name, unreadable);
        }
        int line = 0;
        for (int i = 0; i < method.instructions.size(); i++) {
            AbstractInsnNode instruction = method.instructions.get(i);
            if (instruction instanceof LineNumberNode number) line = number.line;
            if (instruction instanceof MethodInsnNode invoke) {
                String entry = entryPoint(invoke.owner, invoke.name, invoke.desc);
                if (entry == null) continue;
                Frame<SourceValue> frame = frames[i];
                // Unreachable code has no frame and runs never.
                if (frame == null) continue;
                int arguments = Type.getArgumentTypes(invoke.desc).length;
                boolean safe = true;
                for (int parameter : TEXT.get(entry)) {
                    SourceValue value = frame.getStack(frame.getStackSize() - arguments + parameter);
                    safe &= isSafeConstant(value, method, frames) || isEmptyArray(value, method, frames);
                }
                calls.add(new Call(site(node, method), label(entry), line, safe));
            } else if (instruction instanceof InvokeDynamicInsnNode dynamic) {
                for (Object argument : dynamic.bsmArgs)
                    if (argument instanceof Handle handle) {
                        String entry = entryPoint(handle.getOwner(), handle.getName(), handle.getDesc());
                        if (entry != null) calls.add(new Call(site(node, method), label(entry) + " as a method reference", line, false));
                    }
            }
        }
        return calls;
    }

    /** An array of length zero, as {@code new TranslatableComponent("key")} passes for its arguments. */
    private static boolean isEmptyArray(SourceValue value, MethodNode method, Frame<SourceValue>[] frames) {
        if (value.insns.isEmpty()) return false;
        for (AbstractInsnNode source : value.insns) {
            if (source.getOpcode() != Opcodes.ANEWARRAY) return false;
            Frame<SourceValue> frame = frames[method.instructions.indexOf(source)];
            if (frame == null) return false;
            SourceValue length = frame.getStack(frame.getStackSize() - 1);
            if (length.insns.size() != 1 || length.insns.iterator().next().getOpcode() != Opcodes.ICONST_0) return false;
        }
        return true;
    }

    private static boolean isSafeConstant(SourceValue value, MethodNode method, Frame<SourceValue>[] frames) {
        if (value.insns.isEmpty()) return false;
        for (AbstractInsnNode source : value.insns) {
            // (String) null: the cast passes on what it was given.
            if (source.getOpcode() == Opcodes.CHECKCAST) {
                Frame<SourceValue> frame = frames[method.instructions.indexOf(source)];
                if (frame != null && isSafeConstant(frame.getStack(frame.getStackSize() - 1), method, frames)) continue;
                return false;
            }
            if (source instanceof LdcInsnNode ldc && ldc.cst instanceof String text && text.indexOf(SECTION) < 0) continue;
            if (source instanceof InsnNode insn && insn.getOpcode() == Opcodes.ACONST_NULL) continue;
            return false;
        }
        return true;
    }

    /** The entry point this call reaches, by its declaring class or interface, or null. */
    String entryPoint(String owner, String name, String desc) {
        if (name.equals("<init>")) {
            String key = owner + "." + name + desc;
            return TEXT.containsKey(key) ? key : null;
        }
        java.util.ArrayDeque<String> pending = new java.util.ArrayDeque<>(List.of(owner));
        Set<String> seen = new java.util.HashSet<>();
        while (!pending.isEmpty()) {
            String type = pending.pop();
            if (!seen.add(type)) continue;
            String key = type + "." + name + desc;
            if (TEXT.containsKey(key)) return key;
            pending.addAll(supertypes(type));
        }
        return null;
    }

    /** The superclass and interfaces of a type, from the classes read or the classpath. */
    private List<String> supertypes(String type) {
        if (type.equals("java/lang/Object")) return List.of();
        return supertypes.computeIfAbsent(type, name -> {
            ClassNode known = classes.get(name);
            if (known == null) {
                try (InputStream in = ChatTextCalls.class.getClassLoader().getResourceAsStream(name + ".class")) {
                    if (in == null) return List.of();
                    known = new ClassNode();
                    new ClassReader(in).accept(known, ClassReader.SKIP_CODE);
                } catch (IOException unreadable) {
                    throw new UncheckedIOException(unreadable);
                }
            }
            List<String> types = new ArrayList<>();
            if (known.superName != null) types.add(known.superName);
            types.addAll(known.interfaces);
            return types;
        });
    }

    /**
     * Where a call is, stable across unrelated edits: the class without its package root, and the method by name. A
     * lambda counts as part of the method it is written in, and an anonymous class as {@code $anonymous}.
     */
    static String site(ClassNode node, MethodNode method) {
        String type = node.name.replaceFirst("^com/magmaguy/elitemobs/", "");
        type = ANONYMOUS.matcher(type).replaceAll(Matcher.quoteReplacement("$anonymous"));
        Matcher lambda = LAMBDA.matcher(method.name);
        String name = lambda.matches() ? lambda.group(1) + " (lambda)" : method.name;
        return type + "#" + name;
    }

    /** {@code TextComponent(String)}, {@code BaseComponent.addExtra(String)}. */
    static String label(String entry) {
        String owner = entry.substring(0, entry.indexOf('.'));
        String simple = owner.substring(owner.lastIndexOf('/') + 1);
        String name = entry.substring(entry.indexOf('.') + 1, entry.indexOf('('));
        StringBuilder parameters = new StringBuilder();
        for (Type type : Type.getArgumentTypes(entry.substring(entry.indexOf('('))))
            parameters.append(parameters.isEmpty() ? "" : ", ").append(type.getClassName().replaceAll(".*[.$]", ""));
        return (name.equals("<init>") ? simple : simple + "." + name) + "(" + parameters + ")";
    }
}
