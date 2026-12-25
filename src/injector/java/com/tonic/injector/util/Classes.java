package com.tonic.injector.util;

import com.tonic.yabr.analysis.frame.TypeState;
import com.tonic.model.Libs;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * The classes being patched, held in one pool so stack frames are computed against their real hierarchy.
 */
public final class Classes
{
    private static final String OBJECT = "java/lang/Object";
    private static final ClassPool POOL = new ClassPool(true);

    private Classes()
    {
    }

    /**
     * Makes the classes of the unpatched libraries and of the injector's own classpath known to frame computation.
     *
     * @param libs the RuneLite artifacts
     */
    public static void install(Libs libs)
    {
        Map<String, String> superclasses = new HashMap<>();
        TypeState.setSuperclassResolver(name -> superclasses.computeIfAbsent(name, missing -> superclass(libs, missing)));
    }

    /**
     * @param bytes a class file
     * @return the parsed class, added to the pool
     */
    public static ClassFile load(byte[] bytes)
    {
        return POOL.loadClass(bytes);
    }

    private static String superclass(Libs libs, String name)
    {
        String className = name.replace('/', '.');
        byte[] bytes = libs.getOther().classes.get(className);
        try
        {
            if (bytes != null)
            {
                return new ClassFile(new ByteArrayInputStream(bytes)).getSuperClassName();
            }
            Class<?> parent = Class.forName(className, false, Classes.class.getClassLoader()).getSuperclass();
            return parent == null ? OBJECT : parent.getName().replace('.', '/');
        }
        catch (ClassNotFoundException | LinkageError | IOException e)
        {
            return null;
        }
    }
}
