package com.magmaguy.elitemobs.powers.lua;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A translated script line is used only when it keeps the English line's format placeholders. A percent sign
 * that is plain text, as in "10% harder", is not a placeholder and must not decide that.
 */
class LuaScriptTextFormatTest {

    /** The line from class_trial_bannerlord.lua in the support ticket of 2026-12-18. */
    @Test
    void aPercentSignInTheTextDoesNotThrowTheTranslationAway() {
        String english = "&6&lGRAND STANDARD!&r&f A Banner Lord carries an aura that rallies allies and draws foes."
                + " For &e10 seconds&f my banner's light follows me: I hit &c10% harder&f, take &a10% less damage&f"
                + " and move faster. &eWeather it, then strike!";
        String chinese = "&6&l宏伟战旗！&r&f 旗帜领主拥有鼓舞盟友、吸引敌人的光环。在&e10秒&f内，我的旗帜之光跟随着我："
                + "我的攻击提高&c10%&f，受到的伤害减少&a10%&f，并且移动更快。&e扛住它，然后反击！";

        assertTrue(LuaScriptText.compatibleFormat(english, chinese));
        assertTrue(LuaScriptText.compatibleFormat("I hit 10% harder", "我的攻击提高10%强"));
        assertTrue(LuaScriptText.compatibleFormat("take 10% less damage", "受到的伤害减少10%"));
    }

    @Test
    void aPercentBeforeASpaceIsText() {
        assertTrue(LuaScriptText.compatibleFormat("Deals 50% damage", "造成50%伤害"));
        assertTrue(LuaScriptText.compatibleFormat("Deals 50% damage", "Inflige 50 % de dégâts"));
    }

    @Test
    void realPlaceholdersMustBeKept() {
        assertTrue(LuaScriptText.compatibleFormat("%s deals %d damage (%.1f%%)", "%s造成%d点伤害（%.1f%%）"));
        // dropped
        assertFalse(LuaScriptText.compatibleFormat("%s deals %d damage", "%s造成伤害"));
        // added
        assertFalse(LuaScriptText.compatibleFormat("Deals %d damage", "%s造成%d点伤害"));
        // reordered
        assertFalse(LuaScriptText.compatibleFormat("%s deals %d damage", "%d点伤害来自%s"));
        // a different precision is a different placeholder
        assertFalse(LuaScriptText.compatibleFormat("%.1f seconds", "%.2f秒"));
        // a literal %% dropped
        assertFalse(LuaScriptText.compatibleFormat("%d%% faster", "快%d"));
    }
}
