package com.tonic.injector.util;

import com.tonic.yabr.parser.ClassFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads the client's own classes, which hooks call into, from the classpath.
 */
public final class ClientClasses
{
    private static final Map<String, ClassFile> READ = new HashMap<>();

    private ClientClasses()
    {
    }

    /**
     * @param internalName the internal name of a class
     * @return the class, or null when the classpath does not have it
     */
    public static ClassFile get(String internalName)
    {
        return READ.computeIfAbsent(internalName, ClientClasses::read);
    }

    private static ClassFile read(String internalName)
    {
        try (InputStream in = ClientClasses.class.getClassLoader().getResourceAsStream(internalName + ".class"))
        {
            return in == null ? null : new ClassFile(in);
        }
        catch (IOException e)
        {
            throw new IllegalStateException("could not read " + internalName + ": " + e, e);
        }
    }
}
