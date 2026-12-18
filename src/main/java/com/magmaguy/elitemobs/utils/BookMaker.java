package com.magmaguy.elitemobs.utils;

import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.util.List;

public class BookMaker {

    private BookMaker() {
    }

    /** Minecraft refuses a written book title longer than this, and the book is then left untitled. */
    private static final int MAX_TITLE_LENGTH = 32;

    /**
     * config.yml's bookTitle, or the English default before the configuration has loaded or when the configured or
     * translated title is too long for a book.
     */
    static String title() {
        String title = com.magmaguy.elitemobs.config.DefaultConfig.getBookTitle();
        return title == null || title.isEmpty() || title.length() > MAX_TITLE_LENGTH ? "EliteMobs Book" : title;
    }

    public static ItemStack generateBook(Player player, List<String> pages) {
        ItemStack writtenBook = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta bookMeta = (BookMeta) writtenBook.getItemMeta();
        bookMeta.setTitle(title());
        bookMeta.setAuthor("MagmaGuy");
        bookMeta.setPages(pages);
        writtenBook.setItemMeta(bookMeta);
        player.openBook(writtenBook);
        return writtenBook;
    }

    public static ItemStack generateBook(Player player, TextComponent[] pages) {
        ItemStack writtenBook = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta bookMeta = (BookMeta) writtenBook.getItemMeta();
        bookMeta.setTitle(title());
        bookMeta.setAuthor("MagmaGuy");

        /*
        for some reason the spigot api isn't respecting the whole 1 page per array element, so this converts it to a
        format that actually works
         */
        for (TextComponent textComponent : pages) {
            TextComponent[] stupid = new TextComponent[1];
            // Pages are put together from text with colour codes in it. A hex colour or gradient only
            // shows once it is a colour on a component: see LegacyChat.
            stupid[0] = LegacyChat.expand(textComponent);
            bookMeta.spigot().addPage(stupid);
        }
        writtenBook.setItemMeta(bookMeta);
        player.openBook(writtenBook);
        return writtenBook;
    }
}
