package com.tonic.injector;

import com.tonic.bootstrap.RLUpdater;
import com.tonic.classloader.SignedClasses;
import com.tonic.injector.util.Classes;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.injector.util.SignerScan;
import com.tonic.model.Libs;
import com.tonic.vitalite.Main;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/**
 * Runs the injector over the current RuneLite artifacts and writes the patches archive.
 */
public final class PatchBuild
{
    private PatchBuild()
    {
    }

    /**
     * @param args the resources directory to write the archive under, then optionally a jar to dump the patched client classes to
     * @throws Exception if the artifacts cannot be fetched or read, or a hook could not be applied
     */
    public static void main(String[] args) throws Exception
    {
        Files.createDirectories(Main.REPOSITORY_DIR);
        RLUpdater.run();
        Libs libs = new Libs(Main.repositoryJars());
        SignedClasses.addAll(SignerScan.scan(libs));
        Classes.install(libs);
        PatchGenerator patches = new PatchGenerator();
        Map<String, byte[]> gamepack = Injector.patch(libs, patches);
        RLInjector.patch(libs, patches);
        InjectionFailures.throwIfAny();
        ProxyClasses.build().forEach(patches::proxy);
        patches.write(Paths.get(args[0]), SignedClasses.names());
        if (args.length > 1)
        {
            dump(gamepack, Paths.get(args[1]).toAbsolutePath());
        }
    }

    private static void dump(Map<String, byte[]> classes, Path jar) throws IOException
    {
        Files.createDirectories(jar.getParent());
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream jarOut = new JarOutputStream(out))
        {
            for (Map.Entry<String, byte[]> entry : new TreeMap<>(classes).entrySet())
            {
                jarOut.putNextEntry(new JarEntry(entry.getKey().replace('.', '/') + ".class"));
                jarOut.write(entry.getValue());
                jarOut.closeEntry();
            }
        }
        System.out.println("Dumped " + classes.size() + " classes to " + jar);
    }
}
