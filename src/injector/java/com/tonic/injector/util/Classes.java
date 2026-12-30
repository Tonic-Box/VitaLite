package com.tonic.injector.util;

import com.tonic.model.Libs;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.source.ClassSource;

/**
 * The classes being patched, held in one pool so stack frames are computed against their real hierarchy.
 */
public final class Classes
{
    private static ClassPool pool;

    private Classes()
    {
    }

    /**
     * Starts an empty pool that finds the classes of the unpatched libraries and of the injector's own classpath.
     *
     * @param libs the RuneLite artifacts
     */
    public static void install(Libs libs)
    {
        pool = ClassPool.builder()
                .library(name -> libs.getOther().classes.get(name.replace('/', '.')))
                .library(ClassSource.loader(Classes.class.getClassLoader()))
                .build();
    }

    /**
     * @param bytes a class file
     * @return the parsed class, added to the pool
     */
    public static ClassFile load(byte[] bytes)
    {
        return pool.loadClass(bytes);
    }
}
