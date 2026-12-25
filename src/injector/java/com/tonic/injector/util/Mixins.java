package com.tonic.injector.util;

import com.tonic.injector.annotations.Mixin;
import com.tonic.yabr.parser.ClassFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Reads the mixin classes of a package from the injector's own classpath.
 */
public final class Mixins
{
    private Mixins()
    {
    }

    /**
     * @param packageName a package holding mixin classes
     * @return the package's classes annotated as mixins, in name order
     * @throws IOException if the classes cannot be read
     */
    public static List<ClassFile> in(String packageName) throws IOException
    {
        List<ClassFile> mixins = new ArrayList<>();
        for (URL root : Collections.list(Mixins.class.getClassLoader().getResources(packageName.replace('.', '/'))))
        {
            for (Path file : classFiles(root))
            {
                ClassFile mixin = new ClassFile(new ByteArrayInputStream(Files.readAllBytes(file)));
                if (Annotations.get(mixin, Mixin.class) != null)
                {
                    mixins.add(mixin);
                }
            }
        }
        return mixins;
    }

    /**
     * @param mixin a mixin class
     * @return the name its annotation gives for the class it targets
     */
    public static String target(ClassFile mixin)
    {
        return Annotations.get(mixin, Mixin.class).value();
    }

    /**
     * @param mixin a mixin class
     * @return whether it targets a RuneLite class rather than a client class
     */
    public static boolean isRuneLite(ClassFile mixin)
    {
        return target(mixin).contains("/");
    }

    private static List<Path> classFiles(URL root) throws IOException
    {
        try (Stream<Path> files = Files.list(Paths.get(root.toURI())))
        {
            return files.filter(file -> file.getFileName().toString().endsWith(".class")).sorted().collect(Collectors.toList());
        }
        catch (URISyntaxException e)
        {
            throw new IOException(e);
        }
    }
}
