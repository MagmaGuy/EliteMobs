package com.magmaguy.elitemobs.playerdata.database.storage;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** EliteMobs#255: the optional tracked-quest record in the quest document. */
class QuestTrackedRecordCodecTest {
    private static final String ID = new UUID(0, 42).toString();

    @Test
    void aQuestIdRoundTrips() throws Exception {
        String json = QuestStatusCodec.encode(List.of(), List.of(), ID);
        assertEquals(ID, QuestStatusCodec.decode(json).tracked());
        assertEquals(1, JsonParser.parseString(json).getAsJsonObject().get("v").getAsInt(), "the version stays 1");
    }

    @Test
    void untrackedRoundTrips() throws Exception {
        String json = QuestStatusCodec.encode(List.of(), List.of(), QuestStatusCodec.UNTRACKED);
        assertEquals("none", QuestStatusCodec.decode(json).tracked());
    }

    @Test
    void noRecordWritesNoFieldAndDecodesAsNoRecord() throws Exception {
        String json = QuestStatusCodec.encode(List.of(), List.of(), null);
        assertFalse(JsonParser.parseString(json).getAsJsonObject().has("tracked"));
        assertNull(QuestStatusCodec.decode(json).tracked());
        assertEquals(json, QuestStatusCodec.encode(List.of(), List.of()), "the two-argument encode is unchanged");
    }

    @Test
    void anOldDocumentDecodesAsNoRecord() throws Exception {
        QuestStatusCodec.Decoded decoded = QuestStatusCodec.decode("{\"v\":1,\"quests\":[]}");
        assertNull(decoded.tracked());
        assertTrue(decoded.quests().isEmpty());
    }

    @Test
    void aMalformedRecordIsIgnoredWithoutLosingTheQuests() throws Exception {
        assertNull(QuestStatusCodec.decode("{\"v\":1,\"tracked\":\"not-a-quest\",\"quests\":[]}").tracked());
        assertNull(QuestStatusCodec.decode("{\"v\":1,\"tracked\":{\"x\":1},\"quests\":[]}").tracked());
        assertFalse(JsonParser.parseString(QuestStatusCodec.encode(List.of(), List.of(), "garbage"))
                .getAsJsonObject().has("tracked"), "an invalid record is never written");
    }

    @Test
    void anOlderReaderSeesAnOrdinaryVersionOneDocument() throws Exception {
        // What an older EliteMobs does with the document: parse it, read the quest list, ignore the rest.
        JsonObject document = PlayerDataJson.parseDocument(QuestStatusCodec.encode(List.of(), List.of(), ID));
        assertTrue(document.get("quests").isJsonArray());
    }
}
