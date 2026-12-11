package com.magmaguy.elitemobs.config;

import com.magmaguy.elitemobs.config.contentpackages.premade.ChristmasEventsFreePack;
import com.magmaguy.elitemobs.config.contentpackages.premade.ChristmasEventsPremiumPack;
import com.magmaguy.magmacore.config.OutdatedConfigurationArchive;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Christmas Events Free and Premium (FrostCone, 2026-12) replace the legacy itch.io "Christmas Events" pack
 * ({@code em_events_xmas_v3}/{@code v4}), which admins unzipped into the EliteMobs folder as loose configs. Nothing
 * removed those, so a server with both ran two Grinches, two Mrs. Claus and so on. Once either new pack is installed,
 * this moves every legacy file to MagmaCore's outdated files folder, where retirement rules put files, with the same
 * batch layout and contents unchanged. It runs after the content importer and before custom events, items, bosses and
 * spawns load, so the old events never start in the run that archives them.
 * <p>
 * Selected, under {@code custombosses}, {@code customevents}, {@code customitems} and {@code customspawns}:
 * every file in their {@code events_xmas} folder, which only the legacy pack used, and any file elsewhere in them with
 * a legacy v3 filename, in case an admin moved it. A file named {@code em_christmas_events_revamped*} is never
 * selected. Links (symlinks or junctions) are never followed, as in MagmaCore's archive.
 */
public final class LegacyChristmasEventsArchive {
    static final List<String> CONTENT_FOLDERS = List.of("custombosses", "customevents", "customitems", "customspawns");
    static final String LEGACY_FOLDER = "events_xmas";
    static final String NEW_PACK_PREFIX = "em_christmas_events_revamped";
    /**
     * Every filename in em_events_xmas_v3, matched outside {@code events_xmas} too. {@code xmas_lost_present.yml} is
     * left out here: it was also an EliteMobs built-in item at the customitems root, which is not this pack's file.
     * Inside {@code events_xmas} it is archived with the rest.
     */
    static final Set<String> LEGACY_FILENAMES = Set.of(
            // custombosses
            "xmas_frostys_henchman.yml", "xmas_frosty_the_snowman.yml",
            "xmas_ghosts_of_christmas_phase_1.yml", "xmas_ghosts_of_christmas_phase_2.yml",
            "xmas_ghosts_of_christmas_phase_3.yml", "xmas_ghosts_of_christmas_phase_4.yml",
            "xmas_grinch.yml", "xmas_grinch_vex_summon.yml",
            "xmas_jolly_old_saint_nick_phase_1.yml", "xmas_jolly_old_saint_nick_phase_2.yml",
            "xmas_jolly_old_saint_nick_phase_3.yml", "xmas_mrs_claus.yml",
            "xmas_reindeer_blitzen.yml", "xmas_reindeer_comet.yml", "xmas_reindeer_cupid.yml",
            "xmas_reindeer_dasher.yml", "xmas_reindeer_donner.yml", "xmas_reindeer_prancer.yml",
            "xmas_reindeer_vixen.yml", "xmas_retired_santa.yml", "xmas_rudolf_the_red_nosed_reindeer.yml",
            "xmas_saint_nicks_elf.yml", "xmas_santas_little_helper.yml", "xmas_santas_reindeer.yml",
            "xmas_sentient_present_1.yml", "xmas_sentient_present_2.yml", "xmas_sentient_present_3.yml",
            "xmas_workshop_elf_shift_runner.yml", "xmas_workshop_elf_summon.yml",
            // customevents (names shared with bosses are listed above)
            "xmas_ghosts_of_christmas.yml", "xmas_jolly_old_saint_nick.yml", "xmas_the_blizzard.yml",
            // customitems
            "xmas_amazing_treat.yml", "xmas_and_gold.yml", "xmas_and_goooooold.yml", "xmas_coalbringer.yml",
            "xmas_cornelius_pick.yml", "xmas_frostcaster.yml", "xmas_incredible_treat.yml",
            "xmas_naughty_lister.yml", "xmas_peppermint.yml", "xmas_siiiiilver.yml", "xmas_silver.yml",
            "xmas_substitute_elf_practice.yml", "xmas_treat.yml", "xmas_treat_v2.yml",
            // customspawns
            "xmas_anywhere_spawn.yml", "xmas_cold_biomes_spawn.yml", "xmas_full_moon_cold_biomes_spawn.yml",
            "xmas_nighttime_cold_biomes_spawn.yml", "xmas_nighttime_non-tropical_biome_spawn.yml",
            "xmas_underground_spawn.yml");

    private LegacyChristmasEventsArchive() { }

    /** The custom event files that mark Christmas Events Free or Premium as installed. */
    static Set<String> newPackEventFilenames() {
        Set<String> names = new LinkedHashSet<>();
        names.addAll(new ChristmasEventsFreePack().getCustomEventFilenames());
        names.addAll(new ChristmasEventsPremiumPack().getCustomEventFilenames());
        return Set.copyOf(names);
    }

    /**
     * Archives the legacy pack if a new one is installed and logs one line when files moved. A failure is logged and
     * leaves the remaining files in place: the old events then keep running, as before, instead of stopping EliteMobs.
     */
    public static void archive(JavaPlugin plugin) {
        Path data = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
        Path storage = data.getParent().resolve("MagmaCore").resolve(OutdatedConfigurationArchive.DIRECTORY);
        try {
            List<Path> archived = archive(data, storage, newPackEventFilenames(), Logger::warn);
            if (archived.isEmpty()) return;
            Path owner = storage.resolve(data.getFileName());
            Path batch = owner.resolve(owner.relativize(archived.get(0)).getName(0));
            Logger.warn("Archived " + archived.size() + " legacy Christmas Events file(s) to " + batch
                    + " with their contents unchanged. Christmas Events Free/Premium replace that old pack,"
                    + " so its bosses, events, items and spawns no longer run alongside them.");
        } catch (IOException | RuntimeException failure) {
            Logger.warn("Could not archive the legacy Christmas Events files: " + failure.getMessage()
                    + ". Files not yet moved stay in place and still load.");
        }
    }

    /**
     * Filesystem seam used by the tests.
     *
     * @return the archived files at their new location; empty when no new pack is installed or nothing matched
     */
    static List<Path> archive(Path dataDirectory, Path archiveDirectory, Set<String> newPackEventFiles,
                              Consumer<String> warn) throws IOException {
        Path data = dataDirectory.toAbsolutePath().normalize();
        Path storage = archiveDirectory.toAbsolutePath().normalize();
        if (storage.startsWith(data)) throw new IOException("Archive storage must be outside the content root");
        if (!Files.isDirectory(data, LinkOption.NOFOLLOW_LINKS)) return List.of();
        if (linkedPath(data) != null) return List.of(); // MagmaCore's archive already warned about a linked root.
        if (!newPackInstalled(data, newPackEventFiles, warn)) return List.of();
        List<Path> legacy = legacyFiles(data, warn);
        if (legacy.isEmpty()) return List.of();
        Path linkedStorage = linkedPath(storage);
        if (linkedStorage != null) {
            warn.accept("Did not archive " + legacy.size() + " legacy Christmas Events file(s) because the archive folder "
                    + linkedStorage + " is a link (symlink or junction). They were left in place.");
            return List.of();
        }
        Path batch = storage.resolve(data.getFileName())
                .resolve(Instant.now().toString().replace(':', '-') + "-" + UUID.randomUUID());
        Files.createDirectories(batch);
        List<Path> archived = new ArrayList<>();
        for (Path source : legacy) {
            Path destination = batch.resolve(data.relativize(source));
            Files.createDirectories(destination.getParent());
            // No REPLACE_EXISTING: an archived file is never overwritten.
            Files.move(source, destination);
            archived.add(destination);
        }
        removeEmptyLegacyFolders(data);
        return List.copyOf(archived);
    }

    /** True when an enabled custom event file of either new pack is anywhere under customevents. */
    static boolean newPackInstalled(Path data, Set<String> newPackEventFiles, Consumer<String> warn) throws IOException {
        Path events = data.resolve("customevents");
        if (!Files.isDirectory(events, LinkOption.NOFOLLOW_LINKS)) return false;
        for (Path file : regularFiles(events, warn)) {
            if (!newPackEventFiles.contains(file.getFileName().toString().toLowerCase(Locale.ROOT))) continue;
            YamlConfiguration configuration = new YamlConfiguration();
            try {
                configuration.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
            } catch (IOException | InvalidConfigurationException | RuntimeException unreadable) {
                continue; // The event loader reports it; an unreadable event does not run.
            }
            // Events default to enabled, as CustomEventsConfigFields reads them.
            if (configuration.getBoolean("isEnabled", true)) return true;
        }
        return false;
    }

    /** Legacy files under the four content folders, sorted. */
    static List<Path> legacyFiles(Path data, Consumer<String> warn) throws IOException {
        List<Path> selected = new ArrayList<>();
        for (String folderName : CONTENT_FOLDERS) {
            Path folder = data.resolve(folderName);
            if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) continue;
            for (Path file : regularFiles(folder, warn)) {
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (name.startsWith(NEW_PACK_PREFIX)) continue;
                Path relative = folder.relativize(file);
                boolean inLegacyFolder = relative.getNameCount() > 1
                        && relative.getName(0).toString().equalsIgnoreCase(LEGACY_FOLDER);
                if (inLegacyFolder || LEGACY_FILENAMES.contains(name)) selected.add(file);
            }
        }
        selected.sort(null);
        return selected;
    }

    /** Deletes the legacy folders and their subfolders once empty; anything else left in them keeps them. */
    private static void removeEmptyLegacyFolders(Path data) throws IOException {
        for (String folderName : CONTENT_FOLDERS) {
            Path legacy = data.resolve(folderName).resolve(LEGACY_FOLDER);
            if (!Files.isDirectory(legacy, LinkOption.NOFOLLOW_LINKS) || linkedPath(legacy) != null) continue;
            List<Path> directories = new ArrayList<>();
            Files.walkFileTree(legacy, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes)
                        throws IOException {
                    if (linkedPath(directory) != null) return FileVisitResult.SKIP_SUBTREE;
                    directories.add(directory);
                    return FileVisitResult.CONTINUE;
                }
            });
            directories.sort(Comparator.comparingInt(Path::getNameCount).reversed());
            for (Path directory : directories) {
                try {
                    Files.deleteIfExists(directory);
                } catch (DirectoryNotEmptyException kept) {
                    // An admin's own file stays, and so does its folder.
                }
            }
        }
    }

    /** Every regular file under a folder. A symlink is never followed and a junction is not entered. */
    private static List<Path> regularFiles(Path folder, Consumer<String> warn) throws IOException {
        List<Path> files = new ArrayList<>();
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes)
                    throws IOException {
                if (linkedPath(directory) == null) return FileVisitResult.CONTINUE;
                warn.accept("Skipped " + directory + " while checking for legacy Christmas Events files: it is a link"
                        + " (symlink or junction), so nothing in it is archived.");
                return FileVisitResult.SKIP_SUBTREE;
            }

            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) files.add(file);
                return FileVisitResult.CONTINUE;
            }
        });
        return files;
    }

    /** The path or its nearest ancestor that is a symlink or resolves elsewhere (a junction); null if none. */
    private static Path linkedPath(Path path) throws IOException {
        for (Path parent = path.toAbsolutePath().normalize(); parent != null; parent = parent.getParent()) {
            if (Files.isSymbolicLink(parent)) return parent;
            if (Files.exists(parent, LinkOption.NOFOLLOW_LINKS) && !parent.toRealPath().equals(parent)) return parent;
        }
        return null;
    }
}
