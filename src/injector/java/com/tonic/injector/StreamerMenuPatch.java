package com.tonic.injector;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.injector.pipeline.RedirectTransformer;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.injector.util.StreamerBridges;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.util.MappingProvider;
import com.tonic.util.dto.JClass;
import com.tonic.util.dto.JMethod;

import java.util.List;

/**
 * Sends the client's draw of the menu's hover text through the streamer hook while mirroring.
 */
public final class StreamerMenuPatch
{
    private static final String HOOK = "streamerDrawMouseOverText";

    private StreamerMenuPatch()
    {
    }

    /**
     * Redirects the text draw of every client method that draws the menu, recording a failure when there is none.
     *
     * @param classFile a client class, patched only when it is the Client class
     */
    public static void patch(ClassFile classFile)
    {
        JClass client = MappingProvider.getClass("Client");
        JClass menu = MappingProvider.getClass("Menu");
        if (client == null || menu == null || !classFile.getClassName().equals(client.getObfuscatedName()))
        {
            return;
        }
        JMethod draw = MappingProvider.getMethod(menu, "draw");
        JMethod drawText = MappingProvider.getStaticMethod("drawText");
        MethodEntry hook = StreamerBridges.method(classFile, HOOK);
        if (!InjectionFailures.require(draw != null && drawText != null, "streamer menu patch: Menu.draw or drawText is not mapped") || !InjectionFailures.require(hook != null, "streamer menu patch: " + HOOK + " was not injected into the client"))
        {
            return;
        }
        int patched = 0;
        for (CodeWriter code : Code.bodies(classFile))
        {
            MethodEntry method = code.getMethodEntry();
            if (method == hook || Code.callsTo(code, call -> StreamerBridges.matches(call, draw)).isEmpty())
            {
                continue;
            }
            List<Instruction> texts = Code.callsTo(code, call -> StreamerBridges.matches(call, drawText));
            if (!InjectionFailures.require(texts.size() == 1, "streamer menu patch: " + texts.size() + " text draws in " + method.getName() + method.getDesc() + ", which draws the menu, where one was expected"))
            {
                continue;
            }
            RedirectTransformer.redirect(code, texts.get(0), classFile.getClassName(), hook, StreamerBridges.STREAMER_MIRRORING);
            code.write();
            patched++;
        }
        InjectionFailures.require(patched > 0, "streamer menu patch: no client method draws the menu");
    }
}
