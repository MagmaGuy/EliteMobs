package com.magmaguy.elitemobs.quests;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.QuestRewardEvent;
import com.magmaguy.elitemobs.config.QuestsConfig;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfigFields;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.playerdata.database.storage.QuestStatusCodec;
import com.magmaguy.elitemobs.quests.objectives.QuestObjectives;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** EliteMobs#255: the tracked quest is saved where a tracker starts and restored when the player's data loads. */
class QuestTrackingRestoreTest {
    private static long nextId = 1;

    // ---- the restore decision ------------------------------------------------------------------------------------

    @Test
    void theRecordedQuestIsTrackedWhileItIsStillOpen() {
        Quest first = quest(true, false, true);
        Quest recorded = quest(true, false, true);
        assertSame(recorded, QuestTracking.questToRestore(id(recorded), List.of(first, recorded), true));
        assertSame(recorded, QuestTracking.questToRestore(id(recorded), List.of(first, recorded), false),
                "a recorded choice does not depend on auto-track");
    }

    @Test
    void aRecordedQuestThatIsNoLongerOpenTracksNothing() {
        Quest other = quest(true, false, true);
        Quest turnedIn = quest(true, true, true);
        Quest notAccepted = quest(false, false, true);
        Quest untrackable = quest(true, false, false);
        for (Quest recorded : List.of(turnedIn, notAccepted, untrackable))
            assertNull(QuestTracking.questToRestore(id(recorded), List.of(other, recorded), true));
    }

    @Test
    void untrackedTracksNothing() {
        assertNull(QuestTracking.questToRestore(QuestStatusCodec.UNTRACKED, List.of(quest(true, false, true)), true));
    }

    @Test
    void aRecordedQuestThatIsGoneTracksNothing() {
        assertNull(QuestTracking.questToRestore(new UUID(9, 9).toString(), List.of(quest(true, false, true)), true));
    }

    @Test
    void noRecordWithAutoTrackTracksTheMostRecentlyAcceptedEligibleQuest() {
        Quest older = quest(true, false, true);
        Quest newer = quest(true, false, true);
        Quest newestButUntrackable = quest(true, false, false);
        Quest newestButDone = quest(true, true, true);
        assertSame(newer, QuestTracking.questToRestore(null,
                List.of(older, newer, newestButUntrackable, newestButDone), true));
    }

    @Test
    void noRecordWithoutAutoTrackTracksNothing() {
        assertNull(QuestTracking.questToRestore(null, List.of(quest(true, false, true)), false));
        assertNull(QuestTracking.questToRestore(null, List.of(), true));
        assertNull(QuestTracking.questToRestore(null, null, true));
    }

    // ---- where the record is written -----------------------------------------------------------------------------

    private ServerMock server;
    private PlayerMock player;
    private MockedStatic<PlayerData> playerData;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        player = server.addPlayer();
        playerData = mockStatic(PlayerData.class);
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        QuestTracking.shutdown();
        playerData.close();
        setStatic(QuestsConfig.class, "autoTrackNextQuestOnCompletion", false);
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void startingATrackerRecordsItsQuest() {
        Quest quest = quest(true, false, true);
        QuestTracking.startTracking(player, quest);
        UUID playerId = player.getUniqueId();
        String questId = id(quest);
        playerData.verify(() -> PlayerData.setTrackedQuestRecord(playerId, questId));
    }

    @Test
    void untrackingThroughTheToggleRecordsNone() {
        Quest quest = quest(true, false, true);
        QuestTracking.toggleTracking(player, quest);
        QuestTracking.toggleTracking(player, quest);
        assertFalse(QuestTracking.isTracking(player));
        playerData.verify(() -> PlayerData.setTrackedQuestRecord(player.getUniqueId(), QuestStatusCodec.UNTRACKED));
    }

    @Test
    void quitLeavesTheRecordAsItIs() {
        QuestTracking.startTracking(player, quest(true, false, true));
        playerData.clearInvocations();

        new QuestTracking.QuestTrackingEvents().onPlayerLogout(new PlayerQuitEvent(player, "bye"));

        assertFalse(QuestTracking.isTracking(player));
        playerData.verify(() -> PlayerData.setTrackedQuestRecord(any(), anyString()), never());
    }

    @Test
    void autoNextRecordsTheNextQuest() throws ReflectiveOperationException {
        setStatic(QuestsConfig.class, "autoTrackNextQuestOnCompletion", true);
        setStatic(QuestsConfig.class, "questAutoTrackNextMessage", "Now tracking $questName");
        Quest done = quest(true, false, true);
        Quest next = quest(true, false, true);
        playerData.when(() -> PlayerData.getQuests(player.getUniqueId())).thenReturn(new ArrayList<>(List.of(done, next)));
        QuestTracking.startTracking(player, done);
        playerData.clearInvocations();

        QuestRewardEvent reward = mock(QuestRewardEvent.class); // Its constructor sends the completion chat.
        when(reward.getPlayer()).thenReturn(player);
        when(reward.getQuest()).thenReturn(done);
        new QuestTracking.QuestTrackingEvents().onQuestCompleteEvent(reward);
        server.getScheduler().performOneTick();

        assertTrue(QuestTracking.isTracking(player, next));
        UUID playerId = player.getUniqueId();
        String nextId = id(next);
        playerData.verify(() -> PlayerData.setTrackedQuestRecord(eq(playerId), eq(nextId)));
        playerData.verify(() -> PlayerData.setTrackedQuestRecord(any(), eq(QuestStatusCodec.UNTRACKED)), never());
    }

    // ---- helpers -------------------------------------------------------------------------------------------------

    private static Quest quest(boolean accepted, boolean turnedIn, boolean trackable) {
        CustomQuest quest = mock(CustomQuest.class);
        UUID id = new UUID(7, nextId++);
        when(quest.getQuestID()).thenReturn(id);
        when(quest.isAccepted()).thenReturn(accepted);
        when(quest.getQuestName()).thenReturn("Quest " + id.getLeastSignificantBits());
        QuestObjectives objectives = mock(QuestObjectives.class);
        when(objectives.isTurnedIn()).thenReturn(turnedIn);
        when(quest.getQuestObjectives()).thenReturn(objectives);
        CustomQuestsConfigFields fields = mock(CustomQuestsConfigFields.class);
        when(fields.isTrackable()).thenReturn(trackable);
        when(quest.getCustomQuestsConfigFields()).thenReturn(fields);
        return quest;
    }

    private static String id(Quest quest) {
        return quest.getQuestID().toString();
    }

    private static void setStatic(Class<?> owner, String name, Object value) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }
}
