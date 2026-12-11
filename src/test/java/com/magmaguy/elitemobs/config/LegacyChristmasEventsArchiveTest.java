package com.magmaguy.elitemobs.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Legacy itch.io Christmas Events files (em_events_xmas_v3 layout) on a server that installs Christmas Events Free or
 * Premium. Fixtures use the real legacy paths and the new packs' real event filenames.
 */
class LegacyChristmasEventsArchiveTest {
    private static final String FREE_EVENT = "customevents/em_christmas_events_revamped/em_christmas_events_revamped_grinch.yml";
    private static final String PREMIUM_EVENT =
            "customevents/em_christmas_events_revamped_premium/em_christmas_events_revamped_premium_mrs_claus.yml";
    private static final List<String> LEGACY = List.of(
            "custombosses/events_xmas/xmas_grinch.yml",
            "custombosses/events_xmas/xmas_mrs_claus.yml",
            "customevents/events_xmas/xmas_grinch.yml",
            "customevents/events_xmas/xmas_mrs_claus.yml",
            "customitems/events_xmas/xmas_coalbringer.yml",
            "customitems/events_xmas/xmas_lost_present.yml",
            "customspawns/events_xmas/xmas_cold_biomes_spawn.yml",
            // A v4 addition with a name v3 never had: the whole events_xmas folder belongs to the legacy pack.
            "customevents/events_xmas/xmas_v4_extra_event.yml",
            // An admin moved a legacy file out of events_xmas.
            "custombosses/my_christmas/xmas_frosty_the_snowman.yml");
    private static final List<String> KEPT = List.of(
            "custombosses/em_christmas_events_revamped/em_christmas_events_revamped_grinch.yml",
            "customitems/em_christmas_events_revamped/em_christmas_events_revamped_coal.yml",
            // The new prefix is never archived, even inside events_xmas.
            "customitems/events_xmas/em_christmas_events_revamped_coal.yml",
            // EliteMobs' own old built-in item at the root, not the legacy pack's file.
            "customitems/xmas_lost_present.yml",
            "custombosses/my_boss.yml",
            // Outside the four content folders.
            "npcs/events_xmas/xmas_grinch.yml");

    @TempDir Path root;
    private Path data;
    private Path storage;
    private final List<String> warnings = new ArrayList<>();

    @BeforeEach void layout() {
        data = root.resolve("plugins").resolve("EliteMobs");
        storage = root.resolve("plugins").resolve("MagmaCore").resolve("outdated files");
    }

    private List<Path> run() throws IOException {
        return LegacyChristmasEventsArchive.archive(data, storage,
                LegacyChristmasEventsArchive.newPackEventFilenames(), warnings::add);
    }

    private void write(String relative, String contents) throws IOException {
        Path path = data.resolve(relative);
        Files.createDirectories(path.getParent());
        Files.writeString(path, contents);
    }

    private static String contentsOf(String relative) {
        return "# legacy " + relative + "\r\nisEnabled: true\r\n";
    }

    private void writeLegacyAndKept() throws IOException {
        for (String relative : LEGACY) write(relative, contentsOf(relative));
        for (String relative : KEPT) write(relative, contentsOf(relative));
    }

    private List<Path> batches() throws IOException {
        Path owner = storage.resolve("EliteMobs");
        if (!Files.exists(owner)) return List.of();
        try (Stream<Path> children = Files.list(owner)) { return children.toList(); }
    }

    @Test void freePackInstalledArchivesEveryLegacyFileUnchangedIntoMagmaCoreOutdatedFiles() throws IOException {
        write(FREE_EVENT, "isEnabled: true\n");
        writeLegacyAndKept();

        List<Path> archived = run();

        assertEquals(LEGACY.size(), archived.size());
        List<Path> batches = batches();
        assertEquals(1, batches.size());
        assertTrue(batches.get(0).getFileName().toString().matches("\\d{4}-\\d{2}-\\d{2}T[0-9.\\-]+Z-[0-9a-f-]{36}"),
                batches.get(0).toString());
        for (String relative : LEGACY) {
            assertFalse(Files.exists(data.resolve(relative)), relative);
            Path moved = batches.get(0).resolve(relative);
            assertEquals(contentsOf(relative), Files.readString(moved), relative);
            assertTrue(archived.contains(moved), relative);
        }
        for (String relative : KEPT) assertEquals(contentsOf(relative), Files.readString(data.resolve(relative)), relative);
        assertTrue(Files.exists(data.resolve(FREE_EVENT)));
        // Emptied legacy folders go; one still holding a kept file stays.
        assertFalse(Files.exists(data.resolve("custombosses/events_xmas")));
        assertFalse(Files.exists(data.resolve("customspawns/events_xmas")));
        assertFalse(Files.exists(data.resolve("customevents/events_xmas")));
        assertTrue(Files.isDirectory(data.resolve("customitems/events_xmas")));
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test void premiumPackAloneAlsoCounts() throws IOException {
        write(PREMIUM_EVENT, "isEnabled: true\n");
        writeLegacyAndKept();

        assertEquals(LEGACY.size(), run().size());
    }

    @Test void eventWithoutIsEnabledCountsAsEnabledLikeTheEventLoader() throws IOException {
        write(FREE_EVENT, "eventType: TIMED\n");
        writeLegacyAndKept();

        assertEquals(LEGACY.size(), run().size());
    }

    @Test void withoutEitherNewPackNothingIsTouched() throws IOException {
        writeLegacyAndKept();
        // Not a new pack event: a different file with the new prefix, and the right name outside customevents.
        write("customevents/em_christmas_events_revamped/em_christmas_events_revamped_other.yml", "isEnabled: true\n");
        write("custombosses/em_christmas_events_revamped_grinch.yml", "isEnabled: true\n");

        assertTrue(run().isEmpty());

        for (String relative : LEGACY) assertTrue(Files.exists(data.resolve(relative)), relative);
        assertFalse(Files.exists(storage), "no archive folder is created");
    }

    @Test void disabledNewPackDoesNotCountAsInstalled() throws IOException {
        write(FREE_EVENT, "isEnabled: false\n");
        write(PREMIUM_EVENT, "isEnabled: false\n");
        writeLegacyAndKept();

        assertTrue(run().isEmpty());
        for (String relative : LEGACY) assertTrue(Files.exists(data.resolve(relative)), relative);
    }

    @Test void secondRunIsANoOp() throws IOException {
        write(FREE_EVENT, "isEnabled: true\n");
        writeLegacyAndKept();
        assertEquals(LEGACY.size(), run().size());

        assertTrue(run().isEmpty());

        assertEquals(1, batches().size());
        for (String relative : KEPT) assertTrue(Files.exists(data.resolve(relative)), relative);
    }

    @Test void newPackWithoutLegacyFilesCreatesNothing() throws IOException {
        write(FREE_EVENT, "isEnabled: true\n");
        for (String relative : KEPT) write(relative, contentsOf(relative));

        assertTrue(run().isEmpty());
        assertFalse(Files.exists(storage));
    }

    @Test void markerFilesAreTheNewPacksRealEventFilenames() {
        Set<String> names = LegacyChristmasEventsArchive.newPackEventFilenames();
        assertEquals(10, names.size());
        assertTrue(names.contains("em_christmas_events_revamped_grinch.yml"));
        assertTrue(names.contains("em_christmas_events_revamped_premium_mrs_claus.yml"));
        assertTrue(names.stream().allMatch(name -> name.startsWith(LegacyChristmasEventsArchive.NEW_PACK_PREFIX)));
        assertTrue(LegacyChristmasEventsArchive.LEGACY_FILENAMES.stream()
                .noneMatch(name -> name.startsWith(LegacyChristmasEventsArchive.NEW_PACK_PREFIX)));
    }
}
