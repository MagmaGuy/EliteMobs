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
 * Writes the class-name font into a resource pack being built: the font cut down to the characters this server's
 * class names use, instead of the 447 sheets and megabyte of definition the jar carries. The jar's copy stays the
 * source. It only ever writes into a pack that is not in use; {@code ResourcePackExport} builds the pack beside the
 * live one and swaps it in whole.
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

    /** Whether the pack holds a class-name font definition. */
    public static boolean present(Path pack) {
        return Files.isRegularFile(pack.resolve(FONT));
    }

    /**
     * Writes the font cut down to {@code codePoints} into a pack being built. The pack is not in use: a failure
     * part way leaves files that {@link #remove} takes out again.
     */
    public static void writeCut(Path pack, Set<Integer> codePoints, Source shipped) throws IOException {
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
        Path sheets = Files.createDirectories(pack.resolve(SHEETS));
        for (Map.Entry<String, byte[]> sheet : cut.sheets().entrySet())
            Files.write(sheets.resolve(sheet.getKey()), sheet.getValue());
        Files.createDirectories(pack.resolve(FONT).getParent());
        Files.write(pack.resolve(FONT), cut.fontJson().getBytes(StandardCharsets.UTF_8));
    }

    /** Writes the font as the jar ships it, every sheet included, into a pack being built. */
    public static void writeFull(Path pack, Source shipped) throws IOException {
        byte[] definition;
        try (InputStream in = shipped.open(FONT)) {
            definition = in.readAllBytes();
        }
        JsonObject fullFont = JsonParser.parseString(new String(definition, StandardCharsets.UTF_8)).getAsJsonObject();
        Path sheets = Files.createDirectories(pack.resolve(SHEETS));
        for (JsonElement element : fullFont.getAsJsonArray("providers")) {
            JsonObject provider = element.getAsJsonObject();
            if (!provider.has("file") || !provider.get("file").getAsString().startsWith(ClassNameFontSubset.UNICODE_SHEETS))
                continue;
            String name = provider.get("file").getAsString().substring(ClassNameFontSubset.UNICODE_SHEETS.length());
            try (InputStream in = shipped.open(SHEETS + name)) {
                Files.copy(in, sheets.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Files.createDirectories(pack.resolve(FONT).getParent());
        Files.write(pack.resolve(FONT), definition);
    }

    /** Takes every file this export writes out of a pack being built; anything else, such as the licence, stays. */
    public static void remove(Path pack) throws IOException {
        Files.deleteIfExists(pack.resolve(FONT));
        Path sheets = pack.resolve(SHEETS);
        if (!Files.isDirectory(sheets)) return;
        List<Path> written;
        try (Stream<Path> files = Files.list(sheets)) {
            written = files.filter(path -> owns(pack.relativize(path).toString())).toList();
        }
        for (Path sheet : written) Files.delete(sheet);
    }

    /** What a cut font was built from: this jar's font and these characters. Kept beside the pack. */
    public static String key(String jarChecksum, Set<Integer> codePoints) {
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
