package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.utils.LegacyChat;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class ShareItem {

    public static void showOnChat(Player player) {
        if (player.getInventory().getItemInMainHand().getType().equals(Material.AIR)) return;
        ItemStack itemStack = player.getInventory().getItemInMainHand();
        if (!itemStack.hasItemMeta()) return;
        if (!itemStack.getItemMeta().hasDisplayName()) return;
        if (!itemStack.getItemMeta().hasLore()) return;

        String name = itemStack.getItemMeta().getDisplayName();

        // Item names can be gradients, which a component's own text cannot show: see LegacyChat.
        TextComponent interactiveMessage = LegacyChat.component(player.getDisplayName() + ": " + name);
        setItemHoverEvent(interactiveMessage, itemStack);

        for (Player onlinePlayer : Bukkit.getServer().getOnlinePlayers())
            onlinePlayer.spigot().sendMessage(interactiveMessage);
    }

    public static void setItemHoverEvent(TextComponent textComponent, ItemStack itemStack) {
        if (!EliteItemManager.isEliteMobsItem(itemStack))
            return;
        String stringList = itemStack.getItemMeta().getDisplayName();
        if (itemStack.getItemMeta().hasLore())
            for (String loreString : itemStack.getItemMeta().getLore())
                stringList += "\n" + ChatColor.DARK_PURPLE + ChatColor.ITALIC + loreString;
        textComponent.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(LegacyChat.components(stringList))));
    }

    public static TextComponent hoverableItemTextComponent(ItemStack itemStack) {
        TextComponent textComponent = LegacyChat.component(itemStack.getItemMeta().getDisplayName());
        String stringList = "";
        if (itemStack.getItemMeta().hasLore())
            for (String loreString : itemStack.getItemMeta().getLore())
                stringList += "\n" + ChatColor.DARK_PURPLE + ChatColor.ITALIC + loreString;
        textComponent.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(LegacyChat.components(stringList))));
        return textComponent;
    }

}
