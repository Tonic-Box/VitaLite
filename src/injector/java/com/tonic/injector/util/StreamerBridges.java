package com.tonic.injector.util;

import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.util.dto.JMethod;

import java.util.List;

/**
 * Names and lookups shared by the patches that mirror the client for streaming.
 */
public final class StreamerBridges
{
    public static final String STREAMER = "com/tonic/services/streamer/Streamer";
    public static final String STREAMER_ACTIVE = STREAMER + ".active";
    public static final String STREAMER_MIRRORING = STREAMER + ".mirroring";

    private StreamerBridges()
    {
    }

    /**
     * @param call a call instruction
     * @param target a mapped client method
     * @return whether the call is to that method
     */
    public static boolean matches(InvokeInsn call, JMethod target)
    {
        return call.getOwnerClass().equals(target.getOwnerObfuscatedName()) && call.getMethodName().equals(target.getObfuscatedName()) && call.getMethodDescriptor().equals(target.getDescriptor());
    }

    /**
     * @param classFile a class
     * @param name a method name
     * @return the class's only method of that name, or null when there is none or more than one
     */
    public static MethodEntry method(ClassFile classFile, String name)
    {
        List<MethodEntry> named = classFile.getMethods(name);
        return named.size() == 1 ? named.get(0) : null;
    }
}
