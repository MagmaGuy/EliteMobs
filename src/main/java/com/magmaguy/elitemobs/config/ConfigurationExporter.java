package com.magmaguy.elitemobs.config;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.presentation.actionbar.ClassNameFontExport;
import com.magmaguy.magmacore.util.Logger;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

public class ConfigurationExporter {
    private static final String RSP_RESOURCE_PATH = ResourcePackExport.PACK;

    private ConfigurationExporter() {
    }

    public static void initializeConfigs() {
        Path pluginFolder = Paths.get(MetadataHandler.PLUGIN.getDataFolder().getAbsolutePath());
        Path exportsPath = pluginFolder.resolve("resource_pack");

        // Create exports directory if it doesn't exist
        if (!Files.isDirectory(exportsPath)) {
            try {
                Files.createDirectories(exportsPath);
            } catch (Exception exception) {
                Logger.warn("Failed to create exports directory! Tell the dev!");
                exception.printStackTrace();
                return;
            }
        }

        // Export the resource pack from jar resources
        try {
            exportResourcePack(exportsPath);
        } catch (Exception e) {
            Logger.warn("Failed to export resource pack! Tell the dev!");
            e.printStackTrace();
        }
    }

    /**
     * Exports the em_rsp_defaults folder from jar resources to the exports folder, through {@link ResourcePackExport}:
     * nothing is written when the pack is current, and a new pack is built outside the folder ResourcePackManager
     * merges and swapped in whole.
     */
    private static void exportResourcePack(Path exportsPath) throws IOException {
        String jarChecksum = calculateJarResourceChecksum();
        if (jarChecksum == null) {
            Logger.warn("Could not calculate resource pack checksum from jar!");
            return;
        }
        Set<Integer> codePoints;
        try {
            codePoints = ClassNameFontExport.classNameCodePoints();
        } catch (RuntimeException | LinkageError failure) {
            Logger.warn("Could not list the characters of this server's class names (" + failure + ").");
            codePoints = null;
        }
        ResourcePackExport export = new ResourcePackExport(exportsPath, jarChecksum, codePoints,
                folder -> copyResourceFolder(RSP_RESOURCE_PATH, folder), ConfigurationExporter::openShippedPackFile);
        ResourcePackExport.Outcome outcome;
        try {
            outcome = export.run();
        } finally {
            // Reported even when the export stops later: the folder is in the merge either way.
            for (ResourcePackExport.Leftover leftover : export.leftInside())
                Logger.warn("Could not move " + leftover.folder() + ", left by an earlier EliteMobs version, out of"
                        + " resource_pack (" + leftover.why() + "). ResourcePackManager merges every folder in"
                        + " resource_pack, so outdated files from it can end up in the server's resource pack, and the"
                        + " class name font is exported whole until it is gone. EliteMobs tries again at every start;"
                        + " if this message keeps coming back, stop the server and delete that folder.");
        }
        if (export.cutFailure() != null)
            Logger.warn("The class name font was not cut down to this server's class names (" + export.cutFailure()
                    + "). Exported the whole font instead; the next start tries again.");
        if (export.droppedPreviousFailure() != null)
            Logger.warn("Could not remove the replaced resource pack (" + export.droppedPreviousFailure()
                    + "); the next start removes it.");
        if (outcome != ResourcePackExport.Outcome.UNCHANGED)
            Logger.info("Resource pack exported to resource_pack folder.");
    }

    private static InputStream openShippedPackFile(String packPath) throws IOException {
        InputStream stream = MetadataHandler.PLUGIN.getClass().getClassLoader()
                .getResourceAsStream(RSP_RESOURCE_PATH + "/" + packPath);
        if (stream == null) throw new IOException("Resource not found: " + RSP_RESOURCE_PATH + "/" + packPath);
        return stream;
    }

    /**
     * Calculates a checksum based on the jar resource folder contents.
     */
    private static String calculateJarResourceChecksum() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            URL resourceUrl = MetadataHandler.PLUGIN.getClass().getClassLoader().getResource(RSP_RESOURCE_PATH);

            if (resourceUrl == null) {
                return null;
            }

            if (resourceUrl.getProtocol().equals("jar")) {
                JarURLConnection jarConnection = (JarURLConnection) resourceUrl.openConnection();
                try (JarFile jarFile = jarConnection.getJarFile()) {
                    List<JarEntry> entries = Collections.list(jarFile.entries()).stream()
                            .filter(entry -> entry.getName().startsWith(RSP_RESOURCE_PATH) && !entry.isDirectory())
                            .sorted(Comparator.comparing(JarEntry::getName))
                            .toList();
                    for (JarEntry entry : entries) {
                        digest.update((entry.getName() + "\0").getBytes(StandardCharsets.UTF_8));
                        try (InputStream inputStream = jarFile.getInputStream(entry)) {
                            updateDigest(digest, inputStream);
                        }
                    }
                }
            } else {
                // Running from IDE - use file system
                Path resourcePath = Paths.get(resourceUrl.toURI());
                return calculateDirectoryChecksum(resourcePath);
            }

            return toHex(digest.digest());
        } catch (Exception e) {
            Logger.warn("Error calculating jar resource checksum: " + e.getMessage());
            return null;
        }
    }

    /**
     * Copies a resource folder from the jar to the target path.
     */
    private static void copyResourceFolder(String resourcePath, Path targetPath) throws IOException {
        URL resourceUrl = MetadataHandler.PLUGIN.getClass().getClassLoader().getResource(resourcePath);

        if (resourceUrl == null) {
            throw new IOException("Resource folder not found: " + resourcePath);
        }

        if (resourceUrl.getProtocol().equals("jar")) {
            // Running from jar
            JarURLConnection jarConnection = (JarURLConnection) resourceUrl.openConnection();
            try (JarFile jarFile = jarConnection.getJarFile()) {
                Enumeration<JarEntry> entries = jarFile.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    String entryName = entry.getName();

                    if (entryName.startsWith(resourcePath + "/")) {
                        // Get relative path from resource root
                        String relativePath = entryName.substring(resourcePath.length() + 1);
                        if (relativePath.isEmpty() || ClassNameFontExport.owns(relativePath)) continue;

                        Path targetFile = targetPath.resolve(relativePath);

                        if (entry.isDirectory()) {
                            Files.createDirectories(targetFile);
                        } else {
                            Files.createDirectories(targetFile.getParent());
                            try (InputStream is = jarFile.getInputStream(entry)) {
                                Files.copy(is, targetFile, StandardCopyOption.REPLACE_EXISTING);
                            }
                        }
                    }
                }
            }
        } else {
            // Running from IDE - use file system copy
            try {
                Path sourcePath = Paths.get(resourceUrl.toURI());
                copyDirectory(sourcePath, targetPath);
            } catch (Exception e) {
                throw new IOException("Failed to copy resource folder from IDE", e);
            }
        }
    }

    /**
     * Recursively copies a directory.
     */
    private static void copyDirectory(Path source, Path target) throws IOException {
        List<Path> sourcePaths;
        try (Stream<Path> paths = Files.walk(source)) {
            sourcePaths = paths.toList();
        }
        for (Path sourcePath : sourcePaths) {
            Path targetFile = target.resolve(source.relativize(sourcePath));
            if (ClassNameFontExport.owns(source.relativize(sourcePath).toString())) continue;
            if (Files.isDirectory(sourcePath)) {
                Files.createDirectories(targetFile);
            } else {
                Files.createDirectories(targetFile.getParent());
                Files.copy(sourcePath, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    public static byte[] sha1CodeByteArray(File file) throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        try (InputStream fileInputStream = Files.newInputStream(file.toPath());
             DigestInputStream digestInputStream = new DigestInputStream(fileInputStream, digest)) {
            byte[] bytes = new byte[8192];
            while (digestInputStream.read(bytes) != -1) {
                // Reading through DigestInputStream updates the digest.
            }
        }
        return digest.digest();
    }

    static String calculateDirectoryChecksum(Path resourcePath) throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        List<Path> files;
        try (Stream<Path> paths = Files.walk(resourcePath)) {
            files = paths
                    .filter(Files::isRegularFile)
                    .sorted(Comparator.comparing(path -> normalizedRelativePath(resourcePath, path)))
                    .toList();
        }
        for (Path path : files) {
            digest.update((normalizedRelativePath(resourcePath, path) + "\0").getBytes(StandardCharsets.UTF_8));
            try (InputStream inputStream = Files.newInputStream(path)) {
                updateDigest(digest, inputStream);
            }
        }
        return toHex(digest.digest());
    }

    private static String normalizedRelativePath(Path root, Path path) {
        return root.relativize(path).toString().replace(File.separatorChar, '/');
    }

    private static void updateDigest(MessageDigest digest, InputStream inputStream) throws IOException {
        byte[] buffer = new byte[8192];
        int bytesRead;
        while ((bytesRead = inputStream.read(buffer)) != -1)
            digest.update(buffer, 0, bytesRead);
    }

    private static String toHex(byte[] hashBytes) {
        StringBuilder result = new StringBuilder(hashBytes.length * 2);
        for (byte hashByte : hashBytes)
            result.append(String.format("%02x", hashByte));
        return result.toString();
    }
}
