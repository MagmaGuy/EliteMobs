package com.magmaguy.elitemobs.config.translations;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Handles loading and accessing translations from a per-language CSV file.
 * Each language has its own CSV with format: "key","en","<lang_code>"
 * Example: french.csv has columns "key","en","fr"
 * <p>
 * <b>How a corrected English default reaches an already-translated server</b>
 * The live CSV alone cannot answer the only question that matters when the plugin ships corrected text:
 * <em>did the shipped default change, or did a human deliberately write this?</em> Both look identical on disk.
 * Before this was tracked, {@code add} simply refused to touch any key that already had an {@code en} value, so a
 * server running French kept the original wrong English - and the translation derived from it - forever.
 * <p>
 * The reference point is persisted in a sidecar CSV, {@code <language>_data.csv}, with the same schema as the live
 * file. For every key it records the pair the live row was last reconciled against:
 * <ul>
 *     <li>{@code en} - the shipped English default the stored row was derived from.</li>
 *     <li>{@code <lang_code>} - the translation that was present at that same moment.</li>
 * </ul>
 * A sidecar rather than a fourth column in {@code <language>.csv}, because the live file is a published artifact:
 * it is downloaded verbatim from {@code magmaguy.com/api/elitemobs_translations/<language>.csv} and edited by
 * translators in spreadsheet software. {@link TranslationCsvParser.TranslationData} also models every column after
 * the key as a <em>language</em>, so a baseline column would be a fake language that
 * {@link TranslationCsvParser.TranslationData#getLanguages()} would happily hand to player-facing lookups. The
 * sidecar keeps the published schema untouched, is already excluded from the {@code /em language} listing, and a
 * missing one is a well defined state rather than a parse error.
 * <p>
 * <b>Ownership</b>
 * The {@code en} column is plugin-owned reference data: on a translated server it is only ever displayed when the
 * language cell is blank, so it is the shipped default's mirror, not a place anyone edits to change what players
 * see. The {@code <lang_code>} column is human-owned. Reconciliation therefore <strong>never writes the language
 * column of an existing row</strong> - it only ever refreshes {@code en}, and reports how many translations were
 * left pointing at English text that has since changed. Only a downloaded translation update writes that column, and
 * only where it still holds the recorded translation, or holds blank or English text where none is recorded
 * ({@link #applyPendingUpdate}).
 */
public class TranslationsConfigFields {

    private static final String TRANSLATIONS_DATA_SUFFIX = "_data.csv";
    private static final String BEFORE_UPDATE_SUFFIX = ".csv.before-update";
    static final String TEXT_KEY_PREFIX = "text.";
    private static final String ENGLISH_COLUMN = "en";
    /**
     * Reconciliation counters are summarised in a single console line, so only a handful of example keys are kept.
     */
    private static final int REPORTED_KEY_SAMPLE_SIZE = 5;
    /**
     * Upper bound on how long the pending write may be pushed back while keys are still being registered.
     */
    private static final int MAX_FLUSH_DEFERRALS = 20;

    private final String languageName; // e.g., "french"
    private final String languageCode; // e.g., "fr"
    private final List<String> refreshedSample = new ArrayList<>();
    private final List<String> staleSample = new ArrayList<>();
    private final List<String> handWrittenSample = new ArrayList<>();
    private final List<String> customizedSample = new ArrayList<>();
    private final List<String> conflictingSample = new ArrayList<>();
    private int movedTranslationCount = 0;
    private int conflictingTranslationCount = 0;
    private TranslationCsvParser.TranslationData translationData;
    /**
     * The shipped English / shipped translation each live row was last reconciled against. Persisted to
     * {@code <language>_data.csv}.
     */
    private TranslationCsvParser.TranslationData baselineData;
    private Path translationsPath;
    private Path baselinePath;
    private boolean saving = false;
    private boolean dirty = false;
    private boolean baselineDirty = false;
    /**
     * Cleared when the CSV on disk could not be read, so a file EliteMobs failed to parse is never replaced by one
     * rebuilt from English defaults.
     */
    private boolean writable = true;
    private int addedKeyCount = 0;
    private int adoptedKeyCount = 0;
    private int refreshedKeyCount = 0;
    private int staleTranslationCount = 0;
    private int handWrittenTranslationCount = 0;
    private int customizedEnglishCount = 0;
    private boolean reported = false;
    /**
     * Bumped by every reconciliation that changed something, so a pending flush can tell whether boot has settled.
     */
    private int changeGeneration = 0;
    private final Object writeLock = new Object();
    private volatile boolean stopped;
    private BukkitTask pendingFlush;
    private int writeFailures;
    private int shapeConflictCount;
    /**
     * The merged translation update, deleted once the merge is saved.
     */
    private volatile Path appliedUpdate;

    public TranslationsConfigFields() {
        // Parse language name from config (e.g., "french" or "french.yml" -> "french")
        String configLang = DefaultConfig.getLanguage();
        this.languageName = configLang.replace(".yml", "").replace(".csv", "");
        this.languageCode = getLanguageCode(languageName.toLowerCase());
        initialize();
    }

    /**
     * Reconciles one key against the English default the plugin currently ships.
     * <p>
     * Package-private and static so the decision table can be exercised without a server: this is the whole of the
     * "shipped default changed" versus "a human customised this" logic.
     *
     * @param live           the CSV that is served to players and edited by translators
     * @param baseline       the sidecar recording what each live row was derived from; mutated in place
     * @param key            the fully qualified translation key
     * @param shippedDefault the English default the running plugin currently ships, {@link String} or {@link List}
     * @param languageCode   the language column of the live CSV
     * @return what was decided, for reporting
     */
    static ReconciliationOutcome reconcile(TranslationCsvParser.TranslationData live,
                                           TranslationCsvParser.TranslationData baseline,
                                           String key,
                                           Object shippedDefault,
                                           String languageCode) {
        Object liveEnglish = live.get(key, ENGLISH_COLUMN);
        for (String language : live.getLanguages()) {
            Object translated = live.get(key, language);
            if (!ENGLISH_COLUMN.equals(language) && translated != null
                    && (translated instanceof List) != (shippedDefault instanceof List))
                return ReconciliationOutcome.SHAPE_CONFLICT;
        }

        if (liveEnglish == null) {
            //Brand new key. The shipped default is both the English and the starting point for the translator.
            live.set(key, ENGLISH_COLUMN, shippedDefault);
            if (!ENGLISH_COLUMN.equals(languageCode) && live.get(key, languageCode) == null)
                live.set(key, languageCode, shippedDefault);
            baseline.set(key, ENGLISH_COLUMN, shippedDefault);
            recordTranslationBaseline(live, baseline, key, languageCode);
            return ReconciliationOutcome.ADDED;
        }

        Object baselineEnglish = baseline.get(key, ENGLISH_COLUMN);
        boolean adopting = baselineEnglish == null;
        if (adopting) {
            //A CSV written before baselines were tracked. The row as it stands becomes the reference point, which
            //resolves this boot toward refreshing the en cell: on a file with no recorded history there is nothing to
            //distinguish "the shipped default was corrected" from "someone edited the en cell", and en is the column
            //the plugin owns. The translation is recorded and left exactly as it is, so nothing a human wrote is lost.
            baselineEnglish = liveEnglish;
            baseline.set(key, ENGLISH_COLUMN, liveEnglish);
            recordTranslationBaseline(live, baseline, key, languageCode);
        }

        int paddingWidth = Math.max(otherLanguageWidth(live, key), otherLanguageWidth(baseline, key));
        if (csvValuesEqual(shippedDefault, baselineEnglish, paddingWidth))
            //The overwhelming majority of keys on every boot after the first.
            return adopting ? ReconciliationOutcome.BASELINE_ADOPTED : ReconciliationOutcome.UNCHANGED;

        if (!csvValuesEqual(liveEnglish, baselineEnglish, paddingWidth))
            //Someone edited the en cell after it was last reconciled. Refreshing would overwrite that edit, so the
            //whole row is left alone and reported instead. The baseline is deliberately not advanced, so the key keeps
            //being reported until a human resolves it.
            return ReconciliationOutcome.ENGLISH_CUSTOMIZED;

        //The en cell still matches what the plugin shipped last time, so nobody has claimed it and the corrected
        //default is safe to write. The language column is untouched either way.
        live.set(key, ENGLISH_COLUMN, shippedDefault);
        baseline.set(key, ENGLISH_COLUMN, shippedDefault);
        return ReconciliationOutcome.ENGLISH_REFRESHED;
    }

    private static int otherLanguageWidth(TranslationCsvParser.TranslationData data, String key) {
        int width = 0;
        for (String language : data.getLanguages()) {
            if (ENGLISH_COLUMN.equals(language)) continue;
            List<String> values = data.getList(key, language);
            if (values != null) width = Math.max(width, values.size());
        }
        return width;
    }

    /** The existing rectangular CSV pads a shorter column; compare in that same representation. */
    private static boolean csvValuesEqual(Object first, Object second, int paddingWidth) {
        if (Objects.equals(first, second)) return true;
        if (!(first instanceof List<?> a) || !(second instanceof List<?> b)) return false;
        int length = Math.max(a.size(), b.size());
        if (length > paddingWidth) return false;
        for (int i = 0; i < length; i++)
            if (!Objects.equals(i < a.size() ? a.get(i) : "", i < b.size() ? b.get(i) : "")) return false;
        return true;
    }

    /**
     * Drops the recorded baselines for a language.
     * <p>
     * Must be called whenever {@code <language>.csv} is replaced from outside the plugin - a download from
     * {@code magmaguy.com/api/elitemobs_translations}, or a regenerated {@code custom.csv}. The sidecar describes the
     * file it was derived from; against a different file every row whose English happens to differ looks hand-edited,
     * and reconciliation would then correctly but uselessly refuse to touch any of them. Deleting it puts the language
     * back into the adoption path, which records the new file as the reference point without rewriting anything.
     */
    public static void discardBaseline(Path translationsFolder, String languageName) {
        try {
            Files.deleteIfExists(translationsFolder.resolve(languageName + TRANSLATIONS_DATA_SUFFIX));
        } catch (IOException e) {
            Logger.warn("Could not remove the stale translation baselines for " + languageName + ": " + e.getMessage());
        }
    }

    /**
     * Records the translation the live row currently carries, so a later boot can tell an untouched shipped
     * translation apart from one a translator wrote. Never records a null: an all-null row would be written back to
     * the sidecar as an empty line.
     */
    private static void recordTranslationBaseline(TranslationCsvParser.TranslationData live,
                                                  TranslationCsvParser.TranslationData baseline,
                                                  String key,
                                                  String languageCode) {
        if (ENGLISH_COLUMN.equals(languageCode)) return;
        Object translation = live.get(key, languageCode);
        if (translation == null) return;
        baseline.set(key, languageCode, translation);
    }

    /**
     * Maps language names to their ISO codes for CSV column headers.
     * Special case: "custom" uses "custom" as both name and code.
     */
    private String getLanguageCode(String languageName) {
        return switch (languageName) {
            case "english" -> ENGLISH_COLUMN;
            case "custom" -> "custom"; // Special: custom language for user modifications
            case "french" -> "fr";
            case "german" -> "de";
            case "spanish" -> "es";
            case "italian" -> "it";
            case "brazilianportuguese", "portuguesebrazilian" -> "pt_br";
            case "russian" -> "ru";
            case "chinese", "chinesesimplified" -> "zh_cn";
            case "chinesetraditional" -> "zh_tw";
            case "japanese" -> "ja";
            case "korean" -> "ko";
            case "polish" -> "pl";
            case "dutch" -> "nl";
            case "czech" -> "cs";
            case "hungarian" -> "hu";
            case "romanian" -> "ro";
            case "turkish" -> "tr";
            case "vietnamese" -> "vi";
            case "indonesian" -> "id";
            default -> languageName; // Use name as code if unknown
        };
    }

    private void initialize() {
        Path folder = Paths.get(MetadataHandler.PLUGIN.getDataFolder().getAbsolutePath(), "translations");
        String csvFilename = languageName + ".csv";
        translationsPath = folder.resolve(csvFilename);
        baselinePath = folder.resolve(languageName + TRANSLATIONS_DATA_SUFFIX);

        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            Logger.warn("Failed to create the translations folder: " + e.getMessage());
        }

        translationData = loadTranslations(csvFilename);
        translationData.addLanguage(ENGLISH_COLUMN);
        translationData.addLanguage(languageCode);

        //Loaded separately and never allowed to take the live translations down with it: an empty or truncated sidecar
        //is recoverable, and treating it as a total failure would blank the in-memory CSV and then write that blank
        //back over the translator's file.
        baselineData = loadBaseline();
        baselineData.addLanguage(ENGLISH_COLUMN);
        baselineData.addLanguage(languageCode);

        applyPendingUpdate(folder);
    }

    /**
     * Merges a translation update downloaded by {@link TranslationUpdater} into the live file, before any key registers.
     * <p>
     * A row takes the published translation while it still holds the translation recorded in the baseline, which is
     * what was last shipped for it. A translation edited since it was recorded is kept and counted. A row with no
     * recorded translation, such as text for content this server never loads, takes it only while it is blank or still
     * its English: anything else may be a translator's work, and nothing here can tell it apart from an older download,
     * so it is kept. Every translation the merge writes or finds already current is recorded, so an edit made after
     * this merge is kept by the next one. The {@code en} cell follows the translation it was published with, unless it
     * was edited by hand; registration then reconciles it with the English this build ships.
     * Rows missing here are added, except the field-key copies of content lines, which {@link #moveLegacyRow} would
     * remove again.
     * <p>
     * The update is renamed to {@code .applying} first and deleted only once the merge is saved, so a crash before that
     * applies it again on the next start. The file as it was before the merge is kept as
     * {@code <language>.csv.before-update}, because baselines adopted before they were tracked may hold hand edits.
     */
    private void applyPendingUpdate(Path folder) {
        if (!writable || !DefaultConfig.isAutoUpdateTranslations()) return;
        Path update = folder.resolve(languageName + TranslationUpdater.UPDATE_SUFFIX);
        Path applying = folder.resolve(languageName + TranslationUpdater.APPLYING_SUFFIX);
        try {
            //A newer download supersedes one whose merge was never saved.
            if (Files.exists(update))
                Files.move(update, applying, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Logger.warn("Could not apply the downloaded " + languageName + " translation update: " + e.getMessage());
            return;
        }
        if (!Files.exists(applying)) return;
        TranslationCsvParser.TranslationData published;
        try {
            published = TranslationCsvParser.parse(applying);
        } catch (IOException e) {
            Logger.warn("Discarded a downloaded " + languageName + " translation update that could not be read: " + e.getMessage());
            deleteAppliedUpdate(applying);
            return;
        }
        if (!published.getLanguages().contains(languageCode)) {
            Logger.warn("Discarded a downloaded " + languageName + " translation update without a " + languageCode + " column.");
            deleteAppliedUpdate(applying);
            return;
        }

        Map<Object, Object> contentTranslations = new HashMap<>();
        for (String key : published.getKeys())
            if (key.startsWith(TEXT_KEY_PREFIX))
                contentTranslations.put(published.get(key, ENGLISH_COLUMN), published.get(key, languageCode));

        int updated = 0;
        int added = 0;
        int kept = 0;
        int unrecordedKept = 0;
        boolean recorded = false;
        List<String> keptSample = new ArrayList<>();
        for (String key : published.getKeys()) {
            Object publishedEnglish = published.get(key, ENGLISH_COLUMN);
            Object publishedTranslation = published.get(key, languageCode);
            if (isMissingTranslation(publishedTranslation)) continue;

            if (!translationData.hasKey(key)) {
                if (!key.startsWith(TEXT_KEY_PREFIX) && contentTranslations.containsKey(publishedEnglish)
                        && Objects.equals(contentTranslations.get(publishedEnglish), publishedTranslation)) continue;
                if (publishedEnglish != null) translationData.set(key, ENGLISH_COLUMN, publishedEnglish);
                translationData.set(key, languageCode, publishedTranslation);
                recordDownloaded(key, publishedTranslation);
                added++;
                continue;
            }

            if (mixesShapes(translationData, key, publishedTranslation) || mixesShapes(baselineData, key, publishedTranslation)
                    || (publishedEnglish != null && (publishedEnglish instanceof List) != (publishedTranslation instanceof List)))
                continue;
            int width = Math.max(Math.max(otherLanguageWidth(translationData, key), otherLanguageWidth(baselineData, key)),
                    otherLanguageWidth(published, key));
            Object liveEnglish = translationData.get(key, ENGLISH_COLUMN);
            Object liveTranslation = translationData.get(key, languageCode);
            Object recordedTranslation = baselineData.get(key, languageCode);

            if (csvValuesEqual(liveTranslation, publishedTranslation, width)) {
                //Already current, perhaps because someone wrote the same fix. It now counts as shipped.
                if (recordedTranslation == null || !csvValuesEqual(recordedTranslation, publishedTranslation, width)) {
                    recordDownloaded(key, liveTranslation);
                    recorded = true;
                }
                continue;
            }
            if (recordedTranslation != null) {
                if (!csvValuesEqual(liveTranslation, recordedTranslation, width)) {
                    kept++;
                    recordSample(keptSample, key);
                    continue;
                }
            } else if (!isMissingTranslation(liveTranslation) && !csvValuesEqual(liveTranslation, liveEnglish, width)) {
                //Nothing records where this translation came from. Left unrecorded, so a later registration adopts it
                //as it stands, the same as before this merge.
                unrecordedKept++;
                continue;
            }

            translationData.set(key, languageCode, publishedTranslation);
            Object recordedEnglish = baselineData.get(key, ENGLISH_COLUMN);
            if (publishedEnglish != null
                    && (recordedEnglish == null || csvValuesEqual(liveEnglish, recordedEnglish, width))) {
                translationData.set(key, ENGLISH_COLUMN, publishedEnglish);
                if (recordedEnglish != null) baselineData.set(key, ENGLISH_COLUMN, publishedEnglish);
            }
            recordDownloaded(key, publishedTranslation);
            updated++;
        }

        if (kept > 0)
            Logger.info(kept + " translations you edited in " + languageName + ".csv were kept instead of the downloaded"
                    + " update (e.g. " + String.join(", ", keptSample) + ").");
        if (unrecordedKept > 0)
            Logger.info(unrecordedKept + " translations in " + languageName + ".csv that differ from the downloaded"
                    + " update were kept, because EliteMobs has no record of where they came from (usually text for"
                    + " content this server doesn't load).");
        if (updated == 0 && added == 0 && !recorded) {
            deleteAppliedUpdate(applying);
            return;
        }
        if (updated > 0) {
            try {
                Files.copy(translationsPath, folder.resolve(languageName + BEFORE_UPDATE_SUFFIX), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                Logger.warn("Could not keep a copy of " + languageName + ".csv before updating it: " + e.getMessage());
            }
        }
        Logger.info("Applied the downloaded " + languageName + " translations: " + updated + " updated, " + added
                + " added." + (updated > 0 ? " The previous file is kept as translations/" + languageName + BEFORE_UPDATE_SUFFIX + "." : ""));
        appliedUpdate = applying;
        if (updated > 0 || added > 0) dirty = true;
        if (updated > 0 || added > 0 || recorded) baselineDirty = true;
        changeGeneration++;
        scheduleSave();
    }

    /**
     * Records a translation from the published file as the shipped one, so the next merge keeps an edit made after
     * this one. A row with no recorded English also takes the live {@code en} cell, which is what registration would
     * adopt, so the baseline row is complete either way.
     */
    private void recordDownloaded(String key, Object translation) {
        if (baselineData.get(key, ENGLISH_COLUMN) == null) {
            Object english = translationData.get(key, ENGLISH_COLUMN);
            if (english != null) baselineData.set(key, ENGLISH_COLUMN, english);
        }
        baselineData.set(key, languageCode, translation);
    }

    private static boolean mixesShapes(TranslationCsvParser.TranslationData data, String key, Object value) {
        for (String language : data.getLanguages()) {
            Object existing = data.get(key, language);
            if (existing != null && (existing instanceof List) != (value instanceof List)) return true;
        }
        return false;
    }

    private void deleteAppliedUpdate(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            Logger.warn("Could not remove the applied " + languageName + " translation update: " + e.getMessage());
        }
    }

    private TranslationCsvParser.TranslationData loadTranslations(String csvFilename) {
        if (Files.exists(translationsPath)) {
            try {
                TranslationCsvParser.TranslationData parsed = TranslationCsvParser.parse(translationsPath);
                Logger.info("Loaded translations from " + csvFilename);
                return parsed;
            } catch (IOException e) {
                //Refuse to write anything for the rest of the session. Starting from a blank slate and saving would
                //replace a file EliteMobs merely failed to read with English defaults.
                writable = false;
                Logger.warn("Could not read translations/" + csvFilename + " (" + e.getMessage()
                        + "). EliteMobs is falling back to English text and will not modify the file. Fix or delete it"
                        + " and run '/em language " + languageName + "' to restore translations.");
                return new TranslationCsvParser.TranslationData(List.of(ENGLISH_COLUMN, languageCode));
            }
        }

        // Translations are downloaded on demand by /em language rather than bundled (they multiply the jar size
        // several times over), but honour a shaded-in CSV if one is ever present.
        try (InputStream in = MetadataHandler.PLUGIN.getResource("translations/" + csvFilename)) {
            if (in != null) {
                Files.copy(in, translationsPath);
                TranslationCsvParser.TranslationData parsed = TranslationCsvParser.parse(translationsPath);
                Logger.info("Copied bundled translation: " + csvFilename);
                return parsed;
            }
        } catch (IOException e) {
            Logger.warn("Failed to install the bundled translation " + csvFilename + ": " + e.getMessage());
        }

        Logger.info("Created new empty translations for: " + languageName);
        return new TranslationCsvParser.TranslationData(List.of(ENGLISH_COLUMN, languageCode));
    }

    /**
     * A missing sidecar is the normal state for every server upgrading from a build that did not record baselines:
     * every key then takes the adoption path, which records the file as it stands and rewrites nothing a human owns.
     */
    private TranslationCsvParser.TranslationData loadBaseline() {
        if (!Files.exists(baselinePath))
            return new TranslationCsvParser.TranslationData(List.of(ENGLISH_COLUMN, languageCode));
        try {
            return TranslationCsvParser.parse(baselinePath);
        } catch (IOException e) {
            Logger.warn("Could not read translations/" + languageName + TRANSLATIONS_DATA_SUFFIX + " (" + e.getMessage()
                    + "); rebuilding it from the current translations.");
            return new TranslationCsvParser.TranslationData(List.of(ENGLISH_COLUMN, languageCode));
        }
    }

    /**
     * Registers a translation key with the English default the plugin currently ships, reconciling it against the
     * recorded baseline. See the class javadoc for what each outcome means.
     */
    public synchronized void add(String filename, String key, Object value) {
        value = withAmpersandCodes(value);
        if (value == null || stopped) return;
        register(filename.replace(".yml", "") + "." + key, value);
    }

    /**
     * Registers text under the key made from its English, {@code text.<hash>}.
     * <p>
     * Content fields were keyed {@code <file>.<field>} before. When that row was written for this same English, its
     * translation moves to the text key and the row is removed, so nothing a translator wrote is lost and no inert
     * duplicate is left to edit. A row written for other English describes text that no longer exists and is left
     * alone, and so is one translated differently from a translation the text key already has.
     *
     * @param legacyFilename the content file, or null for text that never had a field key (script text)
     */
    public synchronized void addText(String hash, String legacyFilename, String legacyKey, Object value) {
        value = withAmpersandCodes(value);
        if (value == null || stopped) return;
        String textKey = TEXT_KEY_PREFIX + hash;
        if (legacyFilename != null && moveLegacyRow(legacyFilename.replace(".yml", "") + "." + legacyKey, textKey, value)) {
            dirty = true;
            baselineDirty = true;
            changeGeneration++;
            scheduleSave();
        }
        register(textKey, value);
    }

    private boolean moveLegacyRow(String legacyKey, String textKey, Object english) {
        if (!translationData.hasKey(legacyKey)) return false;
        int width = Math.max(otherLanguageWidth(translationData, legacyKey), otherLanguageWidth(baselineData, legacyKey));
        if (!csvValuesEqual(translationData.get(legacyKey, ENGLISH_COLUMN), english, width)) return false;
        Object legacy = translationData.get(legacyKey, languageCode);
        if (!ENGLISH_COLUMN.equals(languageCode) && !isMissingTranslation(legacy) && !csvValuesEqual(legacy, english, width)) {
            Object current = translationData.get(textKey, languageCode);
            if (isMissingTranslation(current) || csvValuesEqual(current, english, width)) {
                translationData.set(textKey, languageCode, legacy);
                //A shipped translation replacing a placeholder is recorded as shipped, so translation updates still
                //reach it. One edited after its own baseline stays unrecorded and is kept as an edit.
                Object recordedLegacy = baselineData.get(legacyKey, languageCode);
                if (baselineData.hasKey(textKey) && (recordedLegacy == null || csvValuesEqual(recordedLegacy, legacy, width)))
                    baselineData.set(textKey, languageCode, legacy);
                movedTranslationCount++;
            } else if (!Objects.equals(current, legacy)) {
                conflictingTranslationCount++;
                recordSample(conflictingSample, legacyKey);
                return false;
            }
        }
        translationData.remove(legacyKey);
        baselineData.remove(legacyKey);
        return true;
    }

    private void register(String realKey, Object value) {
        ReconciliationOutcome outcome = reconcile(translationData, baselineData, realKey, value, languageCode);

        switch (outcome) {
            case UNCHANGED -> {
                //Nothing moved, so neither file needs rewriting. This is every key on a steady-state boot, which is
                //why an unchanged server no longer rewrites its CSV at all.
                return;
            }
            case ADDED -> {
                addedKeyCount++;
                dirty = true;
                baselineDirty = true;
            }
            case BASELINE_ADOPTED -> {
                adoptedKeyCount++;
                baselineDirty = true;
            }
            case ENGLISH_REFRESHED -> {
                refreshedKeyCount++;
                recordSample(refreshedSample, realKey);
                recordTranslationStaleness(realKey, value);
                dirty = true;
                baselineDirty = true;
            }
            case ENGLISH_CUSTOMIZED -> {
                customizedEnglishCount++;
                recordSample(customizedSample, realKey);
            }
            case SHAPE_CONFLICT -> shapeConflictCount++;
        }

        changeGeneration++;
        scheduleSave();
    }

    /**
     * A refreshed English default leaves any existing translation describing text that no longer exists. The
     * translation is never deleted - on a translated server the CSV is the only copy of it - it is only counted so the
     * operator knows how much of the file is now out of date, and which remedy applies.
     * <p>
     * The recorded baseline translation separates the two cases: a translation that still matches what shipped can be
     * replaced wholesale by re-downloading the language, while one that no longer matches was written by a human and
     * a re-download would destroy it.
     */
    private void recordTranslationStaleness(String realKey, Object refreshedEnglish) {
        if (ENGLISH_COLUMN.equals(languageCode)) return;
        Object translated = translationData.get(realKey, languageCode);
        if (isMissingTranslation(translated)) return;
        //A translation identical to the new English is simply an untranslated placeholder.
        if (Objects.equals(translated, refreshedEnglish)) return;

        if (Objects.equals(translated, baselineData.get(realKey, languageCode))) {
            staleTranslationCount++;
            recordSample(staleSample, realKey);
        } else {
            handWrittenTranslationCount++;
            recordSample(handWrittenSample, realKey);
        }
    }

    private void recordSample(List<String> sample, String realKey) {
        if (sample.size() < REPORTED_KEY_SAMPLE_SIZE) sample.add(realKey);
    }

    /**
     * Gets the translated value for a key.
     * Returns target language value if available, otherwise falls back to English.
     */
    public synchronized Object get(String filename, String key) {
        Object value = getRaw(filename, key);

        // Apply color conversion
        if (value instanceof String s) {
            return ChatColorConverter.convert(s);
        } else if (value instanceof List<?> list) {
            @SuppressWarnings("unchecked")
            List<String> stringList = (List<String>) list;
            return ChatColorConverter.convert(stringList);
        }

        return value;
    }

    /**
     * {@link #get(String, String)} without the color conversion, for text whose placeholders are filled in before it
     * is converted.
     */
    public synchronized Object getRaw(String filename, String key) {
        String filteredFilename = filename.replace(".yml", "");
        String realKey = filteredFilename + "." + key;

        // Try target language first (unless we're English)
        Object value = null;
        if (!ENGLISH_COLUMN.equals(languageCode)) {
            value = translationData.get(realKey, languageCode);
            if (isMissingTranslation(value)) {
                value = null;
            }
        }

        // Fall back to English
        if (value == null) {
            value = translationData.get(realKey, ENGLISH_COLUMN);
        }

        return value;
    }

    private boolean isMissingTranslation(Object value) {
        if (value == null) return true;
        if (value instanceof String string) return string.isBlank();
        if (value instanceof List<?> list) {
            return list.isEmpty() || list.stream().allMatch(item ->
                    item == null || item.toString().isBlank());
        }
        return false;
    }

    /**
     * Configuration files register their keys across the whole of boot, so both the write and the report are held
     * until registrations have gone quiet for five seconds. A leading-edge debounce would report a fraction of the
     * corrections and call it the total.
     */
    private void scheduleSave() {
        if (saving || stopped) return;
        saving = true;
        scheduleFlush(0);
    }

    private void scheduleFlush(int attempt) {
        int generation = changeGeneration;
        pendingFlush = Bukkit.getScheduler().runTaskLater(MetadataHandler.PLUGIN, () -> {
          synchronized (this) {
            if (stopped) return;
            pendingFlush = null;
            //Still registering keys, so the counters are not final yet. Bounded so a pathological caller cannot keep
            //the pending write in memory forever.
            if (changeGeneration != generation && attempt < MAX_FLUSH_DEFERRALS) {
                scheduleFlush(attempt + 1);
                return;
            }
            startFlush();
          }
        }, 100L);
    }

    /**
     * Writes whatever changed and reports the reconciliation once. Configuration files register their keys across the
     * whole of boot, so the report can only be accurate after that has settled.
     */
    private void startFlush() {
        if (!writable || (!dirty && !baselineDirty)) {
            saving = false;
            report();
            return;
        }
        SaveSnapshot snapshot = snapshot();
        Bukkit.getScheduler().runTaskAsynchronously(MetadataHandler.PLUGIN, () -> {
            boolean success;
            synchronized (writeLock) {
                if (stopped) return;
                success = persist(snapshot);
            }
            synchronized (this) {
                if (stopped) return;
                acknowledge(snapshot, success);
                saving = false;
                if ((dirty || baselineDirty) && (success || ++writeFailures < 2)) scheduleSave();
            }
        });
    }

    private SaveSnapshot snapshot() {
        return new SaveSnapshot(changeGeneration, dirty ? translationData.snapshot() : null,
                baselineDirty ? baselineData.snapshot() : null);
    }

    private boolean persist(SaveSnapshot snapshot) {
        try {
            // Baselines never advance when publishing the corresponding live CSV failed.
            if (snapshot.live != null) TranslationCsvParser.write(snapshot.live, translationsPath);
            if (snapshot.baseline != null) TranslationCsvParser.write(snapshot.baseline, baselinePath);
            //Every snapshot is taken after the merge, so the first successful save holds it.
            Path applied = appliedUpdate;
            if (applied != null) {
                appliedUpdate = null;
                deleteAppliedUpdate(applied);
            }
            return true;
        } catch (IOException | RuntimeException failure) {
            Logger.warn("Could not save translations/" + languageName
                    + ".csv and its baselines; unsaved changes are retained: " + failure.getMessage());
            return false;
        }
    }

    private void acknowledge(SaveSnapshot snapshot, boolean success) {
        if (!success || snapshot.generation != changeGeneration) return;
        if (snapshot.live != null) dirty = false;
        if (snapshot.baseline != null) baselineDirty = false;
        writeFailures = 0;
        report();
    }

    private record SaveSnapshot(int generation, TranslationCsvParser.TranslationData live,
                                TranslationCsvParser.TranslationData baseline) {}

    /**
     * One console line for what changed, plus a warning only when something needs a human. Never one line per key:
     * a corrected release touches thousands of them.
     */
    private void report() {
        //A CSV that could not be read has already produced its own warning, and every counter below would just be
        //describing the empty in-memory copy.
        if (reported || !writable) return;
        reported = true;
        if (shapeConflictCount > 0)
            Logger.warn(shapeConflictCount + " translation keys in " + languageName
                    + ".csv changed between text and lists. Their existing rows were preserved; update their shapes manually.");
        if (movedTranslationCount > 0)
            Logger.info("Moved " + movedTranslationCount + " content translations in " + languageName
                    + ".csv to keys made from their English (text.<hash>), so content package updates keep them.");
        // Kept conflicts are found again on every boot, so they are only reported alongside the move that found them.
        if (conflictingTranslationCount > 0 && movedTranslationCount > 0)
            Logger.warn(conflictingTranslationCount + " content lines in " + languageName
                    + ".csv were translated differently in two places (e.g. " + String.join(", ", conflictingSample)
                    + "). The first translation is used everywhere; the other rows were kept for you to compare.");

        if (adoptedKeyCount > 0 && refreshedKeyCount == 0 && customizedEnglishCount == 0 && addedKeyCount == 0) {
            Logger.info("Recorded translation baselines for " + adoptedKeyCount + " keys in "
                    + languageName + ".csv - future corrections to the English defaults will now be applied automatically.");
            return;
        }

        if (addedKeyCount == 0 && refreshedKeyCount == 0 && customizedEnglishCount == 0) return;

        Logger.info(languageName + ".csv: " + addedKeyCount + " new keys, "
                + refreshedKeyCount + " English defaults corrected, "
                + customizedEnglishCount + " left alone because the English column was edited by hand"
                + (refreshedSample.isEmpty() ? "" : " (e.g. " + String.join(", ", refreshedSample) + ")"));

        if (staleTranslationCount > 0)
            Logger.warn(staleTranslationCount + " shipped translations in " + languageName
                    + ".csv now describe English text that has been corrected"
                    + (staleSample.isEmpty() ? "" : " (e.g. " + String.join(", ", staleSample) + ")")
                    + (DefaultConfig.isAutoUpdateTranslations() && TranslationUpdater.remoteLanguage(languageName) != null
                    ? ". Nothing was overwritten. Updated translations replace them automatically once they are published."
                    : ". Nothing was overwritten. To pull the current translation, delete translations/"
                    + languageName + ".csv and translations/" + languageName + TRANSLATIONS_DATA_SUFFIX
                    + ", then run '/em language " + languageName + "'."));

        if (handWrittenTranslationCount > 0)
            Logger.warn(handWrittenTranslationCount + " translations you edited yourself in " + languageName
                    + ".csv now describe English text that has been corrected"
                    + (handWrittenSample.isEmpty() ? "" : " (e.g. " + String.join(", ", handWrittenSample) + ")")
                    + ". They were left exactly as you wrote them and need reviewing by hand - re-downloading the "
                    + "language would discard them.");

        if (customizedEnglishCount > 0 && !customizedSample.isEmpty())
            Logger.warn("Hand-edited English cells in " + languageName + ".csv were not refreshed (e.g. "
                    + String.join(", ", customizedSample) + "). Clear those cells to let EliteMobs manage them again.");
    }

    /** The value with § codes written as &, or null when there is nothing to register. */
    @SuppressWarnings("unchecked")
    private Object withAmpersandCodes(Object value) {
        if (value instanceof String string) {
            String fixed = fixConfigColors(string);
            return fixed.isEmpty() ? null : fixed;
        }
        if (value instanceof List<?> list) {
            List<String> fixed = fixConfigColors((List<String>) list);
            return fixed.isEmpty() ? null : fixed;
        }
        return value;
    }

    private String fixConfigColors(String value) {
        if (value == null) return null;
        return value.replace("§", "&");
    }

    private List<String> fixConfigColors(List<String> values) {
        return values.stream()
                .map(this::fixConfigColors)
                .toList();
    }

    public String getLanguageName() {
        return languageName;
    }

    public String getLanguageCode() {
        return languageCode;
    }

    public void shutdown() {
        SaveSnapshot snapshot;
        synchronized (this) {
            if (stopped) return;
            stopped = true;
            if (pendingFlush != null) pendingFlush.cancel();
            pendingFlush = null;
            if (!writable) return;
            snapshot = snapshot();
        }
        boolean success;
        synchronized (writeLock) { success = persist(snapshot); }
        synchronized (this) { acknowledge(snapshot, success); }
    }

    /**
     * What {@link #reconcile} decided for a single key.
     */
    enum ReconciliationOutcome {
        /**
         * The shipped default still matches the recorded baseline.
         */
        UNCHANGED,
        /**
         * The key was not in the CSV at all.
         */
        ADDED,
        /**
         * The key predates baseline tracking; the current row was recorded as the reference point and nothing was
         * rewritten.
         */
        BASELINE_ADOPTED,
        /**
         * The shipped default changed and the {@code en} cell still matched the baseline, so it was corrected.
         */
        ENGLISH_REFRESHED,
        /**
         * The shipped default changed but the {@code en} cell had been edited by hand, so the row was left alone.
         */
        ENGLISH_CUSTOMIZED,
        SHAPE_CONFLICT
    }
}
