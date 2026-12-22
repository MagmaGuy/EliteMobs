package com.magmaguy.elitemobs.menus;

import com.magmaguy.elitemobs.config.SpecialItemSystemsConfig;
import com.magmaguy.elitemobs.config.translations.TranslationsConfig;
import com.magmaguy.elitemobs.items.ShareItem;
import com.magmaguy.elitemobs.items.upgradesystem.EnchantmentProgression;
import com.magmaguy.magmacore.MagmaCore;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EnchantmentAnnouncementTest {
    @TempDir Path directory;

    @AfterEach void close() { MockBukkit.unmock(); }

    @ParameterizedTest
    @CsvSource({"$playerName enchanted $itemName,Ann enchanted Sword", "$itemName is stronger,Sword is stronger",
            "$playerName enchanted $itemName!,Ann enchanted Sword!"})
    void theItemNameMayStandAnywhereInTheMessage(String message, String expected) {
        var player = MockBukkit.mock().addPlayer("Ann");
        var item = new ItemStack(Material.DIAMOND_SWORD);
        try (var config = mockStatic(SpecialItemSystemsConfig.class);
             var progression = mockStatic(EnchantmentProgression.class);
             var share = mockStatic(ShareItem.class)) {
            config.when(SpecialItemSystemsConfig::isAnnounceImportantEnchantments).thenReturn(true);
            progression.when(() -> EnchantmentProgression.weight(item)).thenReturn(20);
            share.when(() -> ShareItem.hoverableItemTextComponent(item)).thenReturn(new TextComponent("Sword"));
            ItemEnchantmentMenu.broadcastEnchantmentMessage(item, player, message);
        }
        assertEquals(expected, ChatColor.stripColor(player.nextMessage()));
    }

    /** The switch used to share its key with the message. */
    @ParameterizedTest
    @CsvSource({"'',true", "'successAnnouncement: false',false", "'successAnnouncement: true',true",
            "'successAnnouncement: Hooray',true", "'announceImportantEnchantments: false',false"})
    void theSwitchHasItsOwnKeyAndKeepsAnOldChoice(String yaml, boolean announced) throws Exception {
        MockBukkit.mock();
        var plugin = mock(JavaPlugin.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        var core = mock(MagmaCore.class);
        when(core.getRequestingPlugin()).thenReturn(plugin);
        Path file = directory.resolve("SpecialItemSystems.yml");
        Files.writeString(file, yaml);
        try (var cores = mockStatic(MagmaCore.class); var translations = mockStatic(TranslationsConfig.class)) {
            cores.when(MagmaCore::getInstance).thenReturn(core);
            translations.when(() -> TranslationsConfig.add(anyString(), anyString(), anyString()))
                    .thenAnswer(call -> call.getArgument(2));
            for (int start = 0; start < 2; start++) {
                new SpecialItemSystemsConfig();
                assertEquals(announced, SpecialItemSystemsConfig.isAnnounceImportantEnchantments());
                assertEquals(yaml.contains("Hooray") ? "Hooray"
                                : "&8[EliteMobs] $player &2has successfully enchanted $itemName&2!",
                        SpecialItemSystemsConfig.getSuccessAnnouncement());
            }
        }
        assertEquals(announced, YamlConfiguration.loadConfiguration(file.toFile()).getBoolean("announceImportantEnchantments"));
    }
}
