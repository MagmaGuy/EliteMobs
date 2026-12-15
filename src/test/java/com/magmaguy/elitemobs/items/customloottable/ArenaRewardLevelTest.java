package com.magmaguy.elitemobs.items.customloottable;

import com.magmaguy.elitemobs.config.customarenas.CustomArenasConfigFields;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.config.customtreasurechests.CustomTreasureChestConfigFields;
import com.magmaguy.elitemobs.items.customitems.CustomItem;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Exercise parsing and payout up to the item constructor. */
class ArenaRewardLevelTest {
    private final Player player = mock(Player.class);
    private final CustomItem item = mock(CustomItem.class);
    private MockedStatic<CustomItem> items;

    @BeforeEach void registerItem() {
        items = mockStatic(CustomItem.class);
        items.when(() -> CustomItem.getCustomItem("sword.yml")).thenReturn(item);
    }

    @AfterEach void close() {
        items.close();
    }

    private static CustomLootTable rewards(Object... definitions) {
        var arena = new CustomArenasConfigFields("test_arena.yml", true);
        arena.setRawArenaRewards(List.of(definitions));
        return new CustomLootTable(arena);
    }

    @Test void onlyDynamicEntriesFollowTheClearedWaveAcrossRuns() {
        var table = rewards("filename=sword.yml:itemlevel=dynamic:wave=10:chance=1",
                "filename=sword.yml:itemlevel=8:wave=10", "filename=sword.yml:wave=10");
        table.arenaReward(player, 9, 64);
        verifyNoInteractions(item);
        table.arenaReward(player, 10, 37);
        table.arenaReward(player, 10, 12);
        verify(item).generateItemStack(37, player, null);
        verify(item).generateItemStack(12, player, null);
        verify(item, times(2)).generateItemStack(8, player, null);
        verify(item, times(2)).generateItemStack(1, player, null);
        verifyNoMoreInteractions(item);
    }

    @Test void mapFormatKeepsChancePermissionAndAmount() {
        var table = rewards(Map.of("filename", "sword.yml", "itemLevel", "DYNAMIC", "wave", 1, "amount", 2),
                "filename=sword.yml:itemlevel=dynamic:wave=1:chance=0",
                "filename=sword.yml:itemlevel=dynamic:wave=1:permission=locked");
        assertEquals(3, table.getEntries().size());
        table.arenaReward(player, 1, 21);
        verify(item, times(2)).generateItemStack(21, player, null);
        verifyNoMoreInteractions(item);
    }

    @Test void noTrackedBossAndOldCallersUseOneWithoutChangingTheDefinition() {
        var table = rewards("filename=sword.yml:itemlevel=dynamic:wave=2:chance=1");
        table.arenaReward(player, 2, -1);
        table.arenaReward(player, 2, 0);
        table.arenaReward(player, 2);
        table.arenaReward(player, 2, 19);
        verify(item, times(3)).generateItemStack(1, player, null);
        verify(item).generateItemStack(19, player, null);
        verifyNoMoreInteractions(item);
    }

    @Test void dynamicIsOnlyValidForArenaCustomItems() {
        try (var ignored = mockStatic(Logger.class)) {
            List<Object> dynamic = List.of("filename=sword.yml:itemlevel=dynamic:wave=1:chance=0.2");
            var boss = mock(CustomBossesConfigFields.class);
            when(boss.getUniqueLootList()).thenReturn(dynamic);
            var quest = mock(CustomQuestsConfigFields.class);
            doReturn(dynamic).when(quest).getCustomRewardsList();
            var chest = mock(CustomTreasureChestConfigFields.class);
            when(chest.getLootList()).thenReturn(dynamic);
            assertTrue(new CustomLootTable(boss).getEntries().isEmpty());
            assertTrue(new CustomLootTable(quest).getEntries().isEmpty());
            assertTrue(new CustomLootTable(chest).getEntries().isEmpty());
            var arena = rewards("filename=sword.yml:itemlevel=typo:wave=1",
                    "currencyamount=42:itemlevel=dynamic:wave=1", dynamic.getFirst());
            assertEquals(1, arena.getEntries().size());
            assertEquals(0.2, arena.getEntries().getFirst().getChance());
        }
    }
}
