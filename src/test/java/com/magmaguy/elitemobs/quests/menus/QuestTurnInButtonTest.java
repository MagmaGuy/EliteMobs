package com.magmaguy.elitemobs.quests.menus;

import com.magmaguy.elitemobs.config.QuestsConfig;
import com.magmaguy.elitemobs.config.menus.premade.CustomQuestMenuConfig;
import com.magmaguy.elitemobs.config.menus.premade.DynamicQuestMenuConfig;
import com.magmaguy.elitemobs.config.npcs.NPCsConfig;
import com.magmaguy.elitemobs.config.npcs.NPCsConfigFields;
import com.magmaguy.elitemobs.mobconstructor.mobdata.aggressivemobs.EliteMobProperties;
import com.magmaguy.elitemobs.npcs.NPCEntity;
import com.magmaguy.elitemobs.quests.CustomQuest;
import com.magmaguy.elitemobs.quests.DynamicQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.objectives.DynamicKillObjective;
import com.magmaguy.elitemobs.quests.objectives.QuestObjectives;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The button of a finished quest does what it says: turn in at the NPC, or anywhere when no NPC is required. */
class QuestTurnInButtonTest {
    private static final int BUTTON = 26;
    private final UUID questId = UUID.randomUUID();
    private PlayerMock player;
    private MockedStatic<QuestsConfig> config;
    private MockedStatic<CustomQuestMenuConfig> customTexts;
    private MockedStatic<DynamicQuestMenuConfig> dynamicTexts;
    private MockedStatic<Quest> questStatics;
    private MockedStatic<EliteMobProperties> mobs;
    private HashMap<String, NPCsConfigFields> previousNpcs;
    private NPCsConfigFields taker;

    @BeforeEach void open() {
        var server = MockBukkit.mock();
        server.addSimpleWorld("hub");
        player = server.addPlayer();
        previousNpcs = NPCsConfig.npcEntities;
        taker = mock(NPCsConfigFields.class);
        when(taker.isEnabled()).thenReturn(true);
        when(taker.getLocations()).thenReturn(List.of("hub,1.0,64.0,1.0,0.0,0.0"));
        NPCsConfig.npcEntities = new HashMap<>(Map.of("taker.yml", taker));
        config = mockStatic(QuestsConfig.class);
        config.when(QuestsConfig::getItemEntryCharacterLimitBedrockMenu).thenReturn(300);
        config.when(QuestsConfig::getHorizontalCharacterLimitBedrockMenu).thenReturn(30);
        config.when(QuestsConfig::getQuestAbandonArmedName).thenReturn("Click again to abandon");
        config.when(QuestsConfig::getQuestAbandonArmedLore).thenReturn(List.of());
        customTexts = mockStatic(CustomQuestMenuConfig.class, answer -> texts(answer.getMethod().getName(), answer.getMethod().getReturnType()));
        dynamicTexts = mockStatic(DynamicQuestMenuConfig.class, answer -> texts(answer.getMethod().getName(), answer.getMethod().getReturnType()));
        questStatics = mockStatic(Quest.class);
        var mob = mock(EliteMobProperties.class);
        when(mob.getName(anyInt())).thenReturn("Rat");
        mobs = mockStatic(EliteMobProperties.class);
        mobs.when(() -> EliteMobProperties.getPluginData((org.bukkit.entity.EntityType) any())).thenReturn(mob);
    }

    @AfterEach void close() {
        QuestInventoryMenu.shutdown();
        mobs.close();
        questStatics.close();
        dynamicTexts.close();
        customTexts.close();
        config.close();
        NPCsConfig.npcEntities = previousNpcs;
        MockBukkit.unmock();
    }

    private static Object texts(String getter, Class<?> type) {
        if (type == List.class) return List.of();
        if (type == boolean.class) return false;
        return switch (getter) {
            case "getAcceptedTextLines" -> "Accepted! [Abandon]";
            case "getCompletedTextLines" -> "[Turn in!]";
            case "getHeaderTextLines" -> "$questName";
            default -> "";
        };
    }

    private Quest quest(boolean dynamic) {
        Quest quest = dynamic ? mock(DynamicQuest.class) : mock(CustomQuest.class);
        var objectives = mock(QuestObjectives.class);
        when(objectives.isOver()).thenReturn(true);
        var kill = mock(DynamicKillObjective.class);
        when(objectives.getObjectives()).thenReturn(dynamic ? List.of(kill) : List.of());
        when(quest.getQuestObjectives()).thenReturn(objectives);
        when(quest.getQuestID()).thenReturn(questId);
        when(quest.getQuestName()).thenReturn("Rat Hunt");
        when(quest.getQuestTaker()).thenReturn("taker.yml");
        when(quest.isAccepted()).thenReturn(true);
        if (quest instanceof CustomQuest custom)
            when(custom.getCustomQuestsConfigFields()).thenReturn(mock(com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields.class));
        return quest;
    }

    private static NPCEntity npc(String filename) {
        var fields = mock(NPCsConfigFields.class);
        when(fields.getFilename()).thenReturn(filename);
        var npc = mock(NPCEntity.class);
        when(npc.getNPCsConfigFields()).thenReturn(fields);
        return npc;
    }

    private String open(Quest quest, NPCEntity npc) {
        QuestInventoryMenu.generateInventoryQuestEntry(quest, player, npc);
        return player.getOpenInventory().getTopInventory().getItem(BUTTON).getItemMeta().getDisplayName();
    }

    private void click() {
        new QuestInventoryMenu.QuestInventoryMenuEvents().onInventoryInteract(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, BUTTON, ClickType.LEFT, InventoryAction.PICKUP_ALL));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void withoutTheNpcAFinishedQuestIsOnlyAbandoned(boolean dynamic) {
        config.when(QuestsConfig::isRequireQuestTurnIn).thenReturn(true);
        assertTrue(open(quest(dynamic), null).contains("[Abandon]"));

        click();
        questStatics.verify(() -> Quest.completeQuest(any(), any()), never());
        assertEquals(Material.RED_STAINED_GLASS_PANE, player.getOpenInventory().getTopInventory().getItem(BUTTON).getType());

        click();
        questStatics.verify(() -> Quest.completeQuest(any(), any()), never());
        questStatics.verify(() -> Quest.stopPlayerQuest(player, questId.toString()));
    }

    @Test void anotherNpcDoesNotTakeACustomQuest() {
        config.when(QuestsConfig::isRequireQuestTurnIn).thenReturn(true);
        assertTrue(open(quest(false), npc("stranger.yml")).contains("[Abandon]"));
        click();
        questStatics.verify(() -> Quest.completeQuest(any(), any()), never());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void theNpcTakesAFinishedQuest(boolean dynamic) {
        config.when(QuestsConfig::isRequireQuestTurnIn).thenReturn(true);
        assertTrue(open(quest(dynamic), npc("taker.yml")).contains("[Turn in!]"));
        click();
        questStatics.verify(() -> Quest.completeQuest(questId, player));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void withTheRuleOffTheMenuTurnsInAnywhere(boolean dynamic) {
        config.when(QuestsConfig::isRequireQuestTurnIn).thenReturn(false);
        assertTrue(open(quest(dynamic), null).contains("[Turn in!]"));
        click();
        questStatics.verify(() -> Quest.completeQuest(questId, player));
    }

    /** Before the button said what it does, the menu was the only way to finish these quests. */
    @ParameterizedTest
    @ValueSource(strings = {"no file", "disabled", "not placed", "world gone"})
    void aFinishedQuestWhoseNpcIsGoneIsTurnedInFromTheMenu(String reason) {
        config.when(QuestsConfig::isRequireQuestTurnIn).thenReturn(true);
        switch (reason) {
            case "no file" -> NPCsConfig.npcEntities.clear();
            case "disabled" -> when(taker.isEnabled()).thenReturn(false);
            case "not placed" -> when(taker.getLocations()).thenReturn(List.of());
            case "world gone" -> when(taker.getLocations()).thenReturn(List.of("uninstalled,1.0,64.0,1.0,0.0,0.0"));
        }
        assertTrue(open(quest(false), null).contains("[Turn in!]"));
        click();
        questStatics.verify(() -> Quest.completeQuest(questId, player));
    }

    /** Its world only exists during a run, but the player can start one. */
    @Test void anNpcInsideADungeonIsNotGone() {
        config.when(QuestsConfig::isRequireQuestTurnIn).thenReturn(true);
        when(taker.isInstanced()).thenReturn(true);
        when(taker.getLocations()).thenReturn(List.of("dungeon_blueprint,1.0,64.0,1.0,0.0,0.0"));
        assertTrue(open(quest(false), null).contains("[Abandon]"));
    }

    @Test void anArmedAbandonButtonAbandonsEvenWhenTheQuestCouldBeTurnedIn() {
        config.when(QuestsConfig::isRequireQuestTurnIn).thenReturn(false);
        QuestInventoryMenu.openArmedAbandon(quest(false), player);
        click();
        questStatics.verify(() -> Quest.completeQuest(any(), any()), never());
        questStatics.verify(() -> Quest.stopPlayerQuest(player, questId.toString()));
    }
}
