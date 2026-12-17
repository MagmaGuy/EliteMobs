package com.magmaguy.elitemobs.presentation.actionbar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The class-name font cut down to the characters a server's class names use, against the shipped full font. */
final class ClassNameFontSubsetTest {
    private static final String PACK = "em_rsp_defaults/assets/elitemobs/";
    private static final String UNICODE = "elitemobs:font/combat_hud_unicode/";
    private static JsonObject fullFont;
    /** Where the shipped font draws each character from: sheet name, column, row. */
    private static final Map<Integer, Cell> shipped = new HashMap<>();

    private record Cell(String sheet, int column, int row, int ascent, int height) { }

    @BeforeAll
    static void readShippedFont() throws Exception {
        try (InputStream in = resource(PACK + "font/combat_hud_class_name.json")) {
            fullFont = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        forEachUnicodeCell(fullFont, shipped);
    }

    @Test
    void namesInBasicLatinNeedNoSheetOfOurOwn() throws Exception {
        ClassNameFontSubset.Result result = subset("Paladin Berserker Ranger Cleric Spellcaster ...");

        assertTrue(result.sheets().isEmpty(), "Latin letters come from the client's own font textures");
        for (JsonElement provider : providers(result)) {
            JsonObject object = provider.getAsJsonObject();
            assertFalse(object.has("file") && object.get("file").getAsString().startsWith(UNICODE));
        }
        assertEquals(fullFont.getAsJsonArray("providers").get(3), providers(result).get(3),
                "the shifted copies of the client's own font stay as they are");
    }

    @Test
    void everyRequestedGlyphKeepsItsExactPixels() throws Exception {
        String names = "聖騎士 광전사 しゅごしゃ Χρονομάντης";
        ClassNameFontSubset.Result result = subset(names);

        Map<Integer, Cell> cut = new HashMap<>();
        forEachUnicodeCell(JsonParser.parseString(result.fontJson()).getAsJsonObject(), cut);
        int compared = 0;
        for (int codePoint : names.codePoints().toArray()) {
            Cell source = shipped.get(codePoint);
            if (source == null) continue; // drawn by the client's own font textures
            Cell target = cut.get(codePoint);
            assertNotNull(target, "U+" + Integer.toHexString(codePoint) + " must be in the cut font");
            assertEquals(source.ascent(), target.ascent());
            assertEquals(source.height(), target.height());
            assertArrayEquals(cell(sourceSheet(source.sheet()), source), cell(sheetOf(result, target.sheet()), target),
                    "pixels of U+" + Integer.toHexString(codePoint));
            compared++;
        }
        assertTrue(compared >= 9, "the fixture must exercise glyphs from our sheets, compared " + compared);
    }

    @Test
    void onlyRequestedCharactersAreMapped() throws Exception {
        ClassNameFontSubset.Result result = subset("聖騎士");

        Map<Integer, Cell> cut = new HashMap<>();
        forEachUnicodeCell(JsonParser.parseString(result.fontJson()).getAsJsonObject(), cut);
        assertEquals(new TreeSet<>(List.of((int) '聖', (int) '騎', (int) '士')), new TreeSet<>(cut.keySet()));
        assertEquals(result.sheets().keySet(), sheetNames(result), "every written sheet is used and every used sheet written");
    }

    @Test
    void glyphsOfOneWidthFillSheetsOf256() throws Exception {
        // 300 consecutive ideographs, all 16 pixels wide in the shipped font.
        Set<Integer> wanted = new LinkedHashSet<>();
        for (int codePoint = 0x4E00; wanted.size() < 300; codePoint++) {
            Cell cell = shipped.get(codePoint);
            if (cell != null && cell.sheet().startsWith("w16_")) wanted.add(codePoint);
        }
        ClassNameFontSubset.Result result = ClassNameFontSubset.build(fullFont, ClassNameFontSubsetTest::sourceSheet, wanted);

        assertEquals(List.of("w16_0.png", "w16_1.png"), new ArrayList<>(result.sheets().keySet()));
        BufferedImage first = ImageIO.read(new ByteArrayInputStream(result.sheets().get("w16_0.png")));
        BufferedImage second = ImageIO.read(new ByteArrayInputStream(result.sheets().get("w16_1.png")));
        assertEquals(256, first.getWidth());
        assertEquals(256, first.getHeight());
        assertEquals(256, second.getWidth());
        assertEquals(48, second.getHeight(), "44 glyphs take three rows of sixteen");
    }

    @Test
    void charactersBeyondTheBasicPlaneAreCut() throws Exception {
        int astral = shipped.keySet().stream().filter(codePoint -> codePoint > 0xFFFF).sorted().findFirst().orElseThrow();
        ClassNameFontSubset.Result result = ClassNameFontSubset.build(fullFont, ClassNameFontSubsetTest::sourceSheet, Set.of(astral));

        Map<Integer, Cell> cut = new HashMap<>();
        forEachUnicodeCell(JsonParser.parseString(result.fontJson()).getAsJsonObject(), cut);
        assertEquals(Set.of(astral), cut.keySet());
        Cell source = shipped.get(astral);
        assertArrayEquals(cell(sourceSheet(source.sheet()), source), cell(sheetOf(result, cut.get(astral).sheet()), cut.get(astral)));
    }

    @Test
    void charactersTheFontLacksAreIgnored() throws Exception {
        ClassNameFontSubset.Result result = ClassNameFontSubset.build(fullFont, ClassNameFontSubsetTest::sourceSheet,
                Set.of(0xF0000, 0x10FFFF));

        assertTrue(result.sheets().isEmpty());
    }

    @Test
    void otherCharactersFallBackToTheDefaultFont() throws Exception {
        JsonArray providers = providers(subset("聖騎士"));
        JsonObject last = providers.get(providers.size() - 1).getAsJsonObject();

        assertEquals("reference", last.get("type").getAsString());
        assertEquals("minecraft:default", last.get("id").getAsString());
    }

    @Test
    void sameRequestGivesTheSameFiles() throws Exception {
        ClassNameFontSubset.Result first = subset("聖騎士 광전사");
        ClassNameFontSubset.Result second = subset("광전사 聖騎士");

        assertEquals(first.fontJson(), second.fontJson());
        assertEquals(first.sheets().keySet(), second.sheets().keySet());
        for (String name : first.sheets().keySet()) assertArrayEquals(first.sheets().get(name), second.sheets().get(name), name);
    }

    private static ClassNameFontSubset.Result subset(String text) throws Exception {
        Set<Integer> codePoints = new LinkedHashSet<>();
        text.codePoints().forEach(codePoints::add);
        return ClassNameFontSubset.build(fullFont, ClassNameFontSubsetTest::sourceSheet, codePoints);
    }

    private static JsonArray providers(ClassNameFontSubset.Result result) {
        return JsonParser.parseString(result.fontJson()).getAsJsonObject().getAsJsonArray("providers");
    }

    private static Set<String> sheetNames(ClassNameFontSubset.Result result) {
        Set<String> names = new LinkedHashSet<>();
        for (JsonElement provider : providers(result)) {
            JsonObject object = provider.getAsJsonObject();
            if (object.has("file") && object.get("file").getAsString().startsWith(UNICODE))
                names.add(object.get("file").getAsString().substring(UNICODE.length()));
        }
        return names;
    }

    private static void forEachUnicodeCell(JsonObject font, Map<Integer, Cell> into) {
        for (JsonElement element : font.getAsJsonArray("providers")) {
            JsonObject provider = element.getAsJsonObject();
            if (!provider.has("file") || !provider.get("file").getAsString().startsWith(UNICODE)) continue;
            String sheet = provider.get("file").getAsString().substring(UNICODE.length());
            JsonArray rows = provider.getAsJsonArray("chars");
            for (int row = 0; row < rows.size(); row++) {
                int[] codePoints = rows.get(row).getAsString().codePoints().toArray();
                for (int column = 0; column < codePoints.length; column++) {
                    if (codePoints[column] != 0)
                        into.put(codePoints[column], new Cell(sheet, column, row,
                                provider.get("ascent").getAsInt(), provider.get("height").getAsInt()));
                }
            }
        }
    }

    private static int[] cell(BufferedImage sheet, Cell cell) {
        int width = sheet.getWidth() / 16;
        return sheet.getRGB(cell.column() * width, cell.row() * 16, width, 16, null, 0, width);
    }

    private static BufferedImage sheetOf(ClassNameFontSubset.Result result, String name) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(result.sheets().get(name)));
    }

    private static BufferedImage sourceSheet(String name) throws java.io.IOException {
        try (InputStream in = resource(PACK + "textures/font/combat_hud_unicode/" + name)) {
            return ImageIO.read(in);
        }
    }

    private static InputStream resource(String path) {
        InputStream in = ClassNameFontSubsetTest.class.getClassLoader().getResourceAsStream(path);
        assertNotNull(in, "missing test resource " + path);
        return in;
    }
}
