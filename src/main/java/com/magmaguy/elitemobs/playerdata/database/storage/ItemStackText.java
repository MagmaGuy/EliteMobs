package com.magmaguy.elitemobs.playerdata.database.storage;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/** An item as text through Bukkit's own configuration serialization, never Java serialization. */
final class ItemStackText {
    private static final String KEY = "item";

    private ItemStackText() {
    }

    static String toText(ItemStack itemStack) {
        if (itemStack == null) return null;
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set(KEY, itemStack);
        return configuration.saveToString();
    }

    static ItemStack fromText(String text) {
        YamlConfiguration configuration = new YamlConfiguration();
        try {
            configuration.loadFromString(text);
        } catch (InvalidConfigurationException failure) {
            throw new IllegalArgumentException("unreadable reward item", failure);
        }
        ItemStack itemStack = configuration.getItemStack(KEY);
        if (itemStack == null) throw new IllegalArgumentException("unreadable reward item");
        return itemStack;
    }
}
