package com.magmaguy.elitemobs.menus;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.commands.DungeonCommands;
import com.magmaguy.elitemobs.config.DungeonsConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import com.magmaguy.elitemobs.config.menus.premade.PlayerStatusMenuConfig;
import com.magmaguy.elitemobs.dungeons.EMPackage;
import com.magmaguy.elitemobs.dungeons.WorldInstancedDungeonPackage;
import com.magmaguy.elitemobs.instanced.MatchInstance;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** The menu an instanced dungeon opens with, for any number of difficulties. Dynamic dungeons share its buttons. */
class DungeonDifficultyMenuTest {
    private static final String DUNGEON = "difficulty_menu_test.yml";

    private MockedStatic<DungeonsConfig> texts;
    private MockedStatic<PlayerStatusMenuConfig> backItem;
    private MockedStatic<DungeonInstance> instances;
    private ContentPackagesConfigFields fields;
    private PlayerMock player;

    @BeforeEach
    void open() {
        var server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        server.getPluginManager().registerEvents(new InstancedDungeonBrowser.InstancedDungeonBrowserEvents(), MetadataHandler.PLUGIN);
        player = server.addPlayer();
        texts = mockStatic(DungeonsConfig.class);
        texts.when(DungeonsConfig::getInstancedDungeonTitle).thenReturn("Start $difficulty");
        texts.when(DungeonsConfig::getInstancedDungeonDescription).thenReturn(List.of("$dungeonName"));
        texts.when(DungeonsConfig::getMatchAlreadyEndedMessage).thenReturn("already ended");
        texts.when(DungeonsConfig::isAllowSpectatorsInInstancedContent).thenReturn(true);
        texts.when(DungeonsConfig::getDungeonBrowserPlayersLabel).thenReturn("Players");
        texts.when(DungeonsConfig::getDungeonJoinAsSpectatorText).thenReturn("Watch");
        backItem = mockStatic(PlayerStatusMenuConfig.class);
        backItem.when(PlayerStatusMenuConfig::getBackItem).thenReturn(new ItemStack(Material.BARRIER));
        instances = mockStatic(DungeonInstance.class);
        instances.when(DungeonInstance::getDungeonInstances).thenReturn(Set.of());
        fields = mock(ContentPackagesConfigFields.class);
        when(fields.getFilename()).thenReturn(DUNGEON);
        when(fields.getName()).thenReturn("Test Dungeon");
        EMPackage dungeon = mock(WorldInstancedDungeonPackage.class);
        when(dungeon.getContentPackagesConfigFields()).thenReturn(fields);
        EMPackage.getEmPackages().put(DUNGEON, dungeon);
    }

    @AfterEach
    void close() {
        EMPackage.getEmPackages().remove(DUNGEON);
        instances.close();
        backItem.close();
        texts.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @ParameterizedTest
    @CsvSource({"1,NONE,9", "9,NONE,9", "10,NONE,18", "17,INVENTORY,18", "20,INVENTORY,18"})
    void everyButtonStartsItsOwnDifficulty(int difficulties, DungeonCommands.TeleportMenuSource source, int size) {
        when(fields.getDifficulties()).thenReturn(IntStream.range(0, difficulties)
                .mapToObj(i -> Map.<String, Object>of("name", "d" + i)).toList());
        Inventory menu = open(source);
        assertEquals(size, menu.getSize());
        Set<String> offered = new HashSet<>();
        for (int slot = 0; slot < menu.getSize(); slot++) {
            ItemStack item = menu.getItem(slot);
            if (item == null || item.getType() != Material.GREEN_STAINED_GLASS_PANE) continue;
            String name = item.getItemMeta().getDisplayName().substring("Start ".length());
            offered.add(name);
            open(source);
            player.simulateInventoryClick(slot);
            instances.verify(() -> DungeonInstance.setupInstancedDungeon(player, DUNGEON, name));
        }
        assertEquals(Math.min(17, difficulties), offered.size());
    }

    @Test
    void aDungeonWithoutDifficultiesCanBeStarted() {
        when(fields.getDifficulties()).thenReturn(null);
        ItemStack button = open(DungeonCommands.TeleportMenuSource.NONE).getItem(2);
        assertNotNull(button);
        assertEquals("Test Dungeon", button.getItemMeta().getDisplayName());
        player.simulateInventoryClick(2);
        instances.verify(() -> DungeonInstance.setupInstancedDungeon(player, DUNGEON, null));
    }

    @ParameterizedTest
    @CsvSource({"COMPLETED", "COMPLETED_VICTORY", "COMPLETED_DEFEAT"})
    void aFinishedRunSaysThatItIsOver(MatchInstance.InstancedRegionState state) {
        when(fields.getDifficulties()).thenReturn(List.of(Map.of("name", "normal")));
        DungeonInstance finished = mock(DungeonInstance.class);
        when(finished.getContentPackagesConfigFields()).thenReturn(fields);
        when(finished.getPlayers()).thenReturn(new HashSet<>());
        when(finished.getState()).thenReturn(state);
        instances.when(DungeonInstance::getDungeonInstances).thenReturn(Set.of(finished));
        open(DungeonCommands.TeleportMenuSource.NONE);
        player.simulateInventoryClick(18);
        assertEquals("already ended", player.nextMessage());
    }

    private Inventory open(DungeonCommands.TeleportMenuSource source) {
        new InstancedDungeonBrowser(player, DUNGEON, source);
        return player.getOpenInventory().getTopInventory();
    }
}
