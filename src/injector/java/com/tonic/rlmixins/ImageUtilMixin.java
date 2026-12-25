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
 * Has each image recoloured with a colour VitaLite restyled keep a stock twin, which the streamer mirror draws instead.
 */
@Mixin("net/runelite/client/util/ImageUtil")
public class ImageUtilMixin
{
    @Insert(
            method = "recolorImage",
            desc = "(Ljava/awt/Image;Ljava/awt/Color;)Ljava/awt/image/BufferedImage;",
            at = @At(value = AtTarget.RETURN),
            all = true,
            raw = true
    )
    public static void keepStockTwin(CodeWriter code, Instruction insertionPoint)
    {
        Code.before(code, insertionPoint, CodeBuilder.detached()
                .dup()
                .aload(0)
                .aload(1)
                .invokestatic("com/tonic/services/streamer/MirrorImages", "recoloured", "(Ljava/awt/Image;Ljava/awt/Image;Ljava/awt/Color;)V"));
    }
}
