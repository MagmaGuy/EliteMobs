package com.magmaguy.elitemobs.utils;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Content;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A chat component's text is drawn by the client, which reads the sixteen colour codes in it but not
 * the hex form ({@code §x§R§R§G§G§B§B}): it takes each hex digit for a colour code of its own and shows
 * the last one, so a green gradient came out red, blue and yellow.
 */
class LegacyChatTest {
    private static final String GRAY = "§7", DARK_GREEN = "§2", RED = "§c", BOLD = "§l", RESET = "§r";

    static String hex(String rrggbb) {
        StringBuilder code = new StringBuilder("§x");
        for (char digit : rrggbb.toCharArray()) code.append('§').append(digit);
        return code.toString();
    }

    private static List<BaseComponent> parts(String legacy) {
        return List.of(LegacyChat.components(legacy));
    }

    /** Every piece of text in the tree, hover texts included, in the order it is read. */
    static List<String> texts(BaseComponent component) {
        List<String> texts = new ArrayList<>();
        collect(component, texts);
        return texts;
    }

    private static void collect(BaseComponent component, List<String> texts) {
        if (component instanceof TextComponent text) texts.add(text.getText());
        if (component.getHoverEvent() != null)
            for (Content content : component.getHoverEvent().getContents())
                if (content instanceof Text hover) {
                    if (hover.getValue() instanceof BaseComponent[] components)
                        for (BaseComponent child : components) collect(child, texts);
                    else texts.add(String.valueOf(hover.getValue()));
                }
        if (component.getExtra() != null)
            for (BaseComponent child : component.getExtra()) collect(child, texts);
    }

    private static void assertNoCodeIsLeftForTheClient(BaseComponent component) {
        for (String text : texts(component))
            assertFalse(text.contains("§"), "a colour code is left in the text the client draws: " + text);
    }

    @Test
    void eachLetterOfAGradientKeepsItsOwnColour() {
        List<BaseComponent> parts = parts(GRAY + "[EM] " + DARK_GREEN + "[Click to track!] "
                + hex("76EFC4") + "G" + hex("3BDC99") + "o" + hex("0A7A44") + "n" + GRAY + " (134 blocks, west)");

        assertEquals(List.of("[EM] ", "[Click to track!] ", "G", "o", "n", " (134 blocks, west)"),
                parts.stream().map(part -> ((TextComponent) part).getText()).toList());
        assertEquals(ChatColor.GRAY, parts.get(0).getColorRaw());
        assertEquals(ChatColor.DARK_GREEN, parts.get(1).getColorRaw());
        assertEquals(ChatColor.of("#76EFC4"), parts.get(2).getColorRaw());
        assertEquals(ChatColor.of("#3BDC99"), parts.get(3).getColorRaw());
        assertEquals(ChatColor.of("#0A7A44"), parts.get(4).getColorRaw());
        assertEquals(ChatColor.GRAY, parts.get(5).getColorRaw());
    }

    @Test
    void upperCaseCodesReadTheSame() {
        List<BaseComponent> parts = parts("§X§F§F§A§5§0§0a§Cb");

        assertEquals(ChatColor.of("#FFA500"), parts.get(0).getColorRaw());
        assertEquals(ChatColor.RED, parts.get(1).getColorRaw());
    }

    /** As the client reads it: a colour code ends bold, italics and the rest. */
    @Test
    void aColourCodeTurnsFormattingOff() {
        List<BaseComponent> parts = parts(BOLD + "bold" + RED + "red");

        assertEquals(Boolean.TRUE, parts.get(0).isBoldRaw());
        assertNull(parts.get(0).getColorRaw());
        assertEquals(ChatColor.RED, parts.get(1).getColorRaw());
        assertEquals(Boolean.FALSE, parts.get(1).isBoldRaw());
    }

    /** As the client reads it: a reset goes back to the style of the component the text sat in. */
    @Test
    void aResetGoesBackToWhatTheTextInherits() {
        List<BaseComponent> parts = parts(RED + BOLD + "loud" + RESET + "plain");

        assertEquals(ChatColor.RED, parts.get(0).getColorRaw());
        assertEquals(Boolean.TRUE, parts.get(0).isBoldRaw());
        assertNull(parts.get(1).getColorRaw());
        assertNull(parts.get(1).isBoldRaw());
    }

    @Test
    void textWithoutCodesStaysInOnePiece() {
        List<BaseComponent> parts = parts("Gold Tooth Goblin: 134 blocks away!");

        assertEquals(1, parts.size());
        assertEquals("Gold Tooth Goblin: 134 blocks away!", ((TextComponent) parts.get(0)).getText());
        assertNull(parts.get(0).getColorRaw());
    }

    /** The client drops a code it does not know and a section sign with nothing after it. */
    @Test
    void codesTheClientDoesNotKnowAreDropped() {
        assertEquals(List.of("ab"), parts("a§zb§").stream().map(part -> ((TextComponent) part).getText()).toList());
        // A hex code cut short is not a colour: its sign and x go, and the digits read as the white they spell.
        List<BaseComponent> cutShort = parts("a§x§f§fb");
        assertEquals("ab", BaseComponent.toPlainText(cutShort.toArray(new BaseComponent[0])));
        assertEquals(ChatColor.WHITE, cutShort.get(1).getColorRaw());
    }

    @Test
    void nullAndEmptyTextGiveAnEmptyComponent() {
        assertEquals("", LegacyChat.component(null).toPlainText());
        assertEquals("", LegacyChat.component("").toPlainText());
    }

    @Test
    void aComponentReadsAsTheSameWords() {
        TextComponent component = LegacyChat.component(GRAY + "[EM] " + hex("76EFC4") + "G" + hex("0A7A44") + "o");

        assertEquals("[EM] Go", component.toPlainText());
        assertNoCodeIsLeftForTheClient(component);
    }

    @Test
    void expandingMovesCodedTextAheadOfTheChildrenItHad() {
        TextComponent page = new TextComponent(hex("76EFC4") + "Boss" + GRAY + ": ");
        page.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/elitemobs track boss x"));
        page.addExtra(new TextComponent(RED + "far away"));

        LegacyChat.expand(page);

        assertNoCodeIsLeftForTheClient(page);
        assertEquals("Boss: far away", page.toPlainText());
        assertEquals(List.of("", "Boss", ": ", "", "far away"), texts(page));
        assertEquals(ChatColor.of("#76EFC4"), page.getExtra().get(0).getColorRaw());
        assertEquals(ChatColor.RED, page.getExtra().get(2).getExtra().get(0).getColorRaw());
        assertEquals("/elitemobs track boss x", page.getClickEvent().getValue());
    }

    @Test
    void expandingReachesHoverTexts() {
        TextComponent fromString = new TextComponent("item");
        fromString.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(hex("76EFC4") + "Gold Tooth Hoe")));
        TextComponent fromComponents = new TextComponent("item");
        fromComponents.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new Text(new BaseComponent[]{new TextComponent(hex("76EFC4") + "Gold Tooth Hoe")})));

        for (TextComponent component : List.of(fromString, fromComponents)) {
            LegacyChat.expand(component);
            assertNoCodeIsLeftForTheClient(component);
            Text hover = (Text) component.getHoverEvent().getContents().get(0);
            BaseComponent first = ((BaseComponent[]) hover.getValue())[0];
            BaseComponent coloured = first.getColorRaw() != null ? first : first.getExtra().get(0);
            assertEquals(ChatColor.of("#76EFC4"), coloured.getColorRaw());
            assertEquals("Gold Tooth Hoe", BaseComponent.toPlainText((BaseComponent[]) hover.getValue()));
        }
    }

    /**
     * How vanilla reads a hover text that arrives as a list: the first element is the parent of the rest, so
     * the rest inherit its style.
     */
    private static BaseComponent readAsVanilla(Text hover) {
        BaseComponent[] list = (BaseComponent[]) hover.getValue();
        BaseComponent root = list[0].duplicate();
        for (int i = 1; i < list.length; i++) root.addExtra(list[i].duplicate());
        return root;
    }

    private static TextComponent piece(BaseComponent root, String text) {
        if (root instanceof TextComponent component && component.getText().equals(text)) return component;
        if (root.getExtra() != null)
            for (BaseComponent child : root.getExtra()) {
                TextComponent found = piece(child, text);
                if (found != null) return found;
            }
        return null;
    }

    /** A reset in a hover goes back to the hover's own plain style, not to the first piece's colour. */
    @Test
    void aResetInAHoverDoesNotInheritTheFirstPiece() {
        BaseComponent read = readAsVanilla(LegacyChat.hoverText(RED + BOLD + "Red" + RESET + "Plain"));

        assertEquals(ChatColor.RED, piece(read, "Red").getColor());
        assertTrue(piece(read, "Red").isBold());
        assertEquals(ChatColor.WHITE, piece(read, "Plain").getColor(), "the reset piece took the first piece's colour");
        assertFalse(piece(read, "Plain").isBold());
    }

    @Test
    void expandingAHoverStringGivesTheSameHoverText() {
        TextComponent component = new TextComponent("item");
        component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(RED + BOLD + "Red" + RESET + "Plain")));

        LegacyChat.expand(component);

        BaseComponent read = readAsVanilla((Text) component.getHoverEvent().getContents().get(0));
        assertEquals(ChatColor.RED, piece(read, "Red").getColor());
        assertEquals(ChatColor.WHITE, piece(read, "Plain").getColor());
        assertFalse(piece(read, "Plain").isBold());
    }

    /** A hover already given as several components reads them side by side, as the plugin meant them. */
    @Test
    void expandingAHoverListPutsItsPiecesSideBySide() {
        TextComponent red = new TextComponent("Red");
        red.setColor(ChatColor.RED);
        TextComponent component = new TextComponent("item");
        component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new Text(new BaseComponent[]{red, new TextComponent("Plain")})));

        LegacyChat.expand(component);

        BaseComponent read = readAsVanilla((Text) component.getHoverEvent().getContents().get(0));
        assertEquals(ChatColor.RED, piece(read, "Red").getColor());
        assertEquals(ChatColor.WHITE, piece(read, "Plain").getColor());
    }

    /**
     * A component reached through two parents is rewritten once. Thirty levels of two references to the same
     * child are a billion paths, but only thirty components.
     */
    @Test
    void aSharedComponentIsVisitedOnce() {
        TextComponent bottom = new TextComponent(RED + "deep");
        TextComponent top = bottom;
        for (int i = 0; i < 30; i++) {
            TextComponent parent = new TextComponent(GRAY + "level");
            parent.setExtra(new ArrayList<>(List.of(top, top)));
            top = parent;
        }
        TextComponent root = top;

        assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> LegacyChat.expand(root));

        assertEquals(List.of("", "deep"), texts(bottom));
        assertEquals(ChatColor.RED, bottom.getExtra().get(0).getColorRaw());
    }

    @Test
    void aCycleEnds() {
        TextComponent first = new TextComponent(RED + "first");
        TextComponent second = new TextComponent(GRAY + "second");
        first.setExtra(new ArrayList<>(List.of(second)));
        second.setExtra(new ArrayList<>(List.of(first)));

        assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> LegacyChat.expand(first));

        assertEquals("", first.getText());
        assertEquals("", second.getText());
        assertEquals(ChatColor.RED, first.getExtra().get(0).getColorRaw());
        assertSame(second, first.getExtra().get(1));
        assertEquals(ChatColor.GRAY, second.getExtra().get(0).getColorRaw());
        assertSame(first, second.getExtra().get(1));
    }

    @Test
    void aVeryDeepChainDoesNotOverflowTheStack() {
        TextComponent root = new TextComponent(RED + "top");
        TextComponent last = root;
        for (int i = 0; i < 100_000; i++) {
            TextComponent child = new TextComponent(GRAY + "x");
            last.setExtra(new ArrayList<>(List.of(child)));
            last = child;
        }

        LegacyChat.expand(root);

        assertEquals(ChatColor.GRAY, last.getExtra().get(0).getColorRaw());
        assertEquals("", last.getText());
    }

    /** The arguments of a translated message are drawn as text too. */
    @Test
    void expandingReachesTranslationArguments() {
        TextComponent argument = new TextComponent(hex("76EFC4") + "Gold Tooth Goblin");
        net.md_5.bungee.api.chat.TranslatableComponent death =
                new net.md_5.bungee.api.chat.TranslatableComponent("death.attack.mob", "Steve", argument);
        TextComponent message = new TextComponent();
        message.addExtra(death);

        LegacyChat.expand(message);

        assertNoCodeIsLeftForTheClient(argument);
        assertEquals(ChatColor.of("#76EFC4"), argument.getExtra().get(0).getColorRaw());
    }

    /** Components that are already right must come out untouched, whatever they hold. */
    @Test
    void expandingLeavesTextWithoutCodesAlone() {
        TextComponent page = new TextComponent("Stats\n");
        page.setColor(ChatColor.of("#76EFC4"));
        TextComponent child = new TextComponent("Health: 20");
        page.addExtra(child);

        assertSame(page, LegacyChat.expand(page));

        assertEquals("Stats\n", page.getText());
        assertEquals(1, page.getExtra().size());
        assertSame(child, page.getExtra().get(0));
    }

    /**
     * The status book pages now build their lines and hovers with {@link LegacyChat#component}. Once BookMaker has expanded the page, the book is the same JSON as with the raw line and
     * the ComponentBuilder hover the pages used to make, gradient and all.
     */
    @Test
    void aStatusPageLineBuiltWithLegacyChatIsTheBookPageItWas() {
        String text = "\u00a7x\u00a71\u00a72\u00a73\u00a74\u00a75\u00a76Gra\u00a7x\u00a7a\u00a7b\u00a7c\u00a7d\u00a7e\u00a7fdient \u00a7lbold\u00a7r plain\n";
        String hover = "\u00a76Click \u00a7x\u00a70\u00a70\u00a7f\u00a7f\u00a70\u00a70here";

        net.md_5.bungee.api.chat.TextComponent oldPage = new net.md_5.bungee.api.chat.TextComponent();
        net.md_5.bungee.api.chat.TextComponent oldLine = new net.md_5.bungee.api.chat.TextComponent(text);
        oldLine.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
                new net.md_5.bungee.api.chat.ComponentBuilder(hover).create()));
        oldLine.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.CHANGE_PAGE, "2"));
        oldPage.addExtra(oldLine);

        net.md_5.bungee.api.chat.TextComponent newPage = new net.md_5.bungee.api.chat.TextComponent();
        net.md_5.bungee.api.chat.TextComponent newLine = LegacyChat.component(text);
        newLine.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
                new net.md_5.bungee.api.chat.BaseComponent[]{LegacyChat.component(hover)}));
        newLine.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.CHANGE_PAGE, "2"));
        newPage.addExtra(newLine);

        assertEquals(net.md_5.bungee.chat.ComponentSerializer.toString(LegacyChat.expand(oldPage)),
                net.md_5.bungee.chat.ComponentSerializer.toString(LegacyChat.expand(newPage)));
    }
}
