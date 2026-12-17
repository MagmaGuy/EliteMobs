package com.magmaguy.elitemobs.presentation.actionbar;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Cuts the class-name font down to the characters a server shows.
 *
 * <p>The shipped font positions all of Unifont, 112,017 characters in 447 sheets, so that a class name in any
 * language sits at the HUD's height. A server only ever draws the characters of its own class names. This builds the
 * same font with only those: the shifted copies of the client's own font textures are kept as they are, and the
 * requested Unifont glyphs are copied, pixel for pixel, into as few new sheets as they fill. Any other character
 * falls back to the default font, readable though not at the HUD's height.</p>
 *
 * <p>It has no server dependency, so it can move to a shared library when a second font needs it.</p>
 */
public final class ClassNameFontSubset {
    /** Resource location prefix of the Unifont sheets in the shipped font. */
    public static final String UNICODE_SHEETS = "elitemobs:font/combat_hud_unicode/";
    private static final int COLUMNS = 16;
    private static final int GLYPH_ROWS = 16;
    private static final int GLYPHS_PER_SHEET = 256;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private ClassNameFontSubset() {
    }

    /** Opens one shipped Unifont sheet by its file name, such as {@code w16_0.png}. */
    public interface Sheets {
        BufferedImage open(String name) throws IOException;
    }

    /**
     * @param fontJson the font definition to export in place of the shipped one
     * @param sheets   the sheets it names, PNG bytes by file name, in the order they are used
     */
    public record Result(String fontJson, Map<String, byte[]> sheets) {
    }

    private record Glyph(int codePoint, String sheet, int column, int row) {
    }

    /** Glyphs that can share a sheet and a provider. */
    private record Layout(int width, int height, int ascent) {
    }

    public static Result build(JsonObject fullFont, Sheets sheets, Set<Integer> codePoints) throws IOException {
        JsonArray providers = fullFont.getAsJsonArray("providers");
        List<JsonElement> kept = new ArrayList<>();
        int insertAt = -1;
        Map<String, List<Glyph>> wantedBySheet = new LinkedHashMap<>();
        Map<String, JsonObject> providerBySheet = new HashMap<>();

        for (JsonElement element : providers) {
            JsonObject provider = element.getAsJsonObject();
            String file = provider.has("file") ? provider.get("file").getAsString() : "";
            if (!file.startsWith(UNICODE_SHEETS)) {
                kept.add(provider.deepCopy());
                continue;
            }
            if (insertAt < 0) insertAt = kept.size();
            String sheet = file.substring(UNICODE_SHEETS.length());
            JsonArray rows = provider.getAsJsonArray("chars");
            for (int row = 0; row < rows.size(); row++) {
                int[] cells = rows.get(row).getAsString().codePoints().toArray();
                for (int column = 0; column < cells.length; column++) {
                    if (cells[column] == 0 || !codePoints.contains(cells[column])) continue;
                    wantedBySheet.computeIfAbsent(sheet, ignored -> new ArrayList<>())
                            .add(new Glyph(cells[column], sheet, column, row));
                    providerBySheet.put(sheet, provider);
                }
            }
        }

        // Each wanted glyph with its pixels, grouped by what a provider must share and sorted by character, so the
        // files do not depend on the order the characters were asked for.
        Map<Layout, TreeMap<Integer, int[]>> pixelsByLayout = new TreeMap<>(Comparator
                .comparingInt(Layout::width).thenComparingInt(Layout::height).thenComparingInt(Layout::ascent));
        for (Map.Entry<String, List<Glyph>> entry : wantedBySheet.entrySet()) {
            BufferedImage source = sheets.open(entry.getKey());
            if (source == null) throw new IOException("Unreadable font sheet " + entry.getKey());
            JsonObject provider = providerBySheet.get(entry.getKey());
            int width = source.getWidth() / COLUMNS;
            Layout layout = new Layout(width, provider.get("height").getAsInt(), provider.get("ascent").getAsInt());
            for (Glyph glyph : entry.getValue()) {
                int[] pixels = source.getRGB(glyph.column() * width, glyph.row() * GLYPH_ROWS, width, GLYPH_ROWS,
                        null, 0, width);
                pixelsByLayout.computeIfAbsent(layout, ignored -> new TreeMap<>()).put(glyph.codePoint(), pixels);
            }
        }

        Map<String, byte[]> written = new LinkedHashMap<>();
        List<JsonElement> cut = new ArrayList<>();
        Map<Integer, Integer> pagesByWidth = new HashMap<>();
        for (Map.Entry<Layout, TreeMap<Integer, int[]>> group : pixelsByLayout.entrySet()) {
            Layout layout = group.getKey();
            List<Map.Entry<Integer, int[]>> glyphs = new ArrayList<>(group.getValue().entrySet());
            for (int offset = 0; offset < glyphs.size(); offset += GLYPHS_PER_SHEET) {
                List<Map.Entry<Integer, int[]>> page = glyphs.subList(offset, Math.min(glyphs.size(), offset + GLYPHS_PER_SHEET));
                // Pages are numbered per width, as in the shipped font: w16_0.png, w16_1.png.
                int pageNumber = pagesByWidth.merge(layout.width(), 1, Integer::sum) - 1;
                String name = "w" + layout.width() + "_" + pageNumber + ".png";
                written.put(name, sheet(page, layout.width()));
                cut.add(provider(name, layout, page));
            }
        }

        JsonArray result = new JsonArray();
        if (insertAt < 0) insertAt = kept.size();
        for (int i = 0; i < kept.size(); i++) {
            if (i == insertAt) cut.forEach(result::add);
            result.add(kept.get(i));
        }
        if (insertAt >= kept.size()) cut.forEach(result::add);
        JsonObject fallback = new JsonObject();
        fallback.addProperty("type", "reference");
        fallback.addProperty("id", "minecraft:default");
        result.add(fallback);

        JsonObject font = new JsonObject();
        font.add("providers", result);
        return new Result(GSON.toJson(font), written);
    }

    private static byte[] sheet(List<Map.Entry<Integer, int[]>> glyphs, int width) throws IOException {
        int rows = (glyphs.size() + COLUMNS - 1) / COLUMNS;
        BufferedImage image = new BufferedImage(width * COLUMNS, rows * GLYPH_ROWS, BufferedImage.TYPE_INT_ARGB);
        for (int index = 0; index < glyphs.size(); index++) {
            image.setRGB(index % COLUMNS * width, index / COLUMNS * GLYPH_ROWS, width, GLYPH_ROWS,
                    glyphs.get(index).getValue(), 0, width);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", out)) throw new IOException("No PNG writer is available");
        return out.toByteArray();
    }

    private static JsonObject provider(String name, Layout layout, List<Map.Entry<Integer, int[]>> glyphs) {
        JsonArray chars = new JsonArray();
        for (int offset = 0; offset < glyphs.size(); offset += COLUMNS) {
            StringBuilder row = new StringBuilder();
            for (int column = 0; column < COLUMNS; column++) {
                int index = offset + column;
                // An unused cell is the null character, as in the shipped font.
                row.appendCodePoint(index < glyphs.size() ? glyphs.get(index).getKey() : 0);
            }
            chars.add(row.toString());
        }
        JsonObject provider = new JsonObject();
        provider.addProperty("type", "bitmap");
        provider.addProperty("file", UNICODE_SHEETS + name);
        provider.addProperty("height", layout.height());
        provider.addProperty("ascent", layout.ascent());
        provider.add("chars", chars);
        return provider;
    }
}
