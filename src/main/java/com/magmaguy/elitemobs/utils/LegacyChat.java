package com.magmaguy.elitemobs.utils;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.TranslatableComponent;
import net.md_5.bungee.api.chat.hover.content.Content;
import net.md_5.bungee.api.chat.hover.content.Text;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Turns text carrying colour codes into chat components.
 *
 * <p>EliteMobs keeps names and messages as text with section-sign colour codes, and a gradient or hex
 * colour in them is the six-digit form {@code §x§R§R§G§G§B§B}. {@code Player#sendMessage(String)} and item
 * names and lore are converted by the server, which knows that form. A chat component is not: its text
 * reaches the client as written, and the client reads only the sixteen colour codes there. It takes each
 * hex digit for a code of its own and shows the last, so a green gradient comes out in red, blue and
 * yellow letters.
 *
 * <p>So a component is never built from such text directly. {@link #component} and {@link #components}
 * build it, with every code turned into a colour or format on a piece of its own, read the way the client
 * reads the sixteen codes: a colour ends bold, italics and the rest, and a reset goes back to what the
 * text inherits. {@link #expand} does the same to a tree that already exists. {@code
 * RawChatComponentGuardTest} fails the build when new code hands text to a component any other way.
 */
public final class LegacyChat {
    private static final char CODE = '§';

    private LegacyChat() {
    }

    /** One component holding {@code legacy}, for a click or hover event to sit on. */
    public static TextComponent component(String legacy) {
        TextComponent wrapper = new TextComponent();
        for (BaseComponent part : components(legacy)) wrapper.addExtra(part);
        return wrapper;
    }

    /**
     * A hover text showing {@code legacy}. It holds one neutral component with the pieces inside: a hover
     * sent as a list of pieces is read with the first piece as the parent of the rest, so a reset after a
     * coloured first piece would take that piece's colour.
     */
    public static Text hoverText(String legacy) {
        return new Text(new BaseComponent[]{component(legacy)});
    }

    /** {@code legacy} cut where its codes change the style. Always at least one component. */
    public static BaseComponent[] components(String legacy) {
        List<BaseComponent> parts = new ArrayList<>();
        if (legacy != null) {
            Style style = new Style();
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < legacy.length(); i++) {
                char character = legacy.charAt(i);
                if (character != CODE) {
                    text.append(character);
                    continue;
                }
                // The client drops the sign and the character after it, known code or not.
                if (i + 1 >= legacy.length()) break;
                char code = Character.toLowerCase(legacy.charAt(++i));
                ChatColor hex = code == 'x' ? hexAt(legacy, i + 1) : null;
                if (code == 'x' && hex == null) continue;
                ChatColor format = hex != null ? hex : ChatColor.getByChar(code);
                if (format == null) continue;
                flush(parts, text, style);
                if (hex != null) i += 12;
                style.apply(format, code);
            }
            flush(parts, text, style);
        }
        if (parts.isEmpty()) parts.add(new TextComponent(""));
        return parts.toArray(new BaseComponent[0]);
    }

    /**
     * Rewrites every text in the tree that still carries codes so none is left for the client to read. It
     * reaches the children, the arguments of translated messages and show-text hovers, at any depth. A text
     * without codes is not touched. Each component is rewritten once, however many parents share it, and a
     * tree that loops back on itself ends.
     *
     * <p>Not reached: the translation key and fallback of a translated message, the separator of a selector,
     * and the item and entity hovers (an entity hover's name included).
     *
     * @return {@code component}, changed in place
     */
    public static <T extends BaseComponent> T expand(T component) {
        if (component == null) return null;
        Set<BaseComponent> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<BaseComponent> pending = new ArrayDeque<>();
        pending.push(component);
        while (!pending.isEmpty()) {
            BaseComponent next = pending.pop();
            if (seen.add(next)) expandOne(next, pending);
        }
        return component;
    }

    /** Rewrites {@code component}'s own text and hover, and queues what it holds for the same. */
    private static void expandOne(BaseComponent component, Deque<BaseComponent> pending) {
        List<BaseComponent> children = component.getExtra() == null ? new ArrayList<>() : new ArrayList<>(component.getExtra());
        children.forEach(pending::push);
        if (component instanceof TranslatableComponent translatable && translatable.getWith() != null)
            translatable.getWith().forEach(pending::push);
        if (component instanceof TextComponent text && hasCodes(text.getText())) {
            // The pieces go ahead of the children it had, where the text was read. They inherit the
            // component's own style, as its text did.
            List<BaseComponent> extras = new ArrayList<>(List.of(components(text.getText())));
            extras.addAll(children);
            text.setText("");
            text.setExtra(extras);
        }
        HoverEvent hover = component.getHoverEvent();
        if (hover != null && hover.getAction() == HoverEvent.Action.SHOW_TEXT) {
            List<Content> contents = new ArrayList<>();
            boolean changed = false;
            for (Content content : hover.getContents()) {
                if (content instanceof Text shown && shown.getValue() instanceof String string && hasCodes(string)) {
                    contents.add(hoverText(string));
                    changed = true;
                } else if (content instanceof Text shown && shown.getValue() instanceof BaseComponent[] shownComponents) {
                    for (BaseComponent shownComponent : shownComponents) pending.push(shownComponent);
                    if (shownComponents.length > 1) {
                        // Side by side in one neutral component, as hoverText makes it, not the first as the parent.
                        TextComponent wrapper = new TextComponent();
                        for (BaseComponent shownComponent : shownComponents) wrapper.addExtra(shownComponent);
                        contents.add(new Text(new BaseComponent[]{wrapper}));
                        changed = true;
                    } else contents.add(content);
                } else contents.add(content);
            }
            if (changed) component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, contents));
        }
    }

    private static boolean hasCodes(String text) {
        return text != null && text.indexOf(CODE) >= 0;
    }

    /** The colour of the six {@code §digit} pairs starting at {@code from}, or null when they are not there. */
    private static ChatColor hexAt(String legacy, int from) {
        if (from + 12 > legacy.length()) return null;
        StringBuilder hex = new StringBuilder("#");
        for (int i = from; i < from + 12; i += 2) {
            if (legacy.charAt(i) != CODE || Character.digit(legacy.charAt(i + 1), 16) < 0) return null;
            hex.append(legacy.charAt(i + 1));
        }
        return ChatColor.of(hex.toString());
    }

    private static void flush(List<BaseComponent> parts, StringBuilder text, Style style) {
        if (text.isEmpty()) return;
        TextComponent part = new TextComponent(text.toString());
        text.setLength(0);
        part.setColor(style.color);
        part.setBold(style.bold);
        part.setItalic(style.italic);
        part.setUnderlined(style.underlined);
        part.setStrikethrough(style.strikethrough);
        part.setObfuscated(style.obfuscated);
        parts.add(part);
    }

    /** What the codes read so far amount to. Null means inherited, as in a component. */
    private static final class Style {
        private ChatColor color;
        private Boolean bold, italic, underlined, strikethrough, obfuscated;

        private void apply(ChatColor format, char code) {
            switch (code) {
                case 'k' -> obfuscated = true;
                case 'l' -> bold = true;
                case 'm' -> strikethrough = true;
                case 'n' -> underlined = true;
                case 'o' -> italic = true;
                case 'r' -> {
                    color = null;
                    bold = italic = underlined = strikethrough = obfuscated = null;
                }
                default -> {
                    color = format;
                    bold = italic = underlined = strikethrough = obfuscated = false;
                }
            }
        }
    }
}
