package com.magmaguy.elitemobs.menus;

import com.magmaguy.easyminecraftgoals.thirdparty.BedrockChecker;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.quests.dialogue.OffsetFontUtil;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.map.MinecraftFont;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** The quest and shared loot boards use the same title strip and offset selection frames. */
public final class RewardMenuStyle implements Listener {
    private static final Set<Player> declined = Collections.newSetFromMap(new WeakHashMap<>());

    public static boolean usePack(Player player) {
        return DefaultConfig.useResourcePackModels() && !BedrockChecker.isBedrock(player) && !declined.contains(player);
    }

    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent event) {
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> declined.remove(event.getPlayer());
            case DECLINED, FAILED_DOWNLOAD -> declined.add(event.getPlayer());
            default -> { }
        }
    }

    public static int width(String text) {
        String plain = ChatColor.stripColor(text);
        return MinecraftFont.Font.isValid(plain) ? MinecraftFont.Font.getWidth(plain) : plain.codePointCount(0, plain.length()) * 9;
    }

    public static String board(String glyph) {
        return ChatColor.WHITE + "\uDB83\uDEF1" + glyph + "\uDB83\uDEF5";
    }

    public static String centered(String text) {
        return OffsetFontUtil.pixels(Math.max(3, 86 - width(text) / 2)) + text;
    }

    /** A resource pack frame is drawn over another cell. Its own slot must have no hover target. */
    public static void hideFrameTooltip(ItemStack frame) {
        var meta = frame.getItemMeta();
        meta.setHideTooltip(true);
        frame.setItemMeta(meta);
    }
}
