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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the pack export writes for the class-name font, into a folder standing in for the exported pack. */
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

        assertTrue(ClassNameFontExport.write(pack, folder.resolve("key"), "jar-1", points("聖騎士 광전사"), SHIPPED));

        Set<String> named = new TreeSet<>();
        JsonObject font = JsonParser.parseString(Files.readString(pack.resolve(FONT))).getAsJsonObject();
        for (JsonElement provider : font.getAsJsonArray("providers")) {
            JsonObject object = provider.getAsJsonObject();
            if (object.has("file") && object.get("file").getAsString().startsWith(ClassNameFontSubset.UNICODE_SHEETS))
                named.add(object.get("file").getAsString().substring(ClassNameFontSubset.UNICODE_SHEETS.length()));
        }
        assertFalse(named.isEmpty());
        assertEquals(named, sheetsIn(pack));
    }

    @Test
    void sheetsOfAnEarlierRequestAreRemovedAndTheLicenceStays() throws Exception {
        Path pack = folder.resolve("pack");
        Files.createDirectories(pack.resolve(SHEETS));
        Files.write(pack.resolve(SHEETS + "w16_7.png"), new byte[]{1});
        Files.writeString(pack.resolve(SHEETS + "LICENSE.txt"), "licence");

        ClassNameFontExport.write(pack, folder.resolve("key"), "jar-1", points("Paladin"), SHIPPED);

        assertEquals(Set.of(), sheetsIn(pack), "Latin names need no sheet, and the stale one must go");
        assertEquals("licence", Files.readString(pack.resolve(SHEETS + "LICENSE.txt")));
    }

    @Test
    void sameCharactersFromTheSameJarAreNotWrittenAgain() throws Exception {
        Path pack = folder.resolve("pack");
        ClassNameFontExport.write(pack, folder.resolve("key"), "jar-1", points("聖騎士"), SHIPPED);
        Files.writeString(pack.resolve(FONT), "left alone");

        assertFalse(ClassNameFontExport.write(pack, folder.resolve("key"), "jar-1", points("士騎聖"), SHIPPED));
        assertEquals("left alone", Files.readString(pack.resolve(FONT)));
    }

    @Test
    void newCharactersANewJarOrAMissingFontWriteAgain() throws Exception {
        Path pack = folder.resolve("pack");
        Path key = folder.resolve("key");
        ClassNameFontExport.write(pack, key, "jar-1", points("聖騎士"), SHIPPED);
        String first = Files.readString(pack.resolve(FONT));

        assertTrue(ClassNameFontExport.write(pack, key, "jar-1", points("광전사"), SHIPPED), "other characters");
        assertNotEquals(first, Files.readString(pack.resolve(FONT)));
        assertTrue(ClassNameFontExport.write(pack, key, "jar-2", points("광전사"), SHIPPED), "another jar");
        Files.delete(pack.resolve(FONT));
        assertTrue(ClassNameFontExport.write(pack, key, "jar-2", points("광전사"), SHIPPED), "a pack without the font");
    }

    /** A full disk or an unreadable sheet half way must not leave the pack with a font that names missing sheets. */
    @Test
    void aFontThatCannotBeWrittenLeavesTheOneInUseAlone() throws Exception {
        Path pack = folder.resolve("pack");
        Path key = folder.resolve("key");
        ClassNameFontExport.write(pack, key, "jar-1", points("聖騎士 광전사"), SHIPPED);
        String font = Files.readString(pack.resolve(FONT));
        Set<String> sheets = sheetsIn(pack);
        String keyBefore = Files.readString(key);
        assertFalse(sheets.isEmpty());
        int[] opened = {0};
        ClassNameFontExport.Source failsOnItsThirdSheet = path -> {
            if (path.startsWith(SHEETS) && ++opened[0] == 3) throw new IOException("disk full");
            return SHIPPED.open(path);
        };

        org.junit.jupiter.api.Assertions.assertThrows(IOException.class,
                () -> ClassNameFontExport.writeFull(pack, key, failsOnItsThirdSheet));

        assertEquals(font, Files.readString(pack.resolve(FONT)));
        assertEquals(sheets, sheetsIn(pack));
        assertEquals(keyBefore, Files.readString(key));
        assertFalse(Files.exists(pack.resolve(SHEETS).resolveSibling("combat_hud_unicode.tmp")), "no staging folder is left in the pack");
    }

    @Test
    void aCutThatCannotBeMadeLeavesTheOneInUseAlone() throws Exception {
        Path pack = folder.resolve("pack");
        Path key = folder.resolve("key");
        ClassNameFontExport.write(pack, key, "jar-1", points("聖騎士"), SHIPPED);
        String font = Files.readString(pack.resolve(FONT));
        Set<String> sheets = sheetsIn(pack);
        ClassNameFontExport.Source noSheets = path -> {
            if (path.startsWith(SHEETS)) throw new IOException("unreadable");
            return SHIPPED.open(path);
        };

        org.junit.jupiter.api.Assertions.assertThrows(IOException.class,
                () -> ClassNameFontExport.write(pack, key, "jar-1", points("광전사"), noSheets));

        assertEquals(font, Files.readString(pack.resolve(FONT)));
        assertEquals(sheets, sheetsIn(pack));
        assertTrue(Files.isRegularFile(key));
    }

    /**
     * The definition is replaced last, in one move. When that move fails, the sheets swapped in before it go
     * and the old ones come back, so the definition still in place names sheets that are there.
     */
    @Test
    void aDefinitionThatCannotBeReplacedLeavesTheOldFontWorking() throws Exception {
        Path pack = folder.resolve("pack");
        Path key = folder.resolve("key");
        ClassNameFontExport.write(pack, key, "jar-1", points("聖騎士 광전사"), SHIPPED);
        Files.writeString(pack.resolve(SHEETS + "LICENSE.txt"), "licence");
        java.util.Map<String, String> before = snapshot(pack);
        assertFalse(sheetsIn(pack).isEmpty());

        org.junit.jupiter.api.Assertions.assertThrows(IOException.class, () -> ClassNameFontExport.write(pack, key,
                "jar-1", points("광전사"), SHIPPED, (from, to) -> {
                    throw new IOException("cannot replace " + to.getFileName());
                }));

        assertEquals(before, snapshot(pack), "the old definition and every sheet it names, byte for byte, and nothing else");
        assertFalse(Files.exists(key), "no key, so the next start writes the font again");
        assertTrue(ClassNameFontExport.write(pack, key, "jar-1", points("광전사"), SHIPPED), "and that write succeeds");
    }

    /** The reviewer's case: something left where the definition is staged. */
    @Test
    void aLeftoverWhereTheDefinitionIsStagedDoesNotStopTheWrite() throws Exception {
        Path pack = folder.resolve("pack");
        Path key = folder.resolve("key");
        ClassNameFontExport.write(pack, key, "jar-1", points("聖騎士"), SHIPPED);
        Files.createDirectories(pack.resolve(FONT + ".tmp"));

        assertTrue(ClassNameFontExport.write(pack, key, "jar-1", points("광전사"), SHIPPED));

        assertFalse(Files.exists(pack.resolve(FONT + ".tmp")));
        assertTrue(Files.isRegularFile(pack.resolve(FONT)));
    }

    @Test
    void fullFontIsTheShippedOneFileForFile() throws Exception {
        Path pack = folder.resolve("pack");
        Files.createDirectories(pack.resolve(SHEETS));
        Files.write(pack.resolve(SHEETS + "w16_999.png"), new byte[]{1});

        ClassNameFontExport.writeFull(pack, folder.resolve("key"), SHIPPED);

        try (InputStream shipped = SHIPPED.open(FONT)) {
            assertArrayEquals(shipped.readAllBytes(), Files.readAllBytes(pack.resolve(FONT)));
        }
        Set<String> sheets = sheetsIn(pack);
        assertEquals(447, sheets.size());
        assertFalse(sheets.contains("w16_999.png"));
        try (InputStream shipped = SHIPPED.open(SHEETS + "w16_0.png")) {
            assertArrayEquals(shipped.readAllBytes(), Files.readAllBytes(pack.resolve(SHEETS + "w16_0.png")));
        }
        assertTrue(ClassNameFontExport.write(pack, folder.resolve("key"), "jar-1", points("Paladin"), SHIPPED),
                "a later export may cut the full font down again");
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

    /** Every file in the pack, by its path, with a digest of its bytes. */
    private static java.util.Map<String, String> snapshot(Path pack) throws Exception {
        java.util.Map<String, String> files = new java.util.TreeMap<>();
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        try (Stream<Path> walk = Files.walk(pack)) {
            for (Path path : walk.toList())
                files.put(pack.relativize(path).toString().replace('\\', '/'), Files.isDirectory(path) ? "dir"
                        : java.util.HexFormat.of().formatHex(digest.digest(Files.readAllBytes(path))));
        }
        return files;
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
