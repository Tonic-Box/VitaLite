package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;

/**
 * Passes RuneLite's look-and-feel defaults through MirrorLook as they are built, so the colours VitaLite's accent changed can show stock in the streamer mirror.
 */
@Mixin("net/runelite/client/ui/laf/RuneLiteLAF")
public class RuneLiteLAFMixin
{
    @Insert(
            method = "getDefaults",
            desc = "()Ljavax/swing/UIDefaults;",
            at = @At(value = AtTarget.RETURN),
            all = true,
            raw = true
    )
    public static void mirrorDefaults(CodeWriter code, Instruction insertionPoint)
    {
        Code.before(code, insertionPoint, CodeBuilder.detached().invokestatic("com/tonic/services/streamer/MirrorLook", "defaults", "(Ljavax/swing/UIDefaults;)Ljavax/swing/UIDefaults;"));
    }
}
