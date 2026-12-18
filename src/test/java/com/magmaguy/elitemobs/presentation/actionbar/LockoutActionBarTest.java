package com.magmaguy.elitemobs.presentation.actionbar;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lockout subtitles are configurable coloured text. A gradient in them must reach the client as colours,
 * not as codes in a component's text, which the client reads digit by digit.
 */
class LockoutActionBarTest {
    private static final String GRADIENT = "§x§7§6§E§F§C§4Lock§x§0§A§7§A§4§4out!";

    private final List<BaseComponent[]> actionBars = new ArrayList<>();
    private Player player;

    @BeforeEach
    void setUp() {
        UUID playerId = UUID.fromString("0f6c1a52-5d0e-4d1a-9b4f-3f0c1c2a7e11");
        Player.Spigot spigot = new Player.Spigot() {
            @Override
            public void sendMessage(ChatMessageType position, BaseComponent component) {
                if (position == ChatMessageType.ACTION_BAR) actionBars.add(new BaseComponent[]{component});
            }

            @Override
            public void sendMessage(ChatMessageType position, BaseComponent... components) {
                if (position == ChatMessageType.ACTION_BAR) actionBars.add(components);
            }
        };
        player = proxy(Player.class, (proxy, method, arguments) -> switch (method.getName()) {
            case "getUniqueId" -> playerId;
            case "isOnline" -> true;
            case "spigot" -> spigot;
            default -> defaultValue(method.getReturnType());
        });
        BukkitTask task = proxy(BukkitTask.class, (proxy, method, arguments) -> defaultValue(method.getReturnType()));
        BukkitScheduler scheduler = proxy(BukkitScheduler.class, (proxy, method, arguments) ->
                method.getName().startsWith("runTask") ? task : defaultValue(method.getReturnType()));
        PluginManager pluginManager = proxy(PluginManager.class, (proxy, method, arguments) -> defaultValue(method.getReturnType()));
        Server server = proxy(Server.class, (proxy, method, arguments) -> switch (method.getName()) {
            case "getLogger" -> Logger.getLogger(LockoutActionBarTest.class.getName());
            case "getName" -> "EliteMobs lockout test";
            case "getVersion", "getBukkitVersion" -> "test";
            case "getScheduler" -> scheduler;
            case "getPluginManager" -> pluginManager;
            case "getPlayer" -> player;
            case "isPrimaryThread" -> true;
            default -> defaultValue(method.getReturnType());
        });
        Bukkit.setServer(server);
        ActionBarCompositor.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        ActionBarCompositor.shutdown();
        Field server = Bukkit.class.getDeclaredField("server");
        server.setAccessible(true);
        server.set(null, null);
    }

    @Test
    void aGradientLockoutSubtitleReachesTheClientAsColours() {
        ActionBarCompositor.show(player, ActionBarCompositor.Source.LOCKOUT, GRADIENT);

        assertEquals(1, actionBars.size());
        List<BaseComponent> pieces = new ArrayList<>();
        for (BaseComponent component : actionBars.get(0)) collect(component, pieces);
        for (BaseComponent piece : pieces)
            if (piece instanceof TextComponent text)
                assertFalse(text.getText().contains("§"), "a colour code is left for the client: " + text.getText());
        assertTrue(pieces.stream().anyMatch(piece -> ChatColor.of("#76EFC4").equals(piece.getColorRaw())));
        assertTrue(pieces.stream().anyMatch(piece -> ChatColor.of("#0A7A44").equals(piece.getColorRaw())));
        assertEquals("Lockout!", BaseComponent.toPlainText(actionBars.get(0)));
    }

    /** On the combat HUD the lockout text sits in the feedback slot, in its font and with its shadow. */
    @Test
    void aGradientInHudFeedbackKeepsItsColoursAndTheFeedbackFont() {
        BaseComponent[] feedback = CombatHudFeedback.components(GRADIENT);

        for (BaseComponent piece : feedback) {
            assertFalse(((TextComponent) piece).getText().contains("§"));
            assertEquals("elitemobs:combat_hud_feedback", piece.getFontRaw());
        }
        assertEquals(ChatColor.of("#76EFC4"), feedback[0].getColorRaw());
        assertEquals(ChatColor.of("#0A7A44"), feedback[1].getColorRaw());
    }

    private static void collect(BaseComponent component, List<BaseComponent> into) {
        into.add(component);
        if (component.getExtra() != null) for (BaseComponent child : component.getExtra()) collect(child, into);
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static Object defaultValue(Class<?> type) {
        if (type == void.class || !type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        if (type == char.class) return '\0';
        throw new IllegalArgumentException("Unsupported primitive " + type.getName());
    }
}
