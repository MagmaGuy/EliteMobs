package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.magmacore.shaded.luaj.vm2.LuaError;
import com.magmaguy.magmacore.shaded.luaj.vm2.lib.jse.JsePlatform;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A translated script line is used only when it keeps what the script needs from the English. Where the literal is
 * the format string of {@code string.format}, that is every conversion, read the way LuaJ reads them, since LuaJ
 * throws on a conversion it has no argument for. Anywhere else a percent sign is text, as in "10% harder".
 */
class LuaScriptTextFormatTest {

    @BeforeAll
    static void server() {
        // A rejected translation is logged through Bukkit's logger.
        MockBukkit.mock();
    }

    @AfterAll
    static void stop() {
        MockBukkit.unmock();
    }

    /** The line from class_trial_bannerlord.lua in the support ticket of 2026-12-18. */
    private static final String BANNER_LORD = "&6&lGRAND STANDARD!&r&f A Banner Lord carries an aura that rallies allies"
            + " and draws foes. For &e10 seconds&f my banner's light follows me: I hit &c10% harder&f, take &a10% less"
            + " damage&f and move faster. &eWeather it, then strike!";
    private static final String BANNER_LORD_ZH = "&6&l宏伟战旗！&r&f 旗帜领主拥有鼓舞盟友、吸引敌人的光环。在&e10秒&f内，"
            + "我的旗帜之光跟随着我：我的攻击提高&c10%&f，受到的伤害减少&a10%&f，并且移动更快。&e扛住它，然后反击！";

    private static String translate(String source, Map<String, String> translations) {
        return LuaScriptText.translate(source, "test.lua", english -> translations.getOrDefault(english, english));
    }

    @Test
    void theBannerLordLineIsTranslated() {
        String source = "context.player:send_message(\"" + BANNER_LORD + "\")\n";

        assertEquals("context.player:send_message(\"" + BANNER_LORD_ZH + "\")\n",
                translate(source, Map.of(BANNER_LORD, BANNER_LORD_ZH)));
    }

    @Test
    void aPercentSignInDisplayTextIsText() {
        String source = """
                context.player:send_message("Deals 50% damage")
                context.player:show_action_bar("10% chance, 20% of it, 5% extra, 30% faster")
                """;

        assertEquals("""
                context.player:send_message("造成50%伤害")
                context.player:show_action_bar("Inflige 10 % de chance, 20 % en plus, 5 % sur tout")
                """, translate(source, Map.of(
                "Deals 50% damage", "造成50%伤害",
                "10% chance, 20% of it, 5% extra, 30% faster", "Inflige 10 % de chance, 20 % en plus, 5 % sur tout")));
    }

    /** The reviewer's case: "% d" in the translation is a conversion to LuaJ, wanting a second argument. */
    @Test
    void aFormatStringKeepsItsConversions() {
        String source = "context.player:send_message(string.format(\"%s wins\"--[[translate]], name))\n";

        assertEquals(source, translate(source, Map.of("%s wins", "%s wins 10% damage")), "rejected, stays English");
        assertEquals(source.replace("\"%s wins\"", "\"%s 获胜\""), translate(source, Map.of("%s wins", "%s 获胜")));
        assertEquals(source, translate(source, Map.of("%s wins", "获胜")), "a dropped conversion");
        assertEquals(source, translate(source, Map.of("%s wins", "%d 获胜")), "a changed conversion");
    }

    @Test
    void theReceiverOfFormatIsAFormatString() {
        String source = "context.player:send_message((\"%d damage\"--[[translate]]):format(n))\n";

        assertEquals(source, translate(source, Map.of("%d damage", "%d 伤害，多 10% 伤害")));
        assertEquals(source.replace("\"%d damage\"", "\"%d 点伤害\""), translate(source, Map.of("%d damage", "%d 点伤害")));
    }

    @Test
    void aPercentInADisplayLiteralBesideAFormatCallIsText() {
        String source = """
                context.player:send_message(string.format("Hit for %d"--[[translate]], n))
                context.player:send_message("Deals 50% damage")
                """;

        assertEquals("""
                context.player:send_message(string.format("命中 %d"--[[translate]], n))
                context.player:send_message("造成50%伤害")
                """, translate(source, Map.of("Hit for %d", "命中 %d", "Deals 50% damage", "造成50%伤害")));
    }

    /** The format string is a local: any literal may be it, so every literal is checked as one. */
    @Test
    void aFormatStringThatIsNotALiteralMakesEveryLiteralStrict() {
        String source = """
                local fmt = "Hit for %d"--[[translate]]
                context.player:send_message(string.format(fmt, n))
                context.player:send_message("Deals 50% damage")
                """;

        String translated = translate(source, Map.of("Hit for %d", "命中 %d", "Deals 50% damage", "造成50%伤害"));

        assertTrue(translated.contains("\"命中 %d\""), translated);
        assertTrue(translated.contains("\"Deals 50% damage\""), "\"50% d\" may be a conversion here: " + translated);
        assertTrue(translate(source, Map.of("Deals 50% damage", "Deals 50% damage!")).contains("damage!"),
                "a translation with the same conversions is still used");
    }

    @Test
    void otherWaysToReachFormatMakeEveryLiteralStrict() {
        Map<String, String> chinese = Map.of("Deals 50% damage", "造成50%伤害");
        for (String reach : List.of(
                "local f = string.format",
                "local s = string",
                "local f = string[\"format\"]",
                "local f = string[key]",
                "context.player:send_message(string.format(LINES[1], 2))",
                "context.player:send_message(string.format(\"a\" .. \"%d\", 2))",
                "context.player:send_message(prefix():format(2))")) {
            String source = reach + "\ncontext.player:send_message(\"Deals 50% damage\")\n";
            assertEquals(source, translate(source, chinese), reach);
        }
        // Calls of the format function with literal format strings leave other literals alone.
        for (String call : List.of(
                "local a = string.format(\"%d\", 2)",
                "local a = string[\"format\"](\"%d\", 2)",
                "local a = (\"%d\"):format(2)")) {
            String source = call + "\ncontext.player:send_message(\"Deals 50% damage\")\n";
            assertTrue(translate(source, chinese).contains("造成50%伤害"), call);
        }
    }

    @Test
    void percentPercentIsPartOfAFormatString() {
        String source = "context.player:send_message(string.format(\"%d%% faster\"--[[translate]], n))\n";

        assertEquals(source.replace("\"%d%% faster\"", "\"快 %d%%\""), translate(source, Map.of("%d%% faster", "快 %d%%")));
        assertEquals(source, translate(source, Map.of("%d%% faster", "快 %d")), "the literal percent dropped");
        assertEquals(source, translate(source, Map.of("%d%% faster", "快 %d%")), "a bare percent where %% was");
    }

    /**
     * A format string put together from pieces. A translation that ends its piece with a percent sign makes the
     * first letters of the next piece a conversion; LuaJ itself shows what that does to the script.
     */
    @Test
    void aPieceOfAFormatStringKeepsItsLastPercentSign() {
        String source = """
                local fmt = "%s dealt 10"--[[translate]]
                return string.format(fmt .. " damage", "Ann")
                """;
        String unsafe = source.replace("\"%s dealt 10\"", "\"%s dealt 10%\"");

        assertEquals("Ann dealt 10 damage", run(source));
        assertThrows(LuaError.class, () -> run(unsafe), "LuaJ reads \"% d\" as a conversion and finds no argument");
        assertEquals(source, translate(source, Map.of("%s dealt 10", "%s dealt 10%")), "rejected, stays English");
        assertEquals(source.replace("\"%s dealt 10\"", "\"%s hit for 10\""),
                translate(source, Map.of("%s dealt 10", "%s hit for 10")), "the same conversions, still used");
    }

    private static String run(String lua) {
        return JsePlatform.standardGlobals().load(lua).call().tojstring();
    }

    /** As StringLib.format and StringLib.FormatDesc in the shaded LuaJ read a format string. */
    @Test
    void conversionsAreReadAsLuaJReadsThem() {
        assertEquals(List.of("%s", "%d", "%.1f", "%%"), LuaScriptText.luaFormatConversions("%s deals %d (%.1f%%)"));
        assertEquals(List.of("% d"), LuaScriptText.luaFormatConversions("10% damage"), "the space flag");
        assertEquals(List.of("% h!"), LuaScriptText.luaFormatConversions("10% harder"), "an option LuaJ rejects");
        assertEquals(List.of("%-+ #d"), LuaScriptText.luaFormatConversions("%-+ #d"), "four flags");
        assertEquals(List.of("%-+ #0d!"), LuaScriptText.luaFormatConversions("%-+ #0d"), "five flags are an error");
        assertEquals(List.of("%12.34f"), LuaScriptText.luaFormatConversions("%12.34f"));
        assertEquals(List.of("%123!"), LuaScriptText.luaFormatConversions("%123d"), "a third width digit");
        assertEquals(List.of("%.f"), LuaScriptText.luaFormatConversions("%.f"));
        assertEquals(List.of("%a!"), LuaScriptText.luaFormatConversions("%a"), "LuaJ has no %a");
        assertEquals(List.of("%伤!"), LuaScriptText.luaFormatConversions("50%伤害"));
        assertEquals(List.of("%q", "%i", "%u", "%c", "%o", "%x", "%X", "%e", "%E", "%g", "%G"),
                LuaScriptText.luaFormatConversions("%q%i%u%c%o%x%X%e%E%g%G"));
        assertEquals(List.of("%"), LuaScriptText.luaFormatConversions("ends in 50%"),
                "LuaJ drops a final percent, but joined to more text it starts a conversion");
        assertEquals(List.of("%5!"), LuaScriptText.luaFormatConversions("cut %5"), "a conversion cut off by the end");
    }

    @Test
    void tokensMustBeKeptEverywhere() {
        assertFalse(LuaScriptText.compatibleText("Hello {p}", "你好", false));
        assertTrue(LuaScriptText.compatibleText("Hello {p}", "你好 {p}", false));
        assertTrue(LuaScriptText.compatibleText("Deals 50% damage", "Inflige 50 % de dégâts", false));
        assertFalse(LuaScriptText.compatibleText("Deals %d damage", "Inflige 50 % de dégâts", true));
    }
}
