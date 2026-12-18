package com.magmaguy.elitemobs.config;

import com.magmaguy.elitemobs.presentation.actionbar.ClassNameFontExport;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Writes EliteMobs' resource pack into {@code plugins/EliteMobs/resource_pack/em_rsp_defaults}, where
 * ResourcePackManager picks it up.
 *
 * <p>ResourcePackManager merges every folder inside {@code resource_pack}, so nothing half-built may ever sit
 * there. A new pack, the jar's files and the class-name font together, is built in a folder beside {@code
 * resource_pack} and renamed into place; the pack it replaces is moved beside {@code resource_pack} as well
 * while that happens. A pack in use is never changed file by file.
 *
 * <p>The pack is rebuilt only when the jar's pack changed, the pack is missing, or its font was cut for other
 * characters. Otherwise nothing is written, because ResourcePackManager rebuilds the server pack whenever a file
 * changes.
 */
public final class ResourcePackExport {
    static final String PACK = "em_rsp_defaults";
    static final String CHECKSUM_FILE = ".rsp_checksum";
    static final String FONT_KEY_FILE = ".class_name_font";
    /** Beside {@code resource_pack}, so ResourcePackManager never reads what is in it. */
    static final String WORK = ".resource_pack_export";
    static final String STAGING = "staging";
    static final String PREVIOUS = "previous";
    /** Where 10.9.27 and earlier staged and set aside the pack: inside the folder ResourcePackManager merges. */
    static final String OLD_STAGING = PACK + ".tmp";
    static final String OLD_PREVIOUS = PACK + ".backup";

    /** Copies the jar's pack, without the files {@link ClassNameFontExport#owns} names, into an empty folder. */
    public interface PackCopy {
        void copyInto(Path folder) throws IOException;
    }

    /** The steps of an export, so a test can make each one fail. */
    enum Step {
        RECOVER, TAKE_OUT, DELETE_IN_PLACE, CLEAR_WORK, STAGE, COPY, CUT_FONT, CLEAR_CUT_FONT, FULL_FONT, FORGET_MARKERS,
        SET_ASIDE, MOVE_IN, PUT_BACK, DROP_PREVIOUS, WRITE_CHECKSUM, WRITE_FONT_KEY, CLEAN_UP
    }

    interface Faults {
        Faults NONE = step -> {
        };

        void before(Step step) throws IOException;
    }

    /** What happened, for the log. */
    public enum Outcome {UNCHANGED, EXPORTED, EXPORTED_WITH_FULL_FONT}

    private final Path exports;
    private final Path work;
    private final String jarChecksum;
    private final PackCopy jarPack;
    private final ClassNameFontExport.Source shipped;
    private final Faults faults;
    private Set<Integer> codePoints;
    private String fontKey;
    private Throwable cutFailure;
    private Throwable droppedPreviousFailure;
    private final List<Path> leftInside = new ArrayList<>();

    /**
     * @param exports    the {@code resource_pack} folder
     * @param codePoints every character a class name shows on this server, or null when they cannot be listed
     */
    public ResourcePackExport(Path exports, String jarChecksum, Set<Integer> codePoints, PackCopy jarPack,
                              ClassNameFontExport.Source shipped) {
        this(exports, jarChecksum, codePoints, jarPack, shipped, Faults.NONE);
    }

    ResourcePackExport(Path exports, String jarChecksum, Set<Integer> codePoints, PackCopy jarPack,
                       ClassNameFontExport.Source shipped, Faults faults) {
        this.exports = exports.toAbsolutePath();
        this.work = this.exports.resolveSibling(WORK);
        this.jarChecksum = jarChecksum;
        this.codePoints = codePoints;
        this.jarPack = jarPack;
        this.shipped = shipped;
        this.faults = faults;
        this.fontKey = codePoints == null ? null : ClassNameFontExport.key(jarChecksum, codePoints);
    }

    /** Why the font was not cut, when the whole font went into the pack instead. */
    public Throwable cutFailure() {
        return cutFailure;
    }

    /** Why the old pack, already replaced, could not be removed; the next start removes it. */
    public Throwable droppedPreviousFailure() {
        return droppedPreviousFailure;
    }

    /**
     * Leftovers of 10.9.27 and earlier that are still inside {@code resource_pack}, because something held their
     * files open. ResourcePackManager merges what is in them; every start tries to remove them again.
     */
    public List<Path> leftInside() {
        return List.copyOf(leftInside);
    }

    public Outcome run() throws IOException {
        Path live = exports.resolve(PACK);
        recover(live);
        if (upToDate(live)) return Outcome.UNCHANGED;

        Path staging = work.resolve(STAGING);
        boolean cut;
        try {
            faults.before(Step.STAGE);
            Files.createDirectories(staging);
            faults.before(Step.COPY);
            jarPack.copyInto(staging);
            cut = writeFont(staging);
        } catch (IOException | RuntimeException | Error failure) {
            removeQuietly(staging, failure);
            throw failure;
        }

        swapIn(staging, live);
        writeMarker(Step.WRITE_CHECKSUM, exports.resolve(CHECKSUM_FILE), jarChecksum);
        if (cut) writeMarker(Step.WRITE_FONT_KEY, exports.resolve(FONT_KEY_FILE), fontKey);
        return cut ? Outcome.EXPORTED : Outcome.EXPORTED_WITH_FULL_FONT;
    }

    /**
     * Puts back a pack that a stopped run had moved aside, and removes everything else a stopped run left,
     * here and where 10.9.27 and earlier left it inside {@code resource_pack}.
     */
    private void recover(Path live) throws IOException {
        Path oldPrevious = exports.resolve(OLD_PREVIOUS);
        Path oldStaging = exports.resolve(OLD_STAGING);
        boolean workThere = Files.exists(work, LinkOption.NOFOLLOW_LINKS);
        if (!workThere && !Files.exists(oldPrevious, LinkOption.NOFOLLOW_LINKS)
                && !Files.exists(oldStaging, LinkOption.NOFOLLOW_LINKS)) return;

        faults.before(Step.RECOVER);
        // A work folder that is a link, or a Windows junction, leads somewhere else. Only the link is removed, before
        // anything inside is looked at: nothing is read, moved or deleted through it.
        if (workThere && !isRealDirectory(work)) {
            deleteTree(work);
            workThere = false;
        }
        // A stop between moving the pack aside and moving its replacement in leaves only that copy: beside
        // resource_pack, or inside it when 10.9.27 or earlier made it. The pack is built again below, since the
        // markers were removed before that move, or name the earlier version's jar.
        Path previous = work.resolve(PREVIOUS);
        if (workThere && !Files.exists(live, LinkOption.NOFOLLOW_LINKS) && isRealDirectory(previous))
            Files.move(previous, live);
        if (!Files.exists(live, LinkOption.NOFOLLOW_LINKS) && isRealDirectory(oldPrevious))
            Files.move(oldPrevious, live);

        takeOut(oldStaging);
        takeOut(oldPrevious);
        faults.before(Step.CLEAR_WORK);
        deleteTree(work);
    }

    /**
     * Takes a leftover of 10.9.27 or earlier out of {@code resource_pack}, where ResourcePackManager merges every
     * folder. It leaves in one rename, which moves the whole folder or none of it, and is deleted beside
     * {@code resource_pack} with the rest of the work folder, so a delete that stops half way never leaves part of
     * it in the merge. Windows refuses the rename while something, such as a virus scanner, holds one of its files
     * open; then every file that can be deleted is, which leaves the merge with the held files only, and the folder
     * is reported and tried again at the next start.
     */
    private void takeOut(Path leftover) throws IOException {
        if (!Files.exists(leftover, LinkOption.NOFOLLOW_LINKS)) return;
        if (!isRealDirectory(leftover)) {
            // A file or a link of that name: the link itself goes, never what it points at.
            deleteTree(leftover);
            return;
        }
        try {
            faults.before(Step.TAKE_OUT);
            Files.createDirectories(work);
            Files.move(leftover, work.resolve(leftover.getFileName().toString()));
            return;
        } catch (IOException | RuntimeException held) {
            // Deleted in place below, as far as that goes.
        }
        try {
            faults.before(Step.DELETE_IN_PLACE);
            deleteWhatCanBeDeleted(leftover);
        } catch (IOException | RuntimeException held) {
            // Reported below.
        }
        if (Files.exists(leftover, LinkOption.NOFOLLOW_LINKS)) leftInside.add(leftover);
    }

    private boolean upToDate(Path live) throws IOException {
        if (!isRealDirectory(live)) return false;
        if (!jarChecksum.equals(readMarker(exports.resolve(CHECKSUM_FILE)))) return false;
        if (fontKey == null || !fontKey.equals(readMarker(exports.resolve(FONT_KEY_FILE)))) return false;
        return ClassNameFontExport.present(live);
    }

    /**
     * Writes the font cut to this server's characters into the new pack, or the whole font when that fails.
     *
     * @return whether the cut font was written; when it was not, no font key is kept, so the next start tries again
     */
    private boolean writeFont(Path staging) throws IOException {
        try {
            if (codePoints == null) throw new IOException("the class names' characters could not be listed");
            faults.before(Step.CUT_FONT);
            ClassNameFontExport.writeCut(staging, codePoints, shipped);
            return true;
        } catch (IOException | RuntimeException | LinkageError failure) {
            cutFailure = failure;
        }
        try {
            faults.before(Step.CLEAR_CUT_FONT);
            ClassNameFontExport.remove(staging);
            faults.before(Step.FULL_FONT);
            ClassNameFontExport.writeFull(staging, shipped);
        } catch (IOException | RuntimeException failure) {
            IOException stopped = new IOException("Could not write the class name font, cut or whole", failure);
            stopped.addSuppressed(cutFailure);
            throw stopped;
        }
        return false;
    }

    /**
     * Replaces the live pack with the staged one by renaming. The markers go first, so a stop at any point after
     * this makes the next start build the pack again. When the new pack cannot be moved in, the old one is moved
     * back; when even that fails, it stays complete beside {@code resource_pack} and the next start puts it back.
     */
    private void swapIn(Path staging, Path live) throws IOException {
        Path previous = work.resolve(PREVIOUS);
        try {
            faults.before(Step.FORGET_MARKERS);
            Files.deleteIfExists(exports.resolve(FONT_KEY_FILE));
            Files.deleteIfExists(exports.resolve(CHECKSUM_FILE));
            faults.before(Step.SET_ASIDE);
        } catch (IOException | RuntimeException | Error failure) {
            removeQuietly(staging, failure);
            throw failure;
        }

        boolean setAside = false;
        try {
            if (Files.exists(live, LinkOption.NOFOLLOW_LINKS)) {
                Files.move(live, previous);
                setAside = true;
            }
            faults.before(Step.MOVE_IN);
            Files.move(staging, live);
        } catch (IOException | RuntimeException | Error failure) {
            if (setAside) {
                try {
                    faults.before(Step.PUT_BACK);
                    Files.move(previous, live);
                } catch (IOException | RuntimeException | Error putBack) {
                    failure.addSuppressed(putBack);
                }
            }
            removeQuietly(staging, failure);
            throw failure;
        }

        try {
            faults.before(Step.DROP_PREVIOUS);
            deleteTree(work);
        } catch (IOException | RuntimeException failure) {
            // The new pack is in place; the old one sits outside resource_pack until the next start removes it.
            droppedPreviousFailure = failure;
        }
    }

    private void writeMarker(Step step, Path file, String content) throws IOException {
        faults.before(step);
        Path staged = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(staged, content);
        try {
            Files.move(staged, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(staged, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String readMarker(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.readString(file).trim() : null;
        } catch (IOException unreadable) {
            return null;
        }
    }

    /** Removes what a failed step left beside resource_pack. If that fails too, the next start removes it. */
    private void removeQuietly(Path path, Throwable failure) {
        try {
            faults.before(Step.CLEAN_UP);
            deleteTree(path);
            if (isEmptyDirectory(work)) Files.delete(work);
        } catch (IOException | RuntimeException cleanup) {
            failure.addSuppressed(cleanup);
        }
    }

    private static boolean isEmptyDirectory(Path path) throws IOException {
        if (!isRealDirectory(path)) return false;
        try (var children = Files.list(path)) {
            return children.findAny().isEmpty();
        }
    }

    private static boolean isRealDirectory(Path path) {
        try {
            BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            return attributes.isDirectory() && !attributes.isSymbolicLink() && !attributes.isOther();
        } catch (IOException missing) {
            return false;
        }
    }

    /**
     * {@link #deleteTree} that goes on past what cannot be deleted: every file and folder that can go does, and what
     * is held open stays, with the folders above it. Links are removed themselves and never followed.
     */
    private static void deleteWhatCanBeDeleted(Path folder) throws IOException {
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
                if (!directory.equals(folder) && (attributes.isSymbolicLink() || attributes.isOther())) {
                    deleteIfPossible(directory);
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                deleteIfPossible(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException failure) {
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException failure) {
                deleteIfPossible(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void deleteIfPossible(Path path) {
        try {
            Files.delete(path);
        } catch (IOException | RuntimeException held) {
            // Held open, or a folder that still holds such a file.
        }
    }

    /**
     * Deletes a file or a folder and everything in it. A link, or a Windows junction, is removed itself and never
     * followed, so nothing outside the folder is touched.
     */
    static void deleteTree(Path path) throws IOException {
        BasicFileAttributes attributes;
        try {
            attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        } catch (java.nio.file.NoSuchFileException missing) {
            return;
        }
        if (!attributes.isDirectory() || attributes.isSymbolicLink() || attributes.isOther()) {
            Files.delete(path);
            return;
        }
        Files.walkFileTree(path, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                if (!directory.equals(path) && (attributes.isSymbolicLink() || attributes.isOther())) {
                    Files.delete(directory);
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException failure) throws IOException {
                if (failure != null) throw failure;
                Files.delete(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
