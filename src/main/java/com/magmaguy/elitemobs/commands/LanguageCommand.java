package com.magmaguy.elitemobs.commands;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.config.translations.TranslationUpdater;
import com.magmaguy.elitemobs.config.translations.TranslationsConfigFields;
import com.magmaguy.magmacore.command.AdvancedCommand;
import com.magmaguy.magmacore.command.CommandData;
import com.magmaguy.magmacore.command.arguments.ListStringCommandArgument;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.command.CommandSender;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.nio.file.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.Set;
import java.util.UUID;

/**
 * Command to set the language for EliteMobs.
 * Downloads CSV translation files from remote server if not present locally.
 *
 * Special languages:
 * - "english": Uses plugin defaults directly, no CSV involved
 * - "custom": Auto-generates an English→English CSV for customization or adding new languages
 */
public class LanguageCommand extends AdvancedCommand {

    private final List<String> suggestions;
    private static Request activeRequest;

    public LanguageCommand() {
        super(List.of("language"));

        // Collect remote + on-disk + english + custom
        Set<String> langs = new LinkedHashSet<>();
        langs.add("english");  // Default - uses plugin files directly
        langs.add("custom");   // Auto-generated English→English for customization
        langs.addAll(TranslationUpdater.REMOTE_LANGUAGES);

        Path folder = Paths.get(
                MetadataHandler.PLUGIN.getDataFolder().getAbsolutePath(),
                "translations"
        );
        if (Files.isDirectory(folder)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(folder, "*.csv")) {
                for (Path p : ds) {
                    String filename = p.getFileName().toString();
                    // Skip data files
                    if (filename.endsWith("_data.csv")) continue;
                    // Add language name without extension
                    langs.add(filename.replace(".csv", ""));
                }
            } catch (Exception e) {
                Logger.warn("Could not list translations folder: " + e.getMessage());
            }
        }

        suggestions = new ArrayList<>(langs);
        addArgument("language",
                new ListStringCommandArgument(suggestions, "<language>")
        );

        setUsage("/em language <language>");
        setPermission("elitemobs.language");
        setDescription("Sets the language for EliteMobs (downloads from remote if needed).");
    }

    @Override
    public void execute(CommandData commandData) {
        String language = commandData.getStringArgument("language");
        CommandSender sender = commandData.getCommandSender();

        // Normalize language name
        language = language.trim();
        if (language.toLowerCase(java.util.Locale.ROOT).endsWith(".csv") ||
                language.toLowerCase(java.util.Locale.ROOT).endsWith(".yml")) {
            language = language.substring(0, language.length() - 4);
        }

        String requestedLanguage = language;
        language = suggestions.stream()
                .filter(s -> s.equalsIgnoreCase(requestedLanguage))
                .findFirst()
                .orElse(null);
        if (language == null) {
            Logger.sendMessage(sender, CommandMessagesConfig.getLanguageNotFoundMessage());
            suggestions.forEach(s -> Logger.sendMessage(sender, CommandMessagesConfig.getLanguageListPrefix() + s));
            return;
        }

        // A newer selection or reload owns activation, including choices needing no download.
        shutdown();
        // Handle special cases
        if (language.equals("english")) {
            // English uses plugin defaults directly, no CSV
            DefaultConfig.setLanguage(sender, language);
            Logger.sendMessage(sender, CommandMessagesConfig.getLanguageSetEnglishMessage());
            return;
        }

        if (language.equals("custom")) {
            // Custom auto-generates if not present
            Path folder = Paths.get(
                    MetadataHandler.PLUGIN.getDataFolder().getAbsolutePath(),
                    "translations"
            );
            Path target = folder.resolve("custom.csv");

            if (!Files.exists(target)) {
                Logger.sendMessage(sender, CommandMessagesConfig.getLanguageGeneratingCustomMessage());
                if (!generateCustomCsv(target)) {
                    Logger.sendMessage(sender, CommandMessagesConfig.getLanguageGenerateFailedMessage());
                    return;
                }
                //The recorded baselines describe the file that was just replaced, not this one.
                TranslationsConfigFields.discardBaseline(folder, language);
                Logger.sendMessage(sender, CommandMessagesConfig.getLanguageGenerateSuccessMessage());
            }

            DefaultConfig.setLanguage(sender, language);
            Logger.sendMessage(sender, CommandMessagesConfig.getLanguageSetCustomMessage());
            return;
        }

        // Regular language - download if not present
        Path folder = Paths.get(
                MetadataHandler.PLUGIN.getDataFolder().getAbsolutePath(),
                "translations"
        );
        Path target = folder.resolve(language + ".csv");

        if (!Files.exists(target)) {
            Logger.sendMessage(sender, CommandMessagesConfig.getLanguageDownloadingMessage().replace("$language", language));
            Request request = new Request(language, target, sender);
            activeRequest = request;
            try {
                request.worker = Bukkit.getScheduler().runTaskAsynchronously(MetadataHandler.PLUGIN, () -> prepare(request));
            } catch (RuntimeException failure) {
                request.cancel();
                activeRequest = null;
                Logger.sendMessage(sender, CommandMessagesConfig.getLanguageDownloadFailedMessage().replace("$language", language));
            }
            return;
        }

        // Set the language and reload
        DefaultConfig.setLanguage(sender, language);
        Logger.sendMessage(sender, CommandMessagesConfig.getLanguageSetMessage().replace("$language", language));
    }

    /**
     * Generates a custom.csv template with English→English structure.
     * The file starts with just a header, and keys are added as the plugin runs.
     */
    private boolean generateCustomCsv(Path outPath) {
        try {
            Files.createDirectories(outPath.getParent());
            // Create with header only - keys will be populated as add() is called
            // Include UTF-8 BOM for Excel/editor compatibility
            String header = "\uFEFF\"key\",\"en\",\"custom\"\n";
            Files.writeString(outPath, header, java.nio.charset.StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            return true;
        } catch (Exception ex) {
            Logger.warn("Error generating custom.csv: " + ex.getMessage());
            return false;
        }
    }

    public static CompletableFuture<Boolean> prepareSetup(String language) {
        Path target = MetadataHandler.PLUGIN.getDataFolder().toPath().resolve("translations").resolve(language + ".csv");
        if (activeRequest != null || !TranslationUpdater.REMOTE_LANGUAGES.contains(language))
            return CompletableFuture.completedFuture(false);
        if (Files.isRegularFile(target)) return CompletableFuture.completedFuture(true);
        Request request = new Request(language, target, null);
        request.setup = new CompletableFuture<>();
        activeRequest = request;
        request.worker = Bukkit.getScheduler().runTaskAsynchronously(MetadataHandler.PLUGIN, () -> prepare(request));
        return request.setup;
    }

    private static void prepare(Request request) {
        boolean queued = false;
        try {
            request.download();
            synchronized (request) {
                if (request.cancelled) return;
                request.completion = Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> complete(request));
                queued = true;
            }
        } catch (Exception failure) {
            synchronized (request) {
                if (!request.cancelled) {
                    Logger.warn("Error downloading " + request.language + ".csv: " + failure.getMessage());
                    try {
                        request.completion = Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
                            if (activeRequest != request || request.cancelled) return;
                            activeRequest = null;
                            if (request.setup != null) {
                                request.setup.complete(false);
                                return;
                            }
                            Logger.sendMessage(request.sender, CommandMessagesConfig.getLanguageDownloadFailedMessage()
                                    .replace("$language", request.language));
                        });
                    } catch (RuntimeException ignored) { /* Shutdown owns cancellation. */ }
                }
            }
        } finally {
            if (!queued) request.removeTemporary();
        }
    }

    private static void complete(Request request) {
        try {
            if (activeRequest != request || request.cancelled) return;
            // A local file supplied while downloading wins over the obsolete prepared copy.
            if (!Files.exists(request.target)) {
                Files.move(request.temporary, request.target);
                TranslationsConfigFields.discardBaseline(request.target.getParent(), request.language);
                TranslationUpdater.freshCopyInstalled(request.target.getParent(), request.language, request.etag);
            }
            activeRequest = null;
            if (request.setup != null) {
                request.setup.complete(true);
                return;
            }
            Logger.sendMessage(request.sender, CommandMessagesConfig.getLanguageDownloadSuccessMessage()
                    .replace("$language", request.language));
            DefaultConfig.setLanguage(request.sender, request.language);
            Logger.sendMessage(request.sender, CommandMessagesConfig.getLanguageSetMessage().replace("$language", request.language));
        } catch (Exception failure) {
            Logger.warn("Could not activate language " + request.language + ": " + failure.getMessage());
            if (request.setup != null) {
                request.setup.complete(false);
                return;
            }
            Logger.sendMessage(request.sender, CommandMessagesConfig.getLanguageDownloadFailedMessage().replace("$language", request.language));
        } finally {
            if (activeRequest == request) activeRequest = null;
            request.removeTemporary();
        }
    }

    public static void shutdown() {
        Request previous = activeRequest;
        activeRequest = null;
        if (previous != null) previous.cancel();
    }

    private static final class Request {
        final String language;
        final Path target;
        final Path temporary;
        final CommandSender sender;
        volatile boolean cancelled;
        volatile String etag;
        CompletableFuture<Boolean> setup;
        BukkitTask worker;
        BukkitTask completion;

        Request(String language, Path target, CommandSender sender) {
            this.language = language;
            this.target = target;
            this.sender = sender;
            temporary = target.resolveSibling(target.getFileName() + "." + UUID.randomUUID() + ".download");
        }

        void download() throws Exception {
            etag = TranslationUpdater.download(language, temporary, null, () -> cancelled);
        }

        synchronized void cancel() {
            cancelled = true;
            if (setup != null) setup.complete(false);
            if (worker != null) worker.cancel();
            if (completion != null) completion.cancel();
            removeTemporary(); // An active worker repeats cleanup after closing its stream.
        }

        void removeTemporary() {
            try { Files.deleteIfExists(temporary); }
            catch (java.io.IOException failure) {
                if (!cancelled) Logger.warn("Could not remove translation download " + temporary.getFileName() + ": " + failure.getMessage());
            }
        }
    }
}
