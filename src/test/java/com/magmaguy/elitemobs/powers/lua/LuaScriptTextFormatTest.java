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

    /** The format string is a local holding one literal: that literal is checked, and the other lines are text. */
    @Test
    void aFormatStringInALocalChecksTheLiteralItHolds() {
        String source = """
                local fmt = "Hit for %d"--[[translate]]
                context.player:send_message(string.format(fmt, n))
                context.player:send_message("Deals 50% damage")
                """;

        String translated = translate(source, Map.of("Hit for %d", "命中 %d", "Deals 50% damage", "造成50%伤害"));

        assertTrue(translated.contains("\"命中 %d\""), translated);
        assertTrue(translated.contains("\"造成50%伤害\""), "the line never reaches string.format: " + translated);
        assertEquals(source, translate(source, Map.of("Hit for %d", "命中")), "the local's literal keeps its conversion");
    }

    /** class_trial_guardian.lua in the Adventurer's Guild, from the support ticket of 2026-12-18. */
    private static final String GUARDIAN = """
            local TAG = "&6&l[Guardian Instructor]&r "
            local TAUNTS = {
              "Over here, %s! Your blows mean nothing against my guard!"--[[translate]],
              "Is that all, %s? A Guardian does not flinch!"--[[translate]],
            }
            local function say(ctx, text)
              ctx.boss:send_message(TAG .. text, 20)
            end
            local function cast_intercession(ctx, target)
              local taunt = string.format(TAUNTS[math.random(1, #TAUNTS)], target.name)
              say(ctx, "LINE")
              say(ctx, "&c&o\\"" .. taunt .. "\\"")
            end
            """;
    private static final String INTERCESSION = "&eIntercession! &7A Guardian takes the blows meant for allies and taunts"
            + " attackers. For a few seconds I take &f25% less damage&7.";
    private static final String INTERCESSION_ZH = "&e代为承伤！&7守护者会替盟友承受攻击并嘲讽攻击者。几秒内我受到的伤害降低 &f25%&7。";
    private static final String TAUNT = "Over here, %s! Your blows mean nothing against my guard!";

    private static String guardian(String line) {
        return GUARDIAN.replace("LINE", line);
    }

    @Test
    void theGuardianIntercessionLineIsTranslated() {
        String source = guardian(INTERCESSION);

        assertEquals(guardian(INTERCESSION_ZH), translate(source, Map.of(INTERCESSION, INTERCESSION_ZH)));
    }

    /** Only the table's entries reach string.format; "50% d" in another line is a valid conversion, but it is text. */
    @Test
    void aLineBesideATableOfFormatStringsIsText() {
        String source = guardian("I take 50% damage");

        assertEquals(guardian("我受到50%伤害"), translate(source, Map.of("I take 50% damage", "我受到50%伤害")));
    }

    @Test
    void anEntryOfTheFormattedTableIsStillAFormatString() {
        String source = guardian("I take 50% damage");
        Map<String, String> dropped = Map.of(TAUNT, "到这里来！", "I take 50% damage", "我受到50%伤害");
        Map<String, String> kept = Map.of(TAUNT, "到这里来，%s！", "I take 50% damage", "我受到50%伤害");

        String rejected = translate(source, dropped);
        assertTrue(rejected.contains("\"" + TAUNT + "\""), "a taunt without its %s stays English: " + rejected);
        assertTrue(rejected.contains("我受到50%伤害"), rejected);
        assertTrue(translate(source, kept).contains("\"到这里来，%s！\""), "a taunt that keeps %s is used");
    }

    /** class_trial_warlord.lua picks its taunt through a helper that returns an element of its argument. */
    @Test
    void aTablePickedFromByAHelperIsFollowed() {
        String source = """
                local SHOUTS = { "&c%s! &eStand and face me!"--[[translate]] }
                local function pick(list)
                  return list[math.random(1, #list)]
                end
                context.player:send_message(string.format(pick(SHOUTS), name))
                context.player:send_message("I take 50% damage")
                """;

        String translated = translate(source, Map.of("I take 50% damage", "我受到50%伤害",
                "&c%s! &eStand and face me!", "&c%s！&e站住，面对我！"));
        assertTrue(translated.contains("我受到50%伤害"), translated);
        assertTrue(translated.contains("&c%s！&e站住，面对我！"), translated);
        assertTrue(translate(source, Map.of("&c%s! &eStand and face me!", "站住！")).contains("Stand and face me"),
                "the picked entry is still a format string");
        String changed = source.replace("local function pick(list)", "local function pick(list)\n  list[2] = make()");
        assertTrue(translate(changed, Map.of("I take 50% damage", "我受到50%伤害")).contains("\"I take 50% damage\""),
                "a helper that changes the table is not followed");
    }

    /** Review of 2026-12-18: a table entry written from the same table sent the analysis round in circles. */
    @Test
    void aTableShuffledInPlaceIsReadWithoutLoopingForEver() {
        String shuffle = """
                local LINES = {"%s falls"--[[translate]], "%s is down"--[[translate]]}
                for i = #LINES, 2, -1 do local j = math.random(i); LINES[i], LINES[j] = LINES[j], LINES[i] end
                context.player:send_message(string.format(LINES[1], "Bob"))
                context.player:send_message("I take 50% damage")
                """;
        String picked = """
                local L = {"%s falls"--[[translate]], "%s is down"--[[translate]]}
                local function pick(list)
                  return list[math.random(1, #list)]
                end
                L[2] = pick(L)
                context.player:send_message(string.format(L[1], "Bob"))
                context.player:send_message("I take 50% damage")
                """;
        String swapped = """
                local L = {"%s falls"--[[translate]], "%s is down"--[[translate]]}
                local function swap(i, j) L[i], L[j] = L[j], L[i] end
                swap(1, 2)
                context.player:send_message(string.format(L[1], "Bob"))
                context.player:send_message("I take 50% damage")
                """;
        Map<String, String> chinese = Map.of("I take 50% damage", "我受到50%伤害", "%s falls", "%s倒下了");
        for (String source : List.of(shuffle, picked, swapped)) {
            String translated = translate(source, chinese);
            assertTrue(translated.contains("我受到50%伤害"), translated);
            assertTrue(translated.contains("\"%s倒下了\""), translated);
            assertTrue(translate(source, Map.of("%s falls", "倒下了")).contains("\"%s falls\""),
                    "an entry of the formatted table is still a format string: " + source);
            assertTrue(translate(source, Map.of("%s is down", "倒地")).contains("\"%s is down\""),
                    "so is the entry it is swapped with: " + source);
        }
    }

    /** Two tables that write into each other: a literal reachable only through the other table is still found. */
    @Test
    void tablesWrittenFromEachOtherAreBothFollowed() {
        String source = """
                local A = {"%s a1"--[[translate]]}
                local B = {"%s b1"--[[translate]]}
                A[1], B[1] = B[1], A[1]
                context.player:send_message(string.format(A[1], "Bob"))
                context.player:send_message("I take 50% damage")
                """;
        String translated = translate(source, Map.of("I take 50% damage", "我受到50%伤害", "%s b1", "b1"));
        assertTrue(translated.contains("我受到50%伤害"), translated);
        assertTrue(translated.contains("\"%s b1\""), "a literal from the other table is a format string: " + translated);
    }

    /** Review of 2026-12-18: a loop variable written to or reassigned still holds the inner table's entries. */
    @Test
    void aLoopVariableHoldingAnInnerTableIsUnknown() {
        for (String change : List.of("row[2] = \"x\"", "if not row then row = {\"y\"} end")) {
            String source = """
                    local ROWS = {{"%s falls"--[[translate]]}}
                    for _, row in ipairs(ROWS) do
                      CHANGE
                      context.player:send_message(string.format(row[1], "Bob"))
                    end
                    """.replace("CHANGE", change);
            assertTrue(translate(source, Map.of("%s falls", "%d 倒下了")).contains("\"%s falls\""), change);
        }
    }

    /** LuaJ's parser gives a vararg function an implicit local arg that the script never assigns. */
    @Test
    void aLocalTheScriptNeverAssignsIsUnknown() {
        String source = """
                local GREETING = "%s wins"--[[translate]]
                local function f(...) return string.format(arg[1], ...) end
                context.player:send_message(GREETING)
                """;
        assertTrue(translate(source, Map.of("%s wins", "%d 赢了")).contains("\"%s wins\""),
                "a format string read from arg may be any literal, so a changed conversion is refused");
    }

    @Test
    void aTableTheScriptCanChangeElsewhereMakesEveryLiteralStrict() {
        Map<String, String> chinese = Map.of("I take 50% damage", "我受到50%伤害");
        for (String change : List.of(
                "table.insert(TAUNTS, prefix)",
                "local other = TAUNTS",
                "TAUNTS[3] = prefix .. \"%d\"",
                "TAUNTS[3] = make()")) {
            String source = guardian("I take 50% damage").replace("local function say", change + "\nlocal function say");
            assertTrue(translate(source, chinese).contains("\"I take 50% damage\""), change);
        }
        String written = guardian("I take 50% damage").replace("local function say", "TAUNTS[3] = \"%d hits\"--[[translate]]\nlocal function say");
        assertTrue(translate(written, chinese).contains("我受到50%伤害"), "a literal written into the table is followed");
        assertEquals(written, translate(written, Map.of("%d hits", "命中")), "and checked");
    }

    /**
     * LuaJ throws on "% l" in "25% less damage", so the English cannot be a working format string: its percent signs
     * are text, even when the script's format strings cannot be traced.
     */
    @Test
    void anEnglishLineLuaJCannotFormatIsText() {
        String source = """
                context.player:send_message(string.format(make(), 1))
                context.player:send_message("Take 25% less damage")
                context.player:send_message("Deals 50% damage")
                """;

        String translated = translate(source, Map.of("Take 25% less damage", "受到的伤害降低25%",
                "Deals 50% damage", "造成50%伤害"));

        assertTrue(translated.contains("\"受到的伤害降低25%\""), translated);
        assertTrue(translated.contains("\"Deals 50% damage\""), "\"50% d\" may still be a conversion: " + translated);
    }

    /**
     * A piece of a joined format string can end in the middle of a conversion, or start where the piece before it
     * ends one; such a piece is still checked.
     */
    @Test
    void anInvalidConversionAtAnEdgeOfThePieceIsStillChecked() {
        assertTrue(LuaScriptText.compatibleText("Take 25% less damage", "受到的伤害降低25%", true));
        assertFalse(LuaScriptText.compatibleText("cut %5", "cut", true), "\"%5\" .. \"d\" is a conversion");
        assertFalse(LuaScriptText.compatibleText("% less", "少", true), "\"%\" .. \"% less\" is a literal percent");
        assertFalse(LuaScriptText.compatibleText("10 % less", "少", true), "\"%\" .. \"10 % less\" moves the percent");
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
                "context.player:send_message(prefix():format(2))",
                "local fmt = make()\ncontext.player:send_message(string.format(fmt, 2))",
                "local a, fmt = \"x\", make()\ncontext.player:send_message(string.format(fmt, 2))",
                "local a, fmt = make()\ncontext.player:send_message(string.format(fmt, 2))",
                "local function f(fmt) return string.format(fmt, 2) end",
                "for _, fmt in next, LINES do string.format(fmt, 2) end",
                "local CFG = { LINES = { \"%d\" } }\nstring.format(CFG.LINES[1], 2)")) {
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
