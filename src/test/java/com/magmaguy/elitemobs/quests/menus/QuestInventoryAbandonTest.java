package com.magmaguy.elitemobs.quests.menus;

import com.magmaguy.easyminecraftgoals.thirdparty.BedrockChecker;
import com.magmaguy.elitemobs.commands.quests.QuestCommand;
import com.magmaguy.elitemobs.config.QuestsConfig;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.objectives.QuestObjectives;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * The quest inventory's abandon button: the first click arms it and keeps the menu open, the second click on the
 * same slot abandons through the leaveconfirmed path. Bedrock players, who cannot click the chat prompt, get the
 * card with the button already armed.
 */
class QuestInventoryAbandonTest {
    private static final int ABANDON_SLOT = 26;
    private static final Map<String, Object> CONFIG = Map.of(
            "questAbandonArmedName", "&4&lClick again to abandon",
            "questAbandonArmedLore", List.of("&cAbandoning &f$questName", "&cstarts its full cooldown!"),
            "questAbandonConfirmationText", "&cAbandoning &f$questName &cstarts its full cooldown! [Confirm]",
            "questAbandonConfirmationHover", "&cThis cannot be undone!");

    private final Map<String, Object> previousConfig = new HashMap<>();
    private ServerMock server;
    private PlayerMock player;
    private Quest quest;
    private UUID questId;
    private MockedConstruction<QuestMenu.QuestText> questText;
    private MockedStatic<Quest> questStatics;
    private MockedStatic<BedrockChecker> bedrock;
    private MockedStatic<PlayerData> playerData;
    private final QuestInventoryMenu.QuestInventoryMenuEvents events = new QuestInventoryMenu.QuestInventoryMenuEvents();

    @BeforeEach void open() throws ReflectiveOperationException {
        server = MockBukkit.mock();
        player = server.addPlayer();
        for (Map.Entry<String, Object> entry : CONFIG.entrySet()) {
            Field field = QuestsConfig.class.getDeclaredField(entry.getKey());
            field.setAccessible(true);
            previousConfig.put(entry.getKey(), field.get(null));
            field.set(null, entry.getValue());
        }
        questId = UUID.randomUUID();
        quest = mock(Quest.class);
        QuestObjectives objectives = mock(QuestObjectives.class);
        when(quest.getQuestID()).thenReturn(questId);
        when(quest.getQuestName()).thenReturn("Rat Hunt");
        when(quest.isAccepted()).thenReturn(true);
        when(quest.getQuestObjectives()).thenReturn(objectives);
        when(objectives.isOver()).thenReturn(false);
        questText = mockConstruction(QuestMenu.QuestText.class, (text, context) -> {
            when(text.getHeader()).thenReturn(new TextComponent("Rat Hunt"));
            when(text.getAccept()).thenReturn(new TextComponent("Accepted! [Abandon]"));
            when(text.getFixedSummary()).thenReturn(new TextComponent("Objectives"));
            when(text.getSummary()).thenReturn(List.of());
            when(text.getFixedRewards()).thenReturn(new TextComponent("Rewards"));
            when(text.getRewards()).thenReturn(List.of());
            when(text.getBody()).thenReturn(List.of());
        });
        questStatics = mockStatic(Quest.class);
        bedrock = mockStatic(BedrockChecker.class);
        playerData = mockStatic(PlayerData.class);
        playerData.when(() -> PlayerData.getQuest(player.getUniqueId(), questId.toString())).thenReturn(quest);
    }

    @AfterEach void close() throws ReflectiveOperationException {
        QuestInventoryMenu.shutdown();
        playerData.close();
        bedrock.close();
        questStatics.close();
        questText.close();
        for (Map.Entry<String, Object> entry : previousConfig.entrySet()) {
            Field field = QuestsConfig.class.getDeclaredField(entry.getKey());
            field.setAccessible(true);
            field.set(null, entry.getValue());
        }
        MockBukkit.unmock();
    }

    private Inventory openCard() {
        QuestInventoryMenu.generateInventoryQuestEntry(quest, player, null);
        Inventory top = player.getOpenInventory().getTopInventory();
        assertTrue(QuestInventoryMenu.isQuestInventory(top), "the quest card opened");
        return top;
    }

    private void click(int rawSlot, ClickType clickType) {
        InventoryView view = player.getOpenInventory();
        InventoryType.SlotType slotType = rawSlot < view.getTopInventory().getSize()
                ? InventoryType.SlotType.CONTAINER : InventoryType.SlotType.QUICKBAR;
        events.onInventoryInteract(new InventoryClickEvent(view, slotType, rawSlot, clickType, InventoryAction.PICKUP_ALL));
    }

    private void click(int rawSlot) {
        click(rawSlot, ClickType.LEFT);
    }

    private void verifyNotAbandoned() {
        questStatics.verify(() -> Quest.stopPlayerQuest(any(), anyString()), never());
    }

    @Test void firstClickArmsTheButtonAndKeepsTheMenuOpen() {
        Inventory card = openCard();
        assertEquals(Material.EMERALD, card.getItem(ABANDON_SLOT).getType());

        click(ABANDON_SLOT);

        verifyNotAbandoned();
        assertSame(card, player.getOpenInventory().getTopInventory(), "the menu stays open");
        assertEquals(Material.RED_STAINED_GLASS_PANE, card.getItem(ABANDON_SLOT).getType());
        assertTrue(card.getItem(ABANDON_SLOT).getItemMeta().getDisplayName().contains("Click again to abandon"));
        assertTrue(String.join(" ", card.getItem(ABANDON_SLOT).getItemMeta().getLore()).contains("Rat Hunt"));
        assertNull(player.nextMessage(), "no chat prompt is needed");
    }

    @Test void secondClickOnTheArmedButtonAbandonsTheQuest() {
        Inventory card = openCard();

        click(ABANDON_SLOT);
        click(ABANDON_SLOT);

        questStatics.verify(() -> Quest.stopPlayerQuest(player, questId.toString()), times(1));
        assertNotSame(card, player.getOpenInventory().getTopInventory(), "the menu closes after abandoning");
    }

    @Test void clickingAnotherSlotDisarmsTheButton() {
        Inventory card = openCard();

        click(ABANDON_SLOT);
        click(4);
        assertEquals(Material.EMERALD, card.getItem(ABANDON_SLOT).getType(), "another slot restores the emerald");
        click(ABANDON_SLOT);

        verifyNotAbandoned();
        assertEquals(Material.RED_STAINED_GLASS_PANE, card.getItem(ABANDON_SLOT).getType(), "armed again, not abandoned");
    }

    @Test void clickingThePlayerInventoryDisarmsTheButton() {
        Inventory card = openCard();

        click(ABANDON_SLOT);
        click(card.getSize() + 30);
        click(ABANDON_SLOT);

        verifyNotAbandoned();
        assertEquals(Material.RED_STAINED_GLASS_PANE, card.getItem(ABANDON_SLOT).getType());
    }

    @Test void closingTheMenuDisarmsTheButton() {
        Inventory card = openCard();
        click(ABANDON_SLOT);
        events.onInventoryClose(new InventoryCloseEvent(player.getOpenInventory()));
        player.closeInventory();

        Inventory reopened = openCard();
        assertNotSame(card, reopened);
        assertEquals(Material.EMERALD, reopened.getItem(ABANDON_SLOT).getType());
        click(ABANDON_SLOT);

        verifyNotAbandoned();
    }

    @Test void aJavaDoubleClickDoesNotConfirm() {
        openCard();

        click(ABANDON_SLOT);
        click(ABANDON_SLOT, ClickType.DOUBLE_CLICK);

        verifyNotAbandoned();
    }

    @Test void bedrockLeaveCommandOpensTheCardArmedWithoutAChatPrompt() {
        bedrock.when(() -> BedrockChecker.isBedrock(player)).thenReturn(true);

        QuestCommand.leaveQuest(player, questId.toString());

        Inventory card = player.getOpenInventory().getTopInventory();
        assertTrue(QuestInventoryMenu.isQuestInventory(card), "the quest card opened");
        assertEquals(Material.RED_STAINED_GLASS_PANE, card.getItem(ABANDON_SLOT).getType(), "opened armed");
        verifyNotAbandoned();

        click(ABANDON_SLOT);

        questStatics.verify(() -> Quest.stopPlayerQuest(player, questId.toString()), times(1));
    }

    @Test void javaLeaveCommandKeepsTheChatPromptAndOpensNoMenu() {
        bedrock.when(() -> BedrockChecker.isBedrock(player)).thenReturn(false);

        QuestCommand.leaveQuest(player, questId.toString());

        assertFalse(QuestInventoryMenu.isQuestInventory(player.getOpenInventory().getTopInventory()));
        verifyNotAbandoned();
        assertEquals(0, questText.constructed().size(), "no quest card was built");
    }
}
