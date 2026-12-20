package com.tonic.injector;

import com.tonic.patch.BytecodePatcher;
import com.tonic.patch.PatchApplier;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Collects what the injector changed and writes it as the patches archive the client applies at startup.
 */
public final class PatchGenerator
{
    private static final String ARCHIVE = "patches.zip";
    private static final String METADATA = "metadata.properties";
    private static final String GAMEPACK = "gamepack/";
    private static final String RUNELITE = "runelite/";

    private final Map<String, byte[]> entries = new TreeMap<>();
    private int gamepackPatches;
    private int runelitePatches;
    private long size;

    /**
     * Records a client class, unless patching left it unchanged.
     *
     * @param className the class's name
     * @param original the class as shipped
     * @param patched the class after patching
     */
    public void gamepack(String className, byte[] original, byte[] patched)
    {
        gamepackPatches += diff(GAMEPACK, className, original, patched);
    }

    /**
     * Records a RuneLite class, unless patching left it unchanged.
     *
     * @param className the class's name
     * @param original the class as shipped
     * @param patched the class after patching
     */
    public void runelite(String className, byte[] original, byte[] patched)
    {
        runelitePatches += diff(RUNELITE, className, original, patched);
    }

    /**
     * Records a class the client defines whole.
     *
     * @param className the class's name
     * @param bytes the class file
     */
    public void proxy(String className, byte[] bytes)
    {
        entries.put(PatchApplier.PROXY_PREFIX + className.replace('.', '/') + ".class", bytes);
    }

    /**
     * Writes the archive under a resources directory.
     *
     * @param resources the resources directory
     * @param signed the names of the classes left unpatched in their signed jars
     * @throws IOException if the archive cannot be written
     */
    public void write(Path resources, Collection<String> signed) throws IOException
    {
        Path archive = Files.createDirectories(resources.resolve("com").resolve("tonic")).resolve(ARCHIVE);
        try (OutputStream out = Files.newOutputStream(archive); ZipOutputStream zip = new ZipOutputStream(out))
        {
            put(zip, METADATA, metadata(signed).getBytes(StandardCharsets.UTF_8));
            for (Map.Entry<String, byte[]> entry : entries.entrySet())
            {
                put(zip, entry.getKey(), entry.getValue());
            }
        }
        System.out.println("[PatchGenerator] Wrote " + archive.toAbsolutePath() + ": " + Files.size(archive) + " bytes, " + gamepackPatches + " gamepack and " + runelitePatches + " RuneLite patches");
    }

    private int diff(String prefix, String className, byte[] original, byte[] patched)
    {
        if (BytecodePatcher.isIdentical(original, patched))
        {
            return 0;
        }
        byte[] diff = BytecodePatcher.createDiff(original, patched);
        entries.put(prefix + className.replace('.', '/') + ".diff", diff);
        size += diff.length;
        return 1;
    }

    private String metadata(Collection<String> signed) throws IOException
    {
        StringBuilder metadata = new StringBuilder("# VitaLite Binary Patches\n");
        metadata.append("gamepack.patches=").append(gamepackPatches).append('\n');
        metadata.append("runelite.patches=").append(runelitePatches).append('\n');
        metadata.append("total.size=").append(size).append('\n');
        String version = PatchApplier.repositoryVersion();
        if (version != null)
        {
            metadata.append(PatchApplier.VERSION_KEY).append('=').append(version).append('\n');
        }
        return metadata.append(PatchApplier.SIGNED_KEY).append('=').append(String.join(",", new TreeSet<>(signed))).append('\n').toString();
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws IOException
    {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0);
        zip.putNextEntry(entry);
        zip.write(bytes);
        zip.closeEntry();
    }
}
