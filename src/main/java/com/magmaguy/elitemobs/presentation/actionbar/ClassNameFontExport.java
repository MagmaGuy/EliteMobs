package com.magmaguy.elitemobs.presentation.actionbar;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Writes the class-name font into the exported resource pack: the font cut down to the characters this server's
 * class names use, instead of the 447 sheets and megabyte of definition the jar carries. The jar's copy stays the
 * source; the pack only ever holds what was built from it.
 */
public final class ClassNameFontExport {
    private static final String FONT = "assets/elitemobs/font/combat_hud_class_name.json";
    private static final String SHEETS = "assets/elitemobs/textures/font/combat_hud_unicode/";
    /** Part of the key, so a change to how the font is cut rewrites it on every server. */
    private static final String GENERATION = "1";

    private ClassNameFontExport() {
    }

    /** Reads a file of the pack as the jar ships it, by its path inside the pack. */
    public interface Source {
        InputStream open(String packPath) throws IOException;
    }

    /** Whether this export writes the file, so the plain copy of the jar's pack must leave it out. */
    public static boolean owns(String packPath) {
        String path = packPath.replace('\\', '/');
        return path.equals(FONT) || path.startsWith(SHEETS) && path.endsWith(".png");
    }

    /** Every character a class name can show on this server, in its language. */
    public static Set<Integer> classNameCodePoints() {
        Set<Integer> points = new TreeSet<>();
        for (ClassFormDefinition form : BuiltInClassContent.catalog().forms())
            CombatHudFeedback.plainClassName(ClassText.formName(form)).codePoints().forEach(points::add);
        return points;
    }

    /**
     * Writes the cut font unless the pack already holds it for these characters and this jar.
     *
     * @param keyFile     remembers what the pack's font was built from; kept outside the pack
     * @param jarChecksum identifies the shipped font the cut is made from
     * @return whether files were written
     */
    public static boolean write(Path pack, Path keyFile, String jarChecksum, Set<Integer> codePoints, Source shipped)
            throws IOException {
        String key = key(jarChecksum, codePoints);
        Path font = pack.resolve(FONT);
        if (Files.isRegularFile(font) && Files.isRegularFile(keyFile) && key.equals(Files.readString(keyFile).trim()))
            return false;

        JsonObject fullFont;
        try (InputStream in = shipped.open(FONT)) {
            fullFont = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        ClassNameFontSubset.Result cut = ClassNameFontSubset.build(fullFont, name -> {
            try (InputStream in = shipped.open(SHEETS + name)) {
                BufferedImage image = ImageIO.read(in);
                if (image == null) throw new IOException("Unreadable font sheet " + name);
                return image;
            }
        }, codePoints);

        install(pack, keyFile, directory -> {
            for (Map.Entry<String, byte[]> sheet : cut.sheets().entrySet())
                Files.write(directory.resolve(sheet.getKey()), sheet.getValue());
        }, cut.fontJson().getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8));
        return true;
    }

    /** Writes the font as the jar ships it, every sheet included. The way out when cutting it fails. */
    public static void writeFull(Path pack, Path keyFile, Source shipped) throws IOException {
        byte[] definition;
        try (InputStream in = shipped.open(FONT)) {
            definition = in.readAllBytes();
        }
        JsonObject fullFont = JsonParser.parseString(new String(definition, StandardCharsets.UTF_8)).getAsJsonObject();
        // No key is written: the next start tries the cut font again.
        install(pack, keyFile, directory -> {
            for (JsonElement element : fullFont.getAsJsonArray("providers")) {
                JsonObject provider = element.getAsJsonObject();
                if (!provider.has("file") || !provider.get("file").getAsString().startsWith(ClassNameFontSubset.UNICODE_SHEETS))
                    continue;
                String name = provider.get("file").getAsString().substring(ClassNameFontSubset.UNICODE_SHEETS.length());
                try (InputStream in = shipped.open(SHEETS + name)) {
                    Files.copy(in, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }, definition, null);
    }

    /** Writes one complete set of sheets into the folder it is given. */
    private interface SheetWriter {
        void writeInto(Path directory) throws IOException;
    }

    /**
     * Puts a complete font in place of the one the pack holds. Every new sheet is first written to a folder
     * beside the live one, so a full disk or a sheet that cannot be read leaves the pack's font as it was. Only
     * then are the old sheets removed and the new ones moved in.
     *
     * @param key what to leave in {@code keyFile}, or null to leave none
     */
    private static void install(Path pack, Path keyFile, SheetWriter sheets, byte[] definition, byte[] key) throws IOException {
        Path live = pack.resolve(SHEETS);
        Path staged = live.resolveSibling(live.getFileName() + ".tmp");
        deleteTree(staged);
        Files.createDirectories(staged);
        try {
            sheets.writeInto(staged);
            // From here the pack is between two fonts. The key goes first and comes back last: a stop in between
            // leaves no key, so the next start writes again.
            Files.deleteIfExists(keyFile);
            deleteSheets(pack);
            Files.createDirectories(live);
            List<Path> written;
            try (Stream<Path> files = Files.list(staged)) {
                written = files.toList();
            }
            for (Path sheet : written)
                Files.move(sheet, live.resolve(sheet.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
            replace(pack.resolve(FONT), definition);
            if (key != null) replace(keyFile, key);
        } finally {
            deleteTree(staged);
        }
    }

    private static void deleteTree(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            Files.deleteIfExists(directory);
            return;
        }
        List<Path> files;
        try (Stream<Path> listed = Files.list(directory)) {
            files = listed.toList();
        }
        for (Path file : files) Files.delete(file);
        Files.delete(directory);
    }

    private static void deleteSheets(Path pack) throws IOException {
        Path directory = pack.resolve(SHEETS);
        if (!Files.isDirectory(directory)) return;
        List<Path> sheets;
        try (Stream<Path> files = Files.list(directory)) {
            sheets = files.filter(path -> path.getFileName().toString().endsWith(".png")).toList();
        }
        for (Path sheet : sheets) Files.delete(sheet);
    }

    /** Writes beside the target and moves over it, so a reader never sees half a file. */
    private static void replace(Path target, byte[] content) throws IOException {
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path staged = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(staged, content);
        try {
            Files.move(staged, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(staged, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String key(String jarChecksum, Set<Integer> codePoints) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            digest.update((GENERATION + "\n" + jarChecksum + "\n").getBytes(StandardCharsets.UTF_8));
            for (int point : new TreeSet<>(codePoints))
                digest.update((Integer.toHexString(point) + " ").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
