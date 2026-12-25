package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;

@Mixin("net/runelite/client/ui/ColorScheme")
public class ColorSchemeMixin
{
    @Insert(
            method = "<clinit>",
            at = @At(value = AtTarget.RETURN),
            raw = true
    )
    public static void brandColor(CodeWriter code, Instruction insertionPoint)
    {
        Code.before(code, insertionPoint, CodeBuilder.detached()
                .new_("com/tonic/services/streamer/MirrorColor")
                .dup()
                .new_("java/awt/Color")
                .dup()
                .iconst(50)
                .iconst(160)
                .iconst(250)
                .iconst(255)
                .invokespecial("java/awt/Color", "<init>", "(IIII)V")
                .getstatic("net/runelite/client/ui/ColorScheme", "BRAND_ORANGE", "Ljava/awt/Color;")
                .invokespecial("com/tonic/services/streamer/MirrorColor", "<init>", "(Ljava/awt/Color;Ljava/awt/Color;)V")
                .putstatic("net/runelite/client/ui/ColorScheme", "BRAND_ORANGE", "Ljava/awt/Color;"));
    }
}
