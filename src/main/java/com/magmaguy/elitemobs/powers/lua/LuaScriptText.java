package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import com.magmaguy.magmacore.util.Logger;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaValue;
import com.magmaguy.magmacore.shaded.luaj.vm2.ast.*;
import com.magmaguy.magmacore.shaded.luaj.vm2.parser.LuaParser;
import com.magmaguy.magmacore.shaded.luaj.vm2.parser.LuaParserConstants;
import com.magmaguy.magmacore.shaded.luaj.vm2.parser.ParseException;
import com.magmaguy.magmacore.shaded.luaj.vm2.parser.TokenMgrError;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Translates the player-facing text of a Lua power, NPC or enchantment script before it compiles.
 * <p>
 * Content packages write their lines as string literals, and an import overwrites the .lua file, so a translation
 * cannot live in the file. Each literal that reaches a text call is instead looked up with
 * {@link TranslationsConfig#translateText(String)} and replaced in the source by its translation; the script then runs
 * exactly as written.
 * <p>
 * A literal counts as text when it reaches the message argument of {@code send_message}, {@code show_action_bar} or
 * {@code show_boss_bar}, or the title and subtitle of {@code show_title}: directly, through {@code ..}, as a value of
 * {@code and}/{@code or}, through a local only ever assigned that literal ({@code PREFIX .. "line"}), or through the
 * locals, helper parameters, tables and helper results {@link LuaScriptTextFlow} follows ({@code say(c, "line")},
 * {@code LINES[i]}, {@code CFG.PREFIX}). Text built at run time stays English, and so does a file LuaJ's parser cannot
 * read: it rejects {@code \'} inside a single-quoted string, which the compiler accepts. The English comes from the
 * literal's UTF-8 source, since the parser's own value drops characters outside Latin-1.
 */
public final class LuaScriptText {

    // Dynamic dialogue selected by game logic may be beyond the conservative flow analysis.
    // Authors mark a display-only literal with a trailing Lua block comment, e.g. "Hello"--[[translate]].
    private static final String MARKER = "--[[translate]]";
    /** The conversions LuaJ's string.format accepts; any other letter after a percent sign is an error there. */
    private static final String LUA_CONVERSIONS = "cdiouxXeEfgGqs";
    private static final String LUA_FLAGS = "-+ #0";
    /** What LuaJ reads after a percent sign before the conversion letter: flags, width, a dot and precision. */
    private static final String CONTINUES_CONVERSION = LUA_FLAGS + "0123456789.";

    private static final Map<String, Integer> TEXT_ARGUMENTS = Map.of(
            "send_message", 1,
            "show_action_bar", 1,
            "show_boss_bar", 1,
            "show_title", 2);

    private LuaScriptText() {
    }

    public static String translate(String source, String fileName) {
        if (TranslationsConfig.isEnglish()) return source;
        return translate(source, fileName, TranslationsConfig::translateText);
    }

    /** {@link #translate(String, String)} with the lookup given, for tests. */
    static String translate(String source, String fileName, java.util.function.UnaryOperator<String> translator) {
        List<Integer> lineStarts = new ArrayList<>();
        for (int start = 0; ; start = source.indexOf('\n', start) + 1) {
            lineStarts.add(start);
            int end = source.indexOf('\n', start);
            // LuaJ stores columns as shorts.
            if ((end < 0 ? source.length() : end) - start >= Short.MAX_VALUE) return source;
            if (end < 0) break;
        }
        Collection<Exp.Constant> literals;
        FormatUses formats;
        try {
            Chunk chunk = new LuaParser(new StringReader(source)).Chunk();
            chunk.accept(new NameResolver());
            LuaScriptTextFlow flow = new LuaScriptTextFlow(chunk, TEXT_ARGUMENTS);
            literals = findTextLiterals(source, chunk, flow);
            formats = new FormatUses(flow);
            chunk.accept(formats);
        } catch (ParseException | TokenMgrError | RuntimeException unreadable) {
            Logger.warn("Could not read the text of Lua script " + fileName + " for translation (" + unreadable.getMessage()
                    + "); it stays in English.");
            return source;
        } catch (StackOverflowError tooDeep) {
            // Translation must never stop a power from loading: an Error here escapes every caller's catch.
            Logger.warn("Lua script " + fileName + " is too deeply nested to read its text for translation; it stays in English.");
            return source;
        }

        Map<String, String> translations = new HashMap<>();
        TreeMap<Integer, Replacement> replacements = new TreeMap<>();
        for (Exp.Constant literal : literals) {
            Placement placement = place(source, lineStarts, literal);
            String english = placement != null ? placement.english() : literal.value.tojstring();
            String translated = translations.computeIfAbsent(english, translator);
            // A literal passed without parentheses, f"text", carries no position and stays English.
            if (translated.equals(english) || literal.beginLine <= 0) continue;
            if (!compatibleText(english, translated, formats.mayBeFormatString(literal))) {
                Logger.warn("Skipping translated Lua text with changed placeholders in " + fileName + ".");
                continue;
            }
            if (placement == null) {
                Logger.warn("Could not place translated text in Lua script " + fileName + "; it stays in English.");
                return source;
            }
            replacements.put(placement.start(), new Replacement(placement.end(), quote(translated)));
        }

        StringBuilder translatedSource = new StringBuilder(source);
        for (Map.Entry<Integer, Replacement> replacement : replacements.descendingMap().entrySet())
            translatedSource.replace(replacement.getKey(), replacement.getValue().end(), replacement.getValue().literal());
        return translatedSource.toString();
    }

    /**
     * Where the literal sits in the source and the text it holds, or null when its span cannot be confirmed as exactly
     * that one literal, so a replacement can only ever cover it.
     * <p>
     * LuaJ's parser keeps only the low byte of each character of a string, so its value loses anything outside
     * Latin-1 (an em dash becomes a control character). The compiler reads the source as UTF-8, so the text is read
     * again from the literal's UTF-8 bytes, one character per byte, which the parser keeps whole.
     */
    private static Placement place(String source, List<Integer> lineStarts, Exp.Constant literal) {
        int start = offset(source, lineStarts, literal.beginLine, literal.beginColumn);
        int last = offset(source, lineStarts, literal.endLine, literal.endColumn);
        // LuaJ starts a local's initial value at the token before it, the = or the , of the assignment.
        while (start >= 0 && start < last && "'\"[".indexOf(source.charAt(start)) < 0) start++;
        if (start < 0 || last <= start) return null;
        String text = source.substring(start, last + 1);
        LuaValue parsed = parseLiteral(text);
        if (parsed == null || !parsed.raweq(literal.value)) return null;
        LuaValue value = parseLiteral(new String(text.getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1));
        return value == null ? null : new Placement(start, last + 1, value.tojstring());
    }

    /** The value of the text when it is exactly one string literal, or null. */
    private static LuaValue parseLiteral(String text) {
        try {
            LuaParser parser = new LuaParser(new StringReader(text));
            LuaValue value = parser.Str();
            return parser.getNextToken().kind == LuaParserConstants.EOF ? value : null;
        } catch (ParseException | TokenMgrError | RuntimeException notALiteral) {
            return null;
        }
    }

    /** The index of the character LuaJ reports at this line and column, or -1. LuaJ counts a tab as one column. */
    private static int offset(String source, List<Integer> lineStarts, int line, int column) {
        if (line < 1 || line > lineStarts.size() || column < 1) return -1;
        int start = lineStarts.get(line - 1);
        int end = source.indexOf('\n', start);
        int index = start + column - 1;
        return index < (end < 0 ? source.length() : end) ? index : -1;
    }

    private static Collection<Exp.Constant> findTextLiterals(String source, Chunk chunk, LuaScriptTextFlow flow) {
        Collection<Exp.Constant> literals = flow.literals();
        if (!source.contains(MARKER)) return literals;
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < source.length(); i++) if (source.charAt(i) == '\n') starts.add(i + 1);
        chunk.accept(new Visitor() {
            @Override
            public void visit(Exp.Constant literal) {
                if (!literal.value.isstring()) return;
                int last = offset(source, starts, literal.endLine, literal.endColumn);
                if (last >= 0 && source.startsWith(MARKER, last + 1) && place(source, starts, literal) != null)
                    literals.add(literal);
            }
        });
        return literals;
    }

    /**
     * Whether a translation can stand in for the English. The {@code {g}} and {@code {p}} tokens must be kept. A
     * literal that is, or may be, the format string of {@code string.format} must also keep its conversions, the
     * way LuaJ reads them: a conversion LuaJ finds in the translation and not in the English asks for an argument the
     * script does not pass, and throws. Anywhere else a percent sign is text ("10% harder", "50 % de dégâts") and
     * is not checked, and so is English that LuaJ cannot use as a format string ({@link #canBeFormatString}).
     */
    static boolean compatibleText(String english, String translated, boolean formatString) {
        for (String token : List.of("{g}", "{p}"))
            if (english.split(java.util.regex.Pattern.quote(token), -1).length
                    != translated.split(java.util.regex.Pattern.quote(token), -1).length) return false;
        return !formatString || !canBeFormatString(english)
                || luaFormatConversions(english).equals(luaFormatConversions(translated));
    }

    /**
     * Whether LuaJ can format with this text, whole or as a piece of a joined format string, without throwing. A
     * conversion LuaJ rejects ("25% less damage" reads as {@code % l}) throws whatever the arguments, so such text
     * never works as a format string and its percent signs are text. A piece can end in the middle of a conversion
     * ({@code "%5" .. "d"}), and its first characters can end the conversion of the piece before it, moving every
     * percent sign after them ({@code "50%" .. "% less"}). So only a rejected conversion past the text's first
     * character that cannot continue a conversion counts, and one cut off by the end does not.
     */
    static boolean canBeFormatString(String text) {
        int first = text.indexOf('%');
        if (first < 0) return true;
        if (text.substring(0, first).chars().allMatch(character -> CONTINUES_CONVERSION.indexOf(character) >= 0))
            return true;
        // Any conversion still open at the end closes on the "s"; one already rejected stays rejected.
        return luaFormatConversions(text + "s").stream().noneMatch(conversion -> conversion.endsWith("!"));
    }

    /**
     * The conversions LuaJ's {@code string.format} reads in {@code format}, in order, each as written ({@code %%} and
     * {@code %-5.2f} alike). It follows {@code StringLib.format} and {@code StringLib.FormatDesc}: after a percent
     * sign, {@code %} is a literal percent; otherwise any of the flags {@code - + space # 0}, at most two width
     * digits, a dot and at most two precision digits, then the conversion. A letter LuaJ does not accept, a third
     * digit or a fifth flag is an error there, and is listed with a trailing {@code !} so it never matches a valid
     * one. A percent sign that ends the text is listed as a bare {@code %}: LuaJ drops it when the text is the whole
     * format string, but a script can join the text to more ({@code fmt .. " damage"}), and then it starts a
     * conversion with the letters that follow. LuaJ reads bytes, so a character outside ASCII is never a flag, digit
     * or conversion.
     */
    static List<String> luaFormatConversions(String format) {
        List<String> conversions = new ArrayList<>();
        int length = format.length();
        int i = 0;
        while (i < length) {
            if (format.charAt(i++) != '%') continue;
            if (i >= length) {
                conversions.add("%");
                break;
            }
            if (format.charAt(i) == '%') {
                conversions.add("%%");
                i++;
                continue;
            }
            int start = i;
            int[] at = {i};
            int character;
            do character = next(format, at); while (character != 0 && LUA_FLAGS.indexOf(character) >= 0);
            boolean valid = at[0] - start <= 5;
            if (isAsciiDigit(character)) {
                character = next(format, at);
                if (isAsciiDigit(character)) character = next(format, at);
            }
            if (character == '.') {
                character = next(format, at);
                if (isAsciiDigit(character)) {
                    character = next(format, at);
                    if (isAsciiDigit(character)) character = next(format, at);
                }
            }
            if (isAsciiDigit(character)) valid = false;
            if (character == 0 || character > 0x7f || LUA_CONVERSIONS.indexOf(character) < 0) valid = false;
            i = at[0];
            conversions.add(format.substring(start - 1, i) + (valid ? "" : "!"));
        }
        return conversions;
    }

    /** The next character, or 0 past the end, as LuaJ reads it. */
    private static int next(String text, int[] at) {
        return at[0] < text.length() ? text.charAt(at[0]++) : 0;
    }

    private static boolean isAsciiDigit(int character) {
        return character >= '0' && character <= '9';
    }

    /**
     * Which literals a script uses as a {@code string.format} format string. A literal is one when it is the first
     * argument of a call to a field named {@code format} ({@code string.format("%s wins", name)}) or the receiver of a
     * {@code :format} call ({@code ("%s wins"):format(name)}), or when it is one of the literals that the local, table
     * entry or table field there can hold ({@code string.format(TAUNTS[i], name)}), as
     * {@link LuaScriptTextFlow#possibleLiterals} finds them. When a format call takes its format string from anything
     * that cannot be followed (a parameter, a helper's result, a concatenation, a table the script hands on), or the
     * format function or the string library is handled as a value, any literal in the script may end up as that
     * format string, so every literal is treated as one.
     */
    static final class FormatUses extends Visitor {
        private final LuaScriptTextFlow flow;
        private final Set<Exp.Constant> formatLiterals = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Set<Object> callees = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Set<Object> qualified = Collections.newSetFromMap(new IdentityHashMap<>());
        private boolean unknownFormatString;

        FormatUses(LuaScriptTextFlow flow) {
            this.flow = flow;
        }

        boolean mayBeFormatString(Exp.Constant literal) {
            return unknownFormatString || formatLiterals.contains(literal);
        }

        @Override
        public void visit(Exp.FuncCall call) {
            if (isFormatFunction(call.lhs)) {
                callees.add(call.lhs);
                formatString(call.args.exps == null || call.args.exps.isEmpty() ? null : (Exp) call.args.exps.getFirst());
            }
            super.visit(call);
        }

        @Override
        public void visit(Exp.MethodCall call) {
            if ("format".equals(call.name)) formatString(call.lhs);
            super.visit(call);
        }

        @Override
        public void visit(Exp.FieldExp field) {
            if ("format".equals(field.name.name) && !callees.contains(field)) unknownFormatString = true;
            qualified.add(field.lhs);
            super.visit(field);
        }

        @Override
        public void visit(Exp.IndexExp index) {
            boolean constantKey = index.exp instanceof Exp.Constant;
            if (isFormatKey(index.exp) && !callees.contains(index)) unknownFormatString = true;
            // string[k]: k may be "format".
            if (!constantKey && isStringLibrary(index.lhs)) unknownFormatString = true;
            if (constantKey) {
                qualified.add(index.lhs);
                callees.add(index.exp);
            }
            super.visit(index);
        }

        @Override
        public void visit(Exp.NameExp name) {
            // The string library passed or stored as a value: its format may be called under another name.
            if (isStringLibrary(name) && !qualified.contains(name)) unknownFormatString = true;
            super.visit(name);
        }

        @Override
        public void visit(Exp.Constant constant) {
            // "format" anywhere but as the key of string["format"]: a computed or passed name for the function.
            if (isFormatKey(constant) && !callees.contains(constant)) unknownFormatString = true;
            super.visit(constant);
        }

        private void formatString(Exp exp) {
            while (exp instanceof Exp.ParensExp parens) exp = parens.exp;
            if (exp == null) return;
            if (exp instanceof Exp.Constant constant && constant.value.isstring() && !constant.value.isnumber()) {
                formatLiterals.add(constant);
                return;
            }
            Set<Exp.Constant> sources = flow.possibleLiterals(exp);
            if (sources == null) unknownFormatString = true;
            else formatLiterals.addAll(sources);
        }

        private static boolean isFormatFunction(Exp.PrimaryExp callee) {
            return callee instanceof Exp.FieldExp field && "format".equals(field.name.name)
                    || callee instanceof Exp.IndexExp index && isFormatKey(index.exp);
        }

        private static boolean isFormatKey(Exp key) {
            return key instanceof Exp.Constant constant && constant.value.isstring() && !constant.value.isnumber()
                    && "format".equals(constant.value.tojstring());
        }

        private static boolean isStringLibrary(Exp exp) {
            return exp instanceof Exp.NameExp name && "string".equals(name.name.name)
                    && (name.name.variable == null || !name.name.variable.isLocal());
        }
    }

    private static String quote(String text) {
        StringBuilder literal = new StringBuilder(text.length() + 2).append('"');
        for (char character : text.toCharArray()) {
            switch (character) {
                case '\\' -> literal.append("\\\\");
                case '"' -> literal.append("\\\"");
                case '\n' -> literal.append("\\n");
                case '\r' -> literal.append("\\r");
                default -> {
                    if (character < 0x20 || character == 0x7f) literal.append(String.format("\\%03d", (int) character));
                    else literal.append(character);
                }
            }
        }
        return literal.append('"').toString();
    }

    private record Placement(int start, int end, String english) {
    }

    private record Replacement(int end, String literal) {
    }
}
