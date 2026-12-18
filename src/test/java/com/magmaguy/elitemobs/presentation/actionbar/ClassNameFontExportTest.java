package com.magmaguy.elitemobs.presentation.actionbar;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the class-name font export writes into a pack being built. The swap into the live pack is ResourcePackExportTest's. */
final class ClassNameFontExportTest {
    private static final String FONT = "assets/elitemobs/font/combat_hud_class_name.json";
    private static final String SHEETS = "assets/elitemobs/textures/font/combat_hud_unicode/";
    private static final ClassNameFontExport.Source SHIPPED = path -> {
        InputStream in = ClassNameFontExportTest.class.getClassLoader().getResourceAsStream("em_rsp_defaults/" + path);
        if (in == null) throw new IOException("missing " + path);
        return in;
    };

    @TempDir
    Path folder;

    @Test
    void writesTheFontAndExactlyTheSheetsItNames() throws Exception {
        Path pack = folder.resolve("pack");

        ClassNameFontExport.writeCut(pack, points("聖騎士 광전사"), SHIPPED);

        Set<String> named = new TreeSet<>();
        JsonObject font = JsonParser.parseString(Files.readString(pack.resolve(FONT))).getAsJsonObject();
        for (JsonElement provider : font.getAsJsonArray("providers")) {
            JsonObject object = provider.getAsJsonObject();
            if (object.has("file") && object.get("file").getAsString().startsWith(ClassNameFontSubset.UNICODE_SHEETS))
                named.add(object.get("file").getAsString().substring(ClassNameFontSubset.UNICODE_SHEETS.length()));
        }
        assertFalse(named.isEmpty());
        assertEquals(named, sheetsIn(pack));
        assertTrue(ClassNameFontExport.present(pack));
    }

    @Test
    void latinNamesNeedNoSheet() throws Exception {
        Path pack = folder.resolve("pack");

        ClassNameFontExport.writeCut(pack, points("Paladin"), SHIPPED);

        assertEquals(Set.of(), sheetsIn(pack));
        assertTrue(ClassNameFontExport.present(pack));
    }

    @Test
    void theKeyFollowsTheJarAndTheCharactersButNotTheirOrder() {
        String key = ClassNameFontExport.key("jar-1", points("聖騎士"));

        assertEquals(key, ClassNameFontExport.key("jar-1", points("士騎聖")));
        assertNotEquals(key, ClassNameFontExport.key("jar-2", points("聖騎士")));
        assertNotEquals(key, ClassNameFontExport.key("jar-1", points("광전사")));
    }

    /** What a cut that failed part way left is taken out, so the whole font can go in its place. */
    @Test
    void removeTakesTheFontOutAndLeavesTheRest() throws Exception {
        Path pack = folder.resolve("pack");
        ClassNameFontExport.writeCut(pack, points("聖騎士 광전사"), SHIPPED);
        Files.writeString(pack.resolve(SHEETS + "LICENSE.txt"), "licence");
        Files.writeString(pack.resolve("assets/elitemobs/font/combat_hud_feedback.json"), "{}");

        ClassNameFontExport.remove(pack);

        assertFalse(ClassNameFontExport.present(pack));
        assertEquals(Set.of(), sheetsIn(pack));
        assertEquals("licence", Files.readString(pack.resolve(SHEETS + "LICENSE.txt")));
        assertEquals("{}", Files.readString(pack.resolve("assets/elitemobs/font/combat_hud_feedback.json")));
        ClassNameFontExport.remove(folder.resolve("empty"));
    }

    @Test
    void fullFontIsTheShippedOneFileForFile() throws Exception {
        Path pack = folder.resolve("pack");

        ClassNameFontExport.writeFull(pack, SHIPPED);

        try (InputStream shipped = SHIPPED.open(FONT)) {
            assertArrayEquals(shipped.readAllBytes(), Files.readAllBytes(pack.resolve(FONT)));
        }
        Set<String> sheets = sheetsIn(pack);
        assertEquals(447, sheets.size());
        try (InputStream shipped = SHIPPED.open(SHEETS + "w16_0.png")) {
            assertArrayEquals(shipped.readAllBytes(), Files.readAllBytes(pack.resolve(SHEETS + "w16_0.png")));
        }
    }

    @Test
    void aSheetThatCannotBeReadFailsTheCut() {
        ClassNameFontExport.Source noSheets = path -> {
            if (path.startsWith(SHEETS)) throw new IOException("unreadable");
            return SHIPPED.open(path);
        };

        assertThrows(IOException.class, () -> ClassNameFontExport.writeCut(folder.resolve("pack"), points("광전사"), noSheets));
        assertFalse(ClassNameFontExport.present(folder.resolve("pack")), "the definition is written last");
    }

    @Test
    void ownsTheFontAndItsSheetsOnly() {
        assertTrue(ClassNameFontExport.owns(FONT));
        assertTrue(ClassNameFontExport.owns(SHEETS + "w16_0.png"));
        assertTrue(ClassNameFontExport.owns(FONT.replace('/', '\\')), "Windows separators from a directory walk");
        assertFalse(ClassNameFontExport.owns(SHEETS + "LICENSE.txt"));
        assertFalse(ClassNameFontExport.owns("assets/elitemobs/font/combat_hud_feedback.json"));
        assertFalse(ClassNameFontExport.owns("assets/elitemobs/textures/font/other/w16_0.png"));
    }

    private static Set<Integer> points(String text) {
        Set<Integer> points = new TreeSet<>();
        text.codePoints().forEach(points::add);
        return points;
    }

    private static Set<String> sheetsIn(Path pack) throws IOException {
        Path directory = pack.resolve(SHEETS);
        if (!Files.isDirectory(directory)) return Set.of();
        try (Stream<Path> files = Files.list(directory)) {
            Set<String> names = new TreeSet<>();
            files.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".png")).forEach(names::add);
            return names;
        }
    }
}
