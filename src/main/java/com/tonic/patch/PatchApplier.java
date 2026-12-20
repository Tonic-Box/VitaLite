package com.tonic.patch;

import com.tonic.VitaLite;
import com.tonic.classloader.ProxyClassProvider;
import com.tonic.classloader.SignedClasses;
import com.tonic.vitalite.Main;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Applies pre-generated binary patches to bytecode at runtime.
 * The patches are generated at build time by the injector.
 */
public class PatchApplier {
    public static final String VERSION_KEY = "runelite.version";
    public static final String SIGNED_KEY = "signed.classes";
    public static final String PROXY_PREFIX = "proxies/";
    private static final String CLIENT_JAR_PREFIX = "client-";

    /**
     * Stream patches.zip from resources and apply diffs one-by-one to minimize memory usage.
     * This streaming approach avoids loading all patches into memory at once, reducing peak memory.
     *
     * @throws Exception if patches cannot be loaded or applied
     */
    public static void applyPatches() throws Exception {
        System.out.println("[PatchApplier] Streaming patches from resources...");

        int gamepackApplied = 0;
        int runeliteApplied = 0;

        try (InputStream resourceStream = VitaLite.class.getResourceAsStream("patches.zip")) {
            if (resourceStream == null) {
                throw new RuntimeException("patches.zip not found in resources. Run the generatePatches Gradle task to generate patches.");
            }

            try (ZipInputStream zis = new ZipInputStream(resourceStream)) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    String name = entry.getName();

                    if (name.equals("metadata.properties")) {
                        Properties metadata = new Properties();
                        metadata.load(zis);
                        checkVersion(metadata.getProperty(VERSION_KEY));
                        SignedClasses.addAll(Arrays.asList(metadata.getProperty(SIGNED_KEY, "").split(",")));
                        zis.closeEntry();
                        continue;
                    }

                    if (entry.isDirectory()) {
                        zis.closeEntry();
                        continue;
                    }

                    // Read diff bytes for this entry only
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    int bytesRead;
                    while ((bytesRead = zis.read(chunk)) != -1) {
                        buffer.write(chunk, 0, bytesRead);
                    }
                    byte[] diffBytes = buffer.toByteArray();

                    // Parse class name from path (e.g., "gamepack/com/foo/Bar.diff" -> "com.foo.Bar")
                    String className = extractClassName(name);

                    // Apply patch immediately based on type
                    if (name.startsWith(PROXY_PREFIX)) {
                        ProxyClassProvider.PROXY_CLASSES.put(className, diffBytes);
                    } else if (name.startsWith("gamepack/")) {
                        byte[] original = Main.LIBS.getGamepack().classes.get(className);
                        if (original == null) {
                            System.err.println("[PatchApplier] Warning: No original bytecode for " + className);
                        } else {
                            byte[] modified = BytecodePatcher.applyDiff(original, diffBytes);
                            Main.LIBS.getGamepack().classes.put(className, modified);
                            gamepackApplied++;
                        }
                    } else if (name.startsWith("runelite/")) {
                        byte[] original = Main.LIBS.getRunelite().classes.get(className);
                        if (original == null) {
                            System.err.println("[PatchApplier] Warning: No original bytecode for " + className);
                        } else {
                            byte[] modified = BytecodePatcher.applyDiff(original, diffBytes);
                            Main.LIBS.getRunelite().classes.put(className, modified);
                            runeliteApplied++;
                        }
                    }

                    // diffBytes will be GC'd before next iteration, keeping memory low
                    zis.closeEntry();
                }
            }
        }

        System.out.println("[PatchApplier] ✓ Applied " + gamepackApplied + " gamepack patches, " +
                          runeliteApplied + " runelite patches");
    }

    private static void checkVersion(String built) throws IOException {
        String found = repositoryVersion();
        if (built != null && found != null && !built.equals(found)) {
            throw new IllegalStateException("patches built for RuneLite " + built + ", found RuneLite " + found);
        }
    }

    /**
     * @return the version of the one RuneLite client jar in the repository, or null when there is not exactly one
     * @throws IOException if the repository cannot be listed
     */
    public static String repositoryVersion() throws IOException {
        List<String> versions = new ArrayList<>();
        try (Stream<Path> files = Files.list(Main.REPOSITORY_DIR)) {
            files.map(file -> file.getFileName().toString())
                    .filter(file -> file.startsWith(CLIENT_JAR_PREFIX) && file.endsWith(".jar"))
                    .forEach(file -> versions.add(file.substring(CLIENT_JAR_PREFIX.length(), file.length() - ".jar".length())));
        }
        return versions.size() == 1 ? versions.get(0) : null;
    }

    /**
     * Extract class name from zip entry path.
     * Examples:
     *   "gamepack/com/foo/Bar.diff" -> "com.foo.Bar"
     *   "runelite/net/runelite/client/RuneLite.diff" -> "net.runelite.client.RuneLite"
     */
    private static String extractClassName(String zipEntryName) {
        // Remove prefix (gamepack/ or runelite/)
        int firstSlash = zipEntryName.indexOf('/');
        String pathWithoutPrefix = zipEntryName.substring(firstSlash + 1);

        // Remove the .diff or .class extension
        String pathWithoutExtension = pathWithoutPrefix.substring(0, pathWithoutPrefix.lastIndexOf('.'));

        // Convert slashes to dots
        return pathWithoutExtension.replace('/', '.');
    }
}
