package com.tonic.injector;

import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.util.Code;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.type.AccessFlags;

import java.io.IOException;
import java.util.Map;

/**
 * Builds the classes that let client code extend RuneLite types it cannot name at compile time.
 */
final class ProxyClasses
{
    private static final int JAVA_8 = 52;
    private static final int SUPER = 0x20;
    private static final String PLUGIN_PANEL = "net/runelite/client/ui/PluginPanel";
    private static final String PLUGIN_PANEL_PROXY = "net/runelite/proxies/PluginPanelProxy";

    private ProxyClasses()
    {
    }

    static Map<String, byte[]> build() throws IOException
    {
        ClassFile proxy = new ClassFile(PLUGIN_PANEL_PROXY, AccessFlags.ACC_PUBLIC | SUPER);
        proxy.setMajorVersion(JAVA_8);
        proxy.setSuperClassName(PLUGIN_PANEL);
        Code.define(proxy, AccessFlags.ACC_PUBLIC, "<init>", "()V", CodeBuilder.detached().aload(0).invokespecial(PLUGIN_PANEL, "<init>", "()V").vreturn());
        Code.define(proxy, AccessFlags.ACC_PUBLIC, "<init>", "(Z)V", CodeBuilder.detached().aload(0).iload(1).invokespecial(PLUGIN_PANEL, "<init>", "(Z)V").vreturn());
        return Map.of(PLUGIN_PANEL_PROXY.replace('/', '.'), proxy.write());
    }
}
