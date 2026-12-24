package com.tonic.classloader;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * The classes whose signers the client checks, which must be loaded from their signed jars unpatched.
 */
public final class SignedClasses
{
    private static final Set<String> NAMES = new HashSet<>();

    private SignedClasses()
    {
    }

    /**
     * @param className a class name
     * @return whether the class must be loaded from its signed jar
     */
    public static boolean contains(String className)
    {
        return NAMES.contains(className);
    }

    /**
     * @param classNames class names to load from their signed jars
     */
    public static void addAll(Collection<String> classNames)
    {
        NAMES.addAll(classNames);
    }

    /**
     * @return the names of the classes loaded from their signed jars
     */
    public static Set<String> names()
    {
        return NAMES;
    }
}
