package com.magmaguy.elitemobs.mobconstructor.custombosses;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The "[Click to track!]" line of a timed event names the boss since 10.9.24. A boss named with a
 * gradient, such as the Gold Tooth Goblin's green one, showed in red, blue and yellow letters: the name
 * was put into the component as text, where the client reads each digit of a hex colour as a colour code.
 */
class BossTrackingPromptTest {
    private static final UUID BOSS = UUID.fromString("0b1f6a52-7d0e-4c0e-9d53-0a5a2a4d9c11");
    /** "Gob" as {@code <gradient:#76EFC4:#00C96E:#0A7A44>} leaves it, one hex colour a letter. */
    private static final String NAME = hex("76EFC4") + "G" + hex("00C96E") + "o" + hex("0A7A44") + "b";
    private static final String MESSAGE = "§7[EM] §2[Click to track!] " + NAME + " §7(134 blocks, west)";

    private static String hex(String rrggbb) {
        StringBuilder code = new StringBuilder("§x");
        for (char digit : rrggbb.toCharArray()) code.append('§').append(digit);
        return code.toString();
    }

    private static List<TextComponent> leaves(BaseComponent... components) {
        List<TextComponent> leaves = new ArrayList<>();
        for (BaseComponent component : components) {
            if (component instanceof TextComponent text && !text.getText().isEmpty()) leaves.add(text);
            if (component.getExtra() != null) leaves.addAll(leaves(component.getExtra().toArray(new BaseComponent[0])));
        }
        return leaves;
    }

    private static TextComponent leaf(List<TextComponent> leaves, String text) {
        return leaves.stream().filter(leaf -> leaf.getText().equals(text)).findFirst()
                .orElseThrow(() -> new AssertionError("no piece reads \"" + text + "\""));
    }

    @Test
    void theBossNameKeepsItsGradient() {
        List<TextComponent> leaves = leaves(BossTrackingBar.trackingPrompt(MESSAGE, "Track the " + NAME, BOSS));

        assertEquals(ChatColor.of("#76EFC4"), leaf(leaves, "G").getColorRaw());
        assertEquals(ChatColor.of("#00C96E"), leaf(leaves, "o").getColorRaw());
        // The space after the name still wears the name's last colour.
        assertEquals(ChatColor.of("#0A7A44"), leaf(leaves, "b ").getColorRaw());
    }

    @Test
    void noColourCodeReachesTheClientAsText() {
        TextComponent prompt = BossTrackingBar.trackingPrompt(MESSAGE, "Track the " + NAME, BOSS);
        Text hover = (Text) prompt.getHoverEvent().getContents().get(0);
        List<TextComponent> all = new ArrayList<>(leaves(prompt));
        all.addAll(leaves((BaseComponent[]) hover.getValue()));

        for (TextComponent leaf : all)
            assertFalse(leaf.getText().contains("§"), "a colour code is left in \"" + leaf.getText() + "\"");
        assertEquals("[EM] [Click to track!] Gob (134 blocks, west)", prompt.toPlainText());
    }

    @Test
    void theRestOfTheLineKeepsItsColours() {
        List<TextComponent> leaves = leaves(BossTrackingBar.trackingPrompt(MESSAGE, "Track the " + NAME, BOSS));

        assertEquals(ChatColor.GRAY, leaf(leaves, "[EM] ").getColorRaw());
        assertEquals(ChatColor.DARK_GREEN, leaf(leaves, "[Click to track!] ").getColorRaw());
        assertEquals(ChatColor.GRAY, leaf(leaves, "(134 blocks, west)").getColorRaw());
    }

    @Test
    void theHoverTextShowsTheGradientToo() {
        TextComponent prompt = BossTrackingBar.trackingPrompt(MESSAGE, "Track the " + NAME, BOSS);

        assertEquals(HoverEvent.Action.SHOW_TEXT, prompt.getHoverEvent().getAction());
        Text hover = (Text) prompt.getHoverEvent().getContents().get(0);
        List<TextComponent> leaves = leaves((BaseComponent[]) hover.getValue());
        assertEquals("Track the Gob", BaseComponent.toPlainText((BaseComponent[]) hover.getValue()));
        assertEquals(ChatColor.of("#76EFC4"), leaf(leaves, "G").getColorRaw());
    }

    /** Sent as a list, a hover's first piece would be the parent of the rest and lend them its colour. */
    @Test
    void theHoverIsOneNeutralComponent() {
        TextComponent prompt = BossTrackingBar.trackingPrompt(MESSAGE, "§c§lTrack§r the " + NAME, BOSS);

        BaseComponent[] hover = (BaseComponent[]) ((Text) prompt.getHoverEvent().getContents().get(0)).getValue();
        assertEquals(1, hover.length);
        assertNull(hover[0].getColorRaw());
        assertNull(hover[0].isBoldRaw());
        assertEquals("Track the Gob", BaseComponent.toPlainText(hover));
    }

    @Test
    void clickingTracksThatBoss() {
        TextComponent prompt = BossTrackingBar.trackingPrompt(MESSAGE, "Track the " + NAME, BOSS);

        assertEquals(ClickEvent.Action.RUN_COMMAND, prompt.getClickEvent().getAction());
        assertEquals("/elitemobs track boss " + BOSS, prompt.getClickEvent().getValue());
    }
}
