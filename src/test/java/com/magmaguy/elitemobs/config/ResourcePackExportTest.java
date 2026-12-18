package com.magmaguy.elitemobs.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.magmaguy.elitemobs.config.ResourcePackExport.Outcome;
import com.magmaguy.elitemobs.config.ResourcePackExport.Step;
import com.magmaguy.elitemobs.presentation.actionbar.ClassNameFontExport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The resource pack export, in a folder standing in for {@code plugins/EliteMobs}. ResourcePackManager merges every
 * folder inside {@code resource_pack}, so after any failure the only folder there may be the live pack, and the live
 * pack must be the one that was there, byte for byte.
 */
final class ResourcePackExportTest {
    private static final String FONT = "assets/elitemobs/font/combat_hud_class_name.json";
    private static final String SHEETS = "assets/elitemobs/textures/font/combat_hud_unicode/";
    private static final ClassNameFontExport.Source SHIPPED = path -> {
        InputStream in = ResourcePackExportTest.class.getClassLoader().getResourceAsStream("em_rsp_defaults/" + path);
        if (in == null) throw new IOException("missing " + path);
        return in;
    };
    /** Characters the first pack is cut for, and the ones a later start asks for. */
    private static final Set<Integer> OLD_NAMES = points("聖騎士 Paladin");
    private static final Set<Integer> NEW_NAMES = points("광전사 Berserker");

    @TempDir
    Path plugin;

    private Path exports() {
        return plugin.resolve("resource_pack");
    }

    private Path live() {
        return exports().resolve(ResourcePackExport.PACK);
    }

    /** The jar's pack, without the font: two files whose content names the jar they came from. */
    private static ResourcePackExport.PackCopy jar(String version) {
        return folder -> {
            Files.createDirectories(folder.resolve("assets/elitemobs/models"));
            Files.writeString(folder.resolve("assets/elitemobs/models/sword.json"), "{\"jar\":\"" + version + "\"}");
            Files.createDirectories(folder.resolve(SHEETS));
            Files.writeString(folder.resolve(SHEETS + "LICENSE.txt"), "licence " + version);
        };
    }

    private ResourcePackExport export(String jar, Set<Integer> names, Set<Step> failing) throws IOException {
        Files.createDirectories(exports());
        return new ResourcePackExport(exports(), jar, names, jar(jar), SHIPPED, step -> {
            if (failing.contains(step)) throw new IOException("injected failure at " + step);
        });
    }

    private Outcome run(String jar, Set<Integer> names, Set<Step> failing) throws IOException {
        return export(jar, names, failing).run();
    }

    private Outcome run(String jar, Set<Integer> names) throws IOException {
        return run(jar, names, Set.of());
    }

    @Test
    void aFirstStartBuildsTheWholePackWithTheCutFont() throws Exception {
        assertEquals(Outcome.EXPORTED, run("jar-1", OLD_NAMES));

        assertEquals("{\"jar\":\"jar-1\"}", Files.readString(live().resolve("assets/elitemobs/models/sword.json")));
        assertTrue(ClassNameFontExport.present(live()));
        assertTrue(sheets(live()).size() < 10, "cut, not the 447 shipped sheets: " + sheets(live()));
        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()));
        assertFalse(Files.exists(plugin.resolve(ResourcePackExport.WORK)), "nothing left beside resource_pack");
        assertEquals(expected("jar-1", OLD_NAMES), snapshot(live()));
    }

    /** ResourcePackManager rebuilds on any change, so a start with nothing new must not write a byte or a time. */
    @Test
    void anUnchangedStartTouchesNoFile() throws Exception {
        run("jar-1", OLD_NAMES);
        ageEverything(plugin);
        Map<String, String> before = snapshotWithTimes(plugin);

        assertEquals(Outcome.UNCHANGED, run("jar-1", points("Paladin 士騎聖")));

        assertEquals(before, snapshotWithTimes(plugin));
    }

    @Test
    void aNewJarAMissingPackOrOtherCharactersRebuildThePack() throws Exception {
        run("jar-1", OLD_NAMES);

        assertEquals(Outcome.EXPORTED, run("jar-2", OLD_NAMES), "another jar");
        assertEquals(expected("jar-2", OLD_NAMES), snapshot(live()));

        assertEquals(Outcome.EXPORTED, run("jar-2", NEW_NAMES), "other characters");
        assertEquals(expected("jar-2", NEW_NAMES), snapshot(live()));

        ResourcePackExport.deleteTree(live());
        assertEquals(Outcome.EXPORTED, run("jar-2", NEW_NAMES), "no pack");
        assertEquals(expected("jar-2", NEW_NAMES), snapshot(live()));

        Files.delete(live().resolve(FONT));
        assertEquals(Outcome.EXPORTED, run("jar-2", NEW_NAMES), "a pack without its font");
        assertEquals(expected("jar-2", NEW_NAMES), snapshot(live()));
    }

    /**
     * Every step up to the move that puts the new pack in place: a failure there leaves the pack in use exactly as it
     * was, nothing but that pack inside resource_pack and nothing beside it, and the next start builds the right pack.
     */
    @ParameterizedTest
    @EnumSource(value = Step.class, names = {"STAGE", "COPY", "FORGET_MARKERS", "SET_ASIDE", "MOVE_IN"})
    void aFailureBeforeTheNewPackIsInPlaceLeavesTheOldOneAlone(Step failing) throws Exception {
        assertFailureLeavesOldPack(EnumSet.of(failing));
    }

    /** The whole font, the way out when the cut fails, fails as well, or the cut cannot be taken out first. */
    @ParameterizedTest
    @EnumSource(value = Step.class, names = {"CLEAR_CUT_FONT", "FULL_FONT"})
    void aFontThatCannotBeWrittenEitherWayLeavesTheOldPackAlone(Step failing) throws Exception {
        assertFailureLeavesOldPack(EnumSet.of(Step.CUT_FONT, failing));
    }

    private void assertFailureLeavesOldPack(Set<Step> failing) throws Exception {
        run("jar-1", OLD_NAMES);
        Map<String, String> before = snapshot(live());

        assertThrows(IOException.class, () -> run("jar-2", NEW_NAMES, failing));

        assertEquals(before, snapshot(live()), "the pack in use, byte for byte");
        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()), "nothing for ResourcePackManager to merge");
        assertFalse(Files.exists(plugin.resolve(ResourcePackExport.WORK)), "no staging left beside resource_pack");
        assertNextStartsEndRight("jar-2", NEW_NAMES);
    }

    /**
     * A failed build whose staging cannot be removed either: the staging stays beside resource_pack, never inside it,
     * the first failure is the one reported, and the next start removes it.
     */
    @Test
    void stagingThatCannotBeRemovedStaysOutsideAndGoesNextStart() throws Exception {
        run("jar-1", OLD_NAMES);
        Map<String, String> before = snapshot(live());

        IOException failure = assertThrows(IOException.class,
                () -> run("jar-2", NEW_NAMES, EnumSet.of(Step.COPY, Step.CLEAN_UP)));

        assertTrue(failure.getMessage().contains("COPY"), failure.getMessage());
        assertEquals(1, failure.getSuppressed().length, "the clean-up failure rides along");
        assertEquals(before, snapshot(live()));
        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()));
        assertTrue(Files.isDirectory(plugin.resolve(ResourcePackExport.WORK).resolve(ResourcePackExport.STAGING)));
        assertNextStartsEndRight("jar-2", NEW_NAMES);
    }

    /** A cut that fails gives the whole font and no key, so the next start cuts it again. */
    @Test
    void aCutThatFailsShipsTheWholeFontAndTriesAgainNextStart() throws Exception {
        run("jar-1", OLD_NAMES);

        assertEquals(Outcome.EXPORTED_WITH_FULL_FONT, run("jar-2", NEW_NAMES, EnumSet.of(Step.CUT_FONT)));

        assertEquals(447, sheets(live()).size(), "the whole shipped font");
        try (InputStream shipped = SHIPPED.open(FONT)) {
            assertEquals(new String(shipped.readAllBytes()), Files.readString(live().resolve(FONT)));
        }
        assertEquals("{\"jar\":\"jar-2\"}", Files.readString(live().resolve("assets/elitemobs/models/sword.json")));
        assertFalse(Files.exists(exports().resolve(ResourcePackExport.FONT_KEY_FILE)), "no key kept");
        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()));
        assertFalse(Files.exists(plugin.resolve(ResourcePackExport.WORK)));
        assertEquals(Outcome.EXPORTED, run("jar-2", NEW_NAMES), "the next start cuts it");
        assertEquals(expected("jar-2", NEW_NAMES), snapshot(live()));
        assertEquals(Outcome.UNCHANGED, run("jar-2", NEW_NAMES));
    }

    /** The class names' characters could not be listed: the whole font, no key. */
    @Test
    void namesThatCannotBeListedShipTheWholeFont() throws Exception {
        assertEquals(Outcome.EXPORTED_WITH_FULL_FONT, run("jar-1", null));
        assertEquals(447, sheets(live()).size());
        assertFalse(Files.exists(exports().resolve(ResourcePackExport.FONT_KEY_FILE)));
    }

    /**
     * The new pack cannot be moved in and the old one cannot be moved back. The old pack is complete beside
     * resource_pack, not inside it, and the next start puts it back and builds the new one.
     */
    @Test
    void anOldPackThatCannotBeMovedBackIsKeptOutsideAndRecovered() throws Exception {
        run("jar-1", OLD_NAMES);
        Map<String, String> before = snapshot(live());

        assertThrows(IOException.class, () -> run("jar-2", NEW_NAMES, EnumSet.of(Step.MOVE_IN, Step.PUT_BACK)));

        assertEquals(List.of(), folders(exports()), "no half-built pack in the cluster");
        Path previous = plugin.resolve(ResourcePackExport.WORK).resolve(ResourcePackExport.PREVIOUS);
        assertEquals(before, snapshot(previous), "the old pack, whole");
        assertFalse(Files.exists(plugin.resolve(ResourcePackExport.WORK).resolve(ResourcePackExport.STAGING)));

        // Only the recovery: the old pack goes back where it was before anything else happens.
        assertThrows(IOException.class, () -> run("jar-2", NEW_NAMES, EnumSet.of(Step.STAGE)));
        assertEquals(before, snapshot(live()));
        assertNextStartsEndRight("jar-2", NEW_NAMES);
    }

    /** After the new pack is in place: the old one could not be removed, or a marker could not be written. */
    @ParameterizedTest
    @EnumSource(value = Step.class, names = {"WRITE_CHECKSUM", "WRITE_FONT_KEY"})
    void aMarkerThatCannotBeWrittenMakesTheNextStartBuildAgain(Step failing) throws Exception {
        run("jar-1", OLD_NAMES);

        assertThrows(IOException.class, () -> run("jar-2", NEW_NAMES, EnumSet.of(failing)));

        assertEquals(expected("jar-2", NEW_NAMES), snapshot(live()), "the new pack is complete");
        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()));
        assertFalse(Files.exists(plugin.resolve(ResourcePackExport.WORK)));
        assertFalse(Files.exists(exports().resolve(ResourcePackExport.FONT_KEY_FILE)));
        assertEquals(Outcome.EXPORTED, run("jar-2", NEW_NAMES));
        assertEquals(Outcome.UNCHANGED, run("jar-2", NEW_NAMES));
    }

    @Test
    void anOldPackThatCannotBeRemovedIsLeftOutsideAndRemovedNextStart() throws Exception {
        run("jar-1", OLD_NAMES);

        assertEquals(Outcome.EXPORTED, run("jar-2", NEW_NAMES, EnumSet.of(Step.DROP_PREVIOUS)));

        assertEquals(expected("jar-2", NEW_NAMES), snapshot(live()));
        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()));
        assertTrue(Files.isDirectory(plugin.resolve(ResourcePackExport.WORK).resolve(ResourcePackExport.PREVIOUS)));

        assertEquals(Outcome.UNCHANGED, run("jar-2", NEW_NAMES));
        assertFalse(Files.exists(plugin.resolve(ResourcePackExport.WORK)));
        assertEquals(expected("jar-2", NEW_NAMES), snapshot(live()));
    }

    /** A leftover that cannot be cleared stops the export before the pack in use is touched. */
    @Test
    void aLeftoverThatCannotBeClearedLeavesThePackAlone() throws Exception {
        run("jar-1", OLD_NAMES);
        Map<String, String> before = snapshot(live());
        Files.createDirectories(plugin.resolve(ResourcePackExport.WORK).resolve(ResourcePackExport.STAGING));

        assertThrows(IOException.class, () -> run("jar-2", NEW_NAMES, EnumSet.of(Step.RECOVER)));

        assertEquals(before, snapshot(live()));
        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()));
        assertNextStartsEndRight("jar-2", NEW_NAMES);
    }

    /** 10.9.27 and earlier staged and set the pack aside inside resource_pack, where ResourcePackManager merges it. */
    @Test
    void leftoversOfEarlierVersionsInsideResourcePackAreRemoved() throws Exception {
        run("jar-1", OLD_NAMES);
        jar("half").copyInto(exports().resolve(ResourcePackExport.OLD_STAGING));
        jar("old").copyInto(exports().resolve(ResourcePackExport.OLD_PREVIOUS));
        ageEverything(live());
        Map<String, String> before = snapshotWithTimes(live());

        assertEquals(Outcome.UNCHANGED, run("jar-1", OLD_NAMES));

        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()));
        assertEquals(before, snapshotWithTimes(live()), "the current pack is not rewritten");
    }

    /** 10.9.27 stopped after moving the pack aside: its only copy is the backup inside resource_pack. */
    @Test
    void anEarlierVersionsSetAsidePackIsPutBack() throws Exception {
        jar("old").copyInto(exports().resolve(ResourcePackExport.OLD_PREVIOUS));
        jar("half").copyInto(exports().resolve(ResourcePackExport.OLD_STAGING));
        Map<String, String> old = snapshot(exports().resolve(ResourcePackExport.OLD_PREVIOUS));

        assertThrows(IOException.class, () -> run("jar-1", OLD_NAMES, EnumSet.of(Step.STAGE)));

        assertEquals(old, snapshot(live()), "put back before anything else");
        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()));
        assertNextStartsEndRight("jar-1", OLD_NAMES);
    }

    /** A link left where the staging goes is removed, never followed: what it points at stays. */
    @Test
    void aLinkInTheWorkFolderIsRemovedNotFollowed() throws Exception {
        Path outside = Files.createDirectories(plugin.resolve("elsewhere"));
        Files.writeString(outside.resolve("keep.txt"), "keep");
        Path work = Files.createDirectories(plugin.resolve(ResourcePackExport.WORK));
        link(work.resolve(ResourcePackExport.STAGING), outside);

        run("jar-1", OLD_NAMES);

        assertEquals("keep", Files.readString(outside.resolve("keep.txt")));
        assertFalse(Files.exists(work));
    }

    /**
     * The work folder itself is a link to somewhere that happens to hold folders with the names used here. Only the
     * link is removed: nothing behind it is read, moved into the pack or deleted.
     */
    @Test
    void aWorkFolderThatIsALinkIsRemovedNotFollowed() throws Exception {
        Path outside = Files.createDirectories(plugin.resolve("elsewhere"));
        Files.createDirectories(outside.resolve(ResourcePackExport.STAGING));
        Files.writeString(outside.resolve(ResourcePackExport.STAGING).resolve("keep.txt"), "keep");
        Files.createDirectories(outside.resolve(ResourcePackExport.PREVIOUS).resolve("assets"));
        Files.writeString(outside.resolve(ResourcePackExport.PREVIOUS).resolve("assets/theirs.txt"), "theirs");
        Map<String, String> before = snapshot(outside);
        link(plugin.resolve(ResourcePackExport.WORK), outside);

        assertEquals(Outcome.EXPORTED, run("jar-1", OLD_NAMES));

        assertEquals(before, snapshot(outside), "what the link points at is as it was");
        assertEquals(expected("jar-1", OLD_NAMES), snapshot(live()), "the pack is the jar's, not what lay behind the link");
        assertFalse(Files.exists(plugin.resolve(ResourcePackExport.WORK), LinkOption.NOFOLLOW_LINKS));
    }

    /**
     * A leftover of an earlier version leaves resource_pack in one rename, before anything in it is deleted. When the
     * deleting then fails, what remains is beside resource_pack, where ResourcePackManager does not look.
     */
    @Test
    void anEarlierVersionsLeftoverLeavesResourcePackBeforeItIsDeleted() throws Exception {
        run("jar-1", OLD_NAMES);
        Map<String, String> before = snapshot(live());
        jar("half").copyInto(exports().resolve(ResourcePackExport.OLD_STAGING));
        jar("old").copyInto(exports().resolve(ResourcePackExport.OLD_PREVIOUS));

        assertThrows(IOException.class, () -> run("jar-2", NEW_NAMES, EnumSet.of(Step.CLEAR_WORK)));

        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()), "both leftovers are out of resource_pack");
        assertEquals(List.of(ResourcePackExport.OLD_PREVIOUS, ResourcePackExport.OLD_STAGING),
                folders(plugin.resolve(ResourcePackExport.WORK)), "whole, beside resource_pack");
        assertEquals(before, snapshot(live()));
        assertNextStartsEndRight("jar-2", NEW_NAMES);
    }

    /**
     * A leftover that cannot be moved out stays whole and is reported, and the export goes on with the whole font.
     * ResourcePackManager merges the leftover's font definition with the new pack's, so every sheet either one names
     * must be there, and the same sheet in both folders.
     */
    @Test
    void anEarlierVersionsLeftoverThatCannotBeMovedOutStaysWholeWithTheWholeFontBesideIt() throws Exception {
        run("jar-1", OLD_NAMES);
        Path leftover = earlierVersionsPack(ResourcePackExport.OLD_PREVIOUS);
        Map<String, String> whole = snapshot(leftover);

        ResourcePackExport export = export("jar-2", NEW_NAMES, EnumSet.of(Step.TAKE_OUT));
        assertEquals(Outcome.EXPORTED_WITH_FULL_FONT, export.run());

        assertEquals(List.of(leftover), export.leftInside().stream().map(ResourcePackExport.Leftover::folder).toList());
        assertTrue(export.leftInside().get(0).why().getMessage().contains("TAKE_OUT"), "the cause, for the log");
        assertEquals(whole, snapshot(leftover), "not a file of it is deleted");
        assertEquals("{\"jar\":\"jar-2\"}", Files.readString(live().resolve("assets/elitemobs/models/sword.json")));
        assertMergedFontResolves(live(), leftover);
        assertFalse(Files.exists(exports().resolve(ResourcePackExport.FONT_KEY_FILE)), "no key: the font is cut later");

        assertNextStartsEndRight("jar-2", NEW_NAMES);
    }

    /**
     * Windows refuses to rename a folder while something holds one of its files open, as a virus scanner does. Here
     * it is the earlier version's font definition, which names all 447 sheets: the folder stays whole.
     */
    @Test
    void anEarlierVersionsLeftoverWithItsFontDefinitionHeldOpenStaysWhole() throws Exception {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        run("jar-1", OLD_NAMES);
        Path leftover = earlierVersionsPack(ResourcePackExport.OLD_PREVIOUS);
        Map<String, String> whole = snapshot(leftover);

        ResourcePackExport export = export("jar-2", NEW_NAMES, Set.of());
        try (InputStream open = new java.io.FileInputStream(leftover.resolve(FONT).toFile())) {
            assertEquals(Outcome.EXPORTED_WITH_FULL_FONT, export.run());

            assertEquals(List.of(leftover), export.leftInside().stream().map(ResourcePackExport.Leftover::folder).toList());
            assertEquals(whole, snapshot(leftover), "every sheet its definition names is still there");
            assertMergedFontResolves(live(), leftover);
        }

        assertNextStartsEndRight("jar-2", NEW_NAMES);
    }

    /** The caller reports a leftover whatever the export does next. */
    @Test
    void aLeftoverIsKnownEvenWhenTheExportThenFails() throws Exception {
        run("jar-1", OLD_NAMES);
        Path leftover = earlierVersionsPack(ResourcePackExport.OLD_STAGING);
        ResourcePackExport export = export("jar-2", NEW_NAMES, EnumSet.of(Step.TAKE_OUT, Step.STAGE));

        assertThrows(IOException.class, export::run);

        assertEquals(List.of(leftover), export.leftInside().stream().map(ResourcePackExport.Leftover::folder).toList());
    }

    /** A complete pack as 10.9.27 exported it, the whole font included, left inside resource_pack. */
    private Path earlierVersionsPack(String name) throws IOException {
        Path leftover = exports().resolve(name).toAbsolutePath();
        jar("old").copyInto(leftover);
        ClassNameFontExport.writeFull(leftover, SHIPPED);
        return leftover;
    }

    /**
     * What ResourcePackManager's merge needs of the fonts in these packs: it joins their definitions' providers and
     * puts their files in one tree, so every sheet a definition names must be in some pack, and a sheet two packs
     * hold must be the same sheet.
     */
    private static void assertMergedFontResolves(Path... packs) throws Exception {
        String prefix = "elitemobs:font/combat_hud_unicode/";
        Map<String, String> sheets = new TreeMap<>();
        Set<String> named = new TreeSet<>();
        for (Path pack : packs) {
            JsonObject font = JsonParser.parseString(Files.readString(pack.resolve(FONT))).getAsJsonObject();
            for (JsonElement provider : font.getAsJsonArray("providers")) {
                JsonElement file = provider.getAsJsonObject().get("file");
                if (file != null && file.getAsString().startsWith(prefix)) named.add(file.getAsString().substring(prefix.length()));
            }
            for (Map.Entry<String, String> sheet : snapshot(pack.resolve(SHEETS)).entrySet()) {
                if (!sheet.getKey().endsWith(".png")) continue;
                String other = sheets.putIfAbsent(sheet.getKey(), sheet.getValue());
                assertTrue(other == null || other.equals(sheet.getValue()), "one sheet name, two different sheets: " + sheet.getKey());
            }
        }
        assertTrue(named.size() > 400, "the whole font's sheets are named: " + named.size());
        for (String sheet : named) assertTrue(sheets.containsKey(sheet), "a definition names a sheet no pack holds: " + sheet);
    }

    /** A symbolic link, or on Windows without the right to make one, a junction, which needs none. */
    private static void link(Path link, Path target) throws Exception {
        try {
            Files.createSymbolicLink(link, target);
            return;
        } catch (IOException | UnsupportedOperationException noSymbolicLinks) {
            if (!System.getProperty("os.name").startsWith("Windows")) throw noSymbolicLinks;
        }
        Process junction = new ProcessBuilder("cmd", "/c", "mklink", "/J", link.toString(), target.toString())
                .redirectErrorStream(true).start();
        String output = new String(junction.getInputStream().readAllBytes());
        assertEquals(0, junction.waitFor(), output);
    }

    private void assertNextStartsEndRight(String jar, Set<Integer> names) throws Exception {
        assertEquals(Outcome.EXPORTED, run(jar, names));
        assertEquals(expected(jar, names), snapshot(live()));
        assertEquals(List.of(ResourcePackExport.PACK), folders(exports()));
        assertFalse(Files.exists(plugin.resolve(ResourcePackExport.WORK)));
        assertTrue(Files.isRegularFile(exports().resolve(ResourcePackExport.FONT_KEY_FILE)), "the cut font's key");
        assertEquals(Outcome.UNCHANGED, run(jar, names));
    }

    /** The pack a clean export builds from this jar for these characters. */
    private Map<String, String> expected(String jar, Set<Integer> names) throws Exception {
        Path reference = Files.createTempDirectory(plugin, "reference");
        Path exports = Files.createDirectories(reference.resolve("resource_pack"));
        new ResourcePackExport(exports, jar, names, jar(jar), SHIPPED).run();
        Map<String, String> files = snapshot(exports.resolve(ResourcePackExport.PACK));
        ResourcePackExport.deleteTree(reference);
        return files;
    }

    private static List<String> folders(Path directory) throws IOException {
        try (Stream<Path> children = Files.list(directory)) {
            return children.filter(Files::isDirectory).map(path -> path.getFileName().toString()).sorted().toList();
        }
    }

    private static Set<String> sheets(Path pack) throws IOException {
        try (Stream<Path> files = Files.list(pack.resolve(SHEETS))) {
            Set<String> names = new TreeSet<>();
            files.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".png")).forEach(names::add);
            return names;
        }
    }

    private static Map<String, String> snapshot(Path root) throws Exception {
        Map<String, String> files = new TreeMap<>();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : walk.toList())
                files.put(root.relativize(path).toString().replace('\\', '/'), Files.isDirectory(path) ? "dir"
                        : HexFormat.of().formatHex(digest.digest(Files.readAllBytes(path))));
        }
        return files;
    }

    private static Map<String, String> snapshotWithTimes(Path root) throws Exception {
        Map<String, String> files = snapshot(root);
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : walk.toList()) {
                String key = root.relativize(path).toString().replace('\\', '/');
                files.put(key, files.get(key) + " @" + Files.getLastModifiedTime(path).toMillis());
            }
        }
        return files;
    }

    /** Sets every time a day back, so a rewrite within the same second still shows. */
    private static void ageEverything(Path root) throws IOException {
        FileTime old = FileTime.fromMillis(System.currentTimeMillis() - 86_400_000L);
        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> paths = walk.toList();
            for (int i = paths.size() - 1; i >= 0; i--) Files.setLastModifiedTime(paths.get(i), old);
        }
    }

    private static Set<Integer> points(String text) {
        Set<Integer> points = new TreeSet<>();
        text.codePoints().forEach(points::add);
        return points;
    }
}
